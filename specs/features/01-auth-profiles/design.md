# 01 · Autenticación y perfiles — Diseño

## Modelo de datos

```sql
-- módulo identity
create table app_user (
  id                    uuid primary key,              -- UUIDv7
  member_number         bigint unique not null,        -- visible: "Socio #10234"
  email                 citext unique not null,
  email_verified        boolean not null default false,
  password_hash         text,                          -- null si solo usa login social
  role                  text not null check (role in ('CUSTOMER','STAFF','MANAGER','ADMIN')),
  status                text not null default 'ACTIVE' check (status in ('ACTIVE','DISABLED','DELETED')),
  must_change_password  boolean not null default false, -- AUTH-R20/R22
  terms_accepted_at     timestamptz,                   -- AUTH-R1 (solo CUSTOMER)
  created_at            timestamptz not null default now(),
  deleted_at            timestamptz
);

create table auth_identity (            -- proveedores vinculados
  user_id     uuid references app_user,
  provider    text check (provider in ('GOOGLE','APPLE')),
  subject     text not null,            -- "sub" del id_token
  primary key (provider, subject)
);

create table device_session (           -- una por dispositivo mobile o por login de staff
  id                  uuid primary key,
  user_id             uuid not null references app_user,
  client              text not null check (client in ('MOBILE','ADMIN')),
  platform            text,                       -- android | ios (solo MOBILE)
  refresh_hash        text not null,              -- SHA-256 del refresh token
  token_family        uuid not null,
  member_secret_enc   bytea,                      -- cifrado (solo MOBILE + CUSTOMER)
  created_at          timestamptz not null,
  last_used_at        timestamptz not null,
  revoked_at          timestamptz
);

create table verification_code (        -- verificación de email y recuperación (AUTH-R2, R9)
  id           uuid primary key,
  user_id      uuid not null references app_user,
  purpose      text not null check (purpose in ('VERIFY_EMAIL','RESET_PASSWORD')),
  code_hash    text not null,             -- HMAC-SHA256(code, pepper)
  attempts     int not null default 0,    -- máx. 5
  expires_at   timestamptz not null,      -- 30 min (VERIFY) / 15 min (RESET)
  consumed_at  timestamptz,
  created_at   timestamptz not null
);
create unique index on verification_code (user_id, purpose) where consumed_at is null;  -- un código vigente por propósito

-- módulo profile
create table profile (
  user_id           uuid primary key references app_user,
  first_name        text not null,
  last_name         text,
  phone             text,
  birth_date        date,
  birth_date_locked boolean not null default false,
  favorite_drink    text,
  avatar_key        text,              -- clave en object storage
  updated_at        timestamptz not null
);
```

`member_number` sale de una secuencia que arranca en 10000. Es el "código corto" de respaldo descrito en `architecture.md` §4.

Los códigos de 6 dígitos se generan con `SecureRandom`. Pedir uno nuevo marca el anterior como consumido (índice único parcial). Al agotar los 5 intentos, el código se consume y hay que pedir otro.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| POST | `/auth/register` | `{ email, password, firstName, acceptTerms }` → tokens + usuario | R1, R2 |
| POST | `/auth/verify-email` | `{ code }` (autenticado) | R2 |
| POST | `/auth/verify-email/resend` | Reenvía el código (autenticado, 1/min) | R2 |
| POST | `/auth/login` | Login con email | R5, R7 |
| POST | `/auth/oauth/google` | `{ idToken, nonce }` | R3 |
| POST | `/auth/oauth/apple` | `{ idToken, nonce, firstName? }` (fase 2) | R3, R4 |
| POST | `/auth/refresh` | Rotación de tokens | R6 |
| POST | `/auth/logout` | Cierra la sesión del dispositivo | R8 |
| POST | `/auth/password/forgot` | `{ email }` → siempre `202` | R9 |
| POST | `/auth/password/reset/verify` | `{ email, code }` → `{ resetToken }` (10 min) | R9 |
| POST | `/auth/password/reset` | `{ resetToken, newPassword }` | R9, R10 |
| GET | `/me` | Cuenta + perfil | R11, R14 |
| PATCH | `/me/profile` | Edición parcial | R11, R12 |
| PUT | `/me/avatar` | `multipart/form-data` | R13 |
| DELETE | `/me` | Elimina la cuenta | R15–R17 |

**Respuesta de login, registro y OAuth:**
```json
{
  "accessToken": "eyJ…",
  "refreshToken": "rt_…",
  "expiresIn": 900,
  "memberSecret": "base32…",
  "user": { "id": "0193…", "memberNumber": 10234, "firstName": "Ana", "emailVerified": false }
}
```

El registro devuelve la sesión iniciada para que el socio entre directo, sin un login extra (NF1).

**Errores:** `AUTH_INVALID_CREDENTIALS`, `AUTH_EMAIL_TAKEN`, `AUTH_EMAIL_NOT_VERIFIED`, `AUTH_ACCOUNT_DISABLED`, `AUTH_CODE_INVALID`, `AUTH_CODE_EXPIRED`, `AUTH_CODE_ATTEMPTS_EXCEEDED`, `AUTH_OAUTH_TOKEN_INVALID`, `RATE_LIMITED`, `PROFILE_BIRTHDATE_LOCKED`, `ACCOUNT_HAS_CREDIT_BALANCE`.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol mínimo | Req. |
|---|---|---|---|
| POST | `/auth/login` | — (rechaza `CUSTOMER`) | R21 |
| POST | `/auth/refresh` | — | R23 |
| POST | `/auth/logout` | STAFF | R24 |
| POST | `/auth/password/change` | STAFF | R22 |
| GET | `/me` | STAFF | R21, R22 |
| GET | `/members?q=` | STAFF | R18 |
| GET | `/members/{id}` | STAFF | R18 |
| PATCH | `/members/{id}/birth-date` | MANAGER | R12 |
| POST | `/members/{id}/disable` · `/enable` | MANAGER | R19 |

**Errores adicionales del admin:** `AUTH_PASSWORD_CHANGE_REQUIRED` (R22).

Los tokens de staff no llevan `member_secret`. El JWT incluye el claim `role`, y Spring Security mapea la jerarquía `ADMIN > MANAGER > STAFF` con `RoleHierarchy`. La cadena de filtros de `/api/mobile/**` solo acepta `CUSTOMER`, y la de `/api/admin/**` solo roles de staff (constitution P8).

## Flujos

### Registro con email y verificación
1. `POST /auth/register` crea `app_user` + `profile`, guarda `terms_accepted_at`, genera el código `VERIFY_EMAIL`, publica `UserRegistered` y devuelve la sesión.
2. Un listener envía el email con el código vía `MailSender` (SMTP; Mailpit en local), fuera de la transacción.
3. La app muestra la pantalla "Ingresá el código" con opción de "Hacerlo después". El home muestra un banner hasta que se verifica.
4. `POST /auth/verify-email` valida el código, marca `email_verified` y publica `EmailVerified`.

### Recuperación de contraseña
```
forgot(email):
  si existe CUSTOMER activo con password → crear código RESET_PASSWORD, enviar email
  siempre → 202 (mismo tiempo de respuesta aproximado)

verify(email, code):
  código vigente, intentos < 5, hash coincide → consumir código, devolver resetToken (JWT firmado, 10 min, propósito RESET, jti de un solo uso)
  si no → attempts++ → AUTH_CODE_INVALID / EXPIRED / ATTEMPTS_EXCEEDED

reset(resetToken, newPassword):
  validar token y jti no usado → nuevo hash → revocar todas las device_session del usuario (R10)
```
Una cuenta creada solo con Google no tiene contraseña: `forgot` no envía nada (respuesta igual) y la app sugiere "Continuar con Google".

### Login social (Google)
1. La app obtiene el `idToken` con Credential Manager (Android, `GetSignInWithGoogleOption` con el **Web client ID** como `serverClientId`) o con Google Sign-In for iOS, mediante `expect/actual`.
2. El backend valida firma, `iss`, expiración y `nonce` contra las JWKs de Google, y que `aud` sea uno de los client IDs configurados (`GOOGLE_OAUTH_CLIENT_IDS`: Web + iOS).
3. Busca `auth_identity(GOOGLE, sub)`. Si no existe, busca por email verificado y vincula (R3). Si tampoco existe, crea la cuenta (`email_verified = true`, nombre del token).

### Refresh con detección de reutilización
```
refresh(rt):
  s = session by sha256(rt)
  if s == null → 401
  if s.revoked_at != null → revocar todas las sesiones con s.token_family → 401   (R6)
  marcar s revocada; crear sesión nueva con la misma token_family y el mismo member_secret
```
Para tolerar dos requests concurrentes con el mismo refresh token, se acepta el token recién rotado durante 10 segundos.

### Bootstrap del primer ADMIN (R20)
`ApplicationRunner` en el módulo `identity`, dentro de una transacción con `pg_advisory_xact_lock` para que dos instancias no lo creen dos veces. Crea el usuario con `role = ADMIN`, `email_verified = true` y `must_change_password = true`, y escribe en el log solo el email.

### Sesión de staff en el BFF (R21–R24)
- **Stack del BFF:** Node.js + TypeScript con Fastify, `@fastify/session` y un store en PostgreSQL (schema `bff`, misma base que el backend en local).
- La sesión guarda `{ accessToken, refreshToken, accessExpiresAt, user }`. La cookie (`mana_admin_sid`) es httpOnly, `Secure` (salvo en `localhost`) y `SameSite=Lax`.
- **CSRF:** patrón *double submit*. El BFF entrega el token en `GET /bff/session` y exige el header `X-CSRF-Token` en todo método distinto de `GET`.
- **Refresh:** si al proxy le falta menos de 60 s para que venza el access token, el BFF lo renueva antes de reenviar la request. Si el refresh falla, destruye la sesión y responde `401`; el admin redirige a login.
- **Endpoints propios del BFF:** `POST /bff/login`, `POST /bff/logout`, `GET /bff/session`. El resto, `/bff/api/*`, se reenvía a `/api/admin/v1/*` con el JWT del staff.

### Eliminación de cuenta (R17)
En una sola transacción: `status = DELETED`, email reemplazado por `deleted+<id>@invalid`, perfil vaciado, sesiones revocadas, avatar borrado del storage y evento `UserDeleted`. Los demás módulos escuchan ese evento: `notifications` borra dispositivos e inbox, `tournaments` y `events` cancelan inscripciones futuras. Los ledgers conservan el `user_id`, que ya no se puede asociar a una persona.

## Configuración

| Variable | Uso |
|---|---|
| `JWT_SIGNING_KEY` | Clave privada RS256 (PEM). En el perfil `local`, si falta, se genera una al arrancar. |
| `CODE_PEPPER` | Secreto para el HMAC de los códigos de 6 dígitos |
| `MEMBER_SECRET_ENCRYPTION_KEY` | Clave AES-256 para cifrar `member_secret` |
| `GOOGLE_OAUTH_CLIENT_IDS` | Client IDs aceptados como `aud` (Web, iOS), separados por coma |
| `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD` | Primer ADMIN (R20) |
| `SPRING_MAIL_*` | SMTP (Mailpit en local) |

## Mobile

- **Identificadores:** `applicationId` / bundle ID `mana.mobile.app` (dev: `mana.mobile.app.dev`), paquete Kotlin `mana.mobile.app`. Ver `architecture.md` §8.
- **Flavors:** `dev` (apunta al backend local: `http://10.0.2.2:8080` en emulador; HTTP en claro permitido solo en debug vía `network_security_config.xml`) y `prod`.
- **Almacenamiento seguro** (`expect/actual SecureStore`): EncryptedSharedPreferences/Keystore en Android y Keychain en iOS (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`).
- **Ktor**: plugin `Auth` con `bearer { refreshTokens { … } }` y un mutex para que un solo refresh esté en vuelo a la vez. Un `401` después del refresh cierra la sesión.
- **Estado de sesión**: `SessionRepository` expone `StateFlow<SessionState>` (`Unknown | LoggedOut | LoggedIn(user)`), y la navegación raíz reacciona a ese estado.
- **Pantallas de esta fase:**
  - Splash (resuelve `SessionState` y consulta `/app-config`)
  - Bienvenida (R0)
  - Registro → Ingresá el código de verificación (con "Hacerlo después")
  - Login con email
  - Recuperar contraseña: email → código → nueva contraseña
  - Home provisorio: saludo con el nombre, banner de email sin verificar y botón "Cerrar sesión" (lo reemplaza el home real de las features 02+)

## Admin web

- React + TypeScript con Vite, React Router y TanStack Query. Habla solo con el BFF (`/bff/*`).
- **Pantallas de esta fase:** Login, Cambio de contraseña obligatorio (R22), layout protegido con el nombre y rol del staff y botón "Cerrar sesión".

## Decisiones
- **Tokens propios en vez de Firebase Auth/Keycloak**: menos piezas para una sola cafetería, y control total sobre `member_secret`. Si crece, se puede migrar a Keycloak manteniendo los contratos.
- **Email no verificado puede sumar puntos**: prioriza no perder la primera compra (R2).
- **Códigos de 6 dígitos en vez de enlaces**: funcionan sin dominio propio y se prueban en local.
- **Sesión de staff del lado del servidor**: los JWT del staff nunca llegan al navegador.
