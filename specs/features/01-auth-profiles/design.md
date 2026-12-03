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
  terms_version         text,                          -- AUTH-R1: versión aceptada (solo CUSTOMER)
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
  installation_id     uuid,                       -- AUTH-R25 (solo MOBILE)
  device_model        text,                       -- opcional, informativo
  refresh_hash        text not null,              -- SHA-256 del refresh token
  token_family        uuid not null,
  member_secret_enc   bytea,                      -- cifrado (solo MOBILE + CUSTOMER)
  created_at          timestamptz not null,
  last_used_at        timestamptz not null,
  expires_at          timestamptz not null,       -- mobile: 30 días desde el último refresh; staff: 7 días fijos
  revoked_at          timestamptz,
  revoked_reason      text,                       -- ROTATED | REUSE_DETECTED | REPLACED | LOGOUT
  replaced_by         uuid references device_session  -- sesión creada al rotar (gracia del refresh)
);
-- AUTH-R25: una sesión activa por usuario e instalación
create unique index on device_session (user_id, installation_id) where revoked_at is null and installation_id is not null;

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

-- módulo profile (socios y staff: el staff también tiene first_name, AUTH-R20)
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

`member_number` sale de una secuencia que arranca en 10000. Es un dato visible para buscar al socio; **no** lo identifica en caja (eso lo hacen el QR y el código de caja, ver `architecture.md` §4).

Los códigos de 6 dígitos se generan con `SecureRandom`. Pedir uno nuevo marca el anterior como consumido (índice único parcial). Al agotar los 5 intentos, el código se consume y hay que pedir otro.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/app-config` | Público. Versiones por plataforma, términos vigentes, feature flags | R1, arquitectura §5 |
| POST | `/auth/register` | `{ email, password, firstName, acceptedTermsVersion, device }` → `AuthSession` | R1, R2, R25 |
| POST | `/auth/verify-email` | `{ code }` (autenticado) | R2 |
| POST | `/auth/verify-email/resend` | Reenvía el código (autenticado, 1/min) | R2 |
| POST | `/auth/login` | `{ email, password, device }` → `AuthSession` | R5, R7, R25 |
| POST | `/auth/oauth/google` | `{ idToken, nonce, acceptedTermsVersion, device }` → `AuthSession` | R3, R25 |
| POST | `/auth/oauth/apple` | `{ idToken, nonce, firstName?, lastName?, acceptedTermsVersion, device }` → `AuthSession` (fase 2; `404` mientras `appleSignIn` esté apagado) | R3, R4, R25 |
| POST | `/auth/refresh` | `{ refreshToken }` → `TokenPair` (sin bearer) | R6 |
| POST | `/auth/logout` | `{ refreshToken }` → `204`, idempotente (sin bearer) | R8 |
| POST | `/auth/password/forgot` | `{ email }` → siempre `202` | R9, R9b |
| POST | `/auth/password/reset/verify` | `{ email, code }` → `{ resetToken }` (10 min) | R9 |
| POST | `/auth/password/reset` | `{ resetToken, newPassword }` | R9, R10 |
| GET | `/me` | Cuenta + perfil | R11, R14 |
| PATCH | `/me/profile` | Edición parcial | R11, R12 |
| PUT | `/me/avatar` | `multipart/form-data` | R13 |
| DELETE | `/me` | Elimina la cuenta | R15–R17 |

**Objeto `device`** (AUTH-R25), en registro, login y OAuth:
```json
{ "installationId": "0193a1b2-…", "platform": "android", "model": "Pixel 8" }
```

**`AuthSession`** (registro, login y OAuth):
```json
{
  "tokens": { "accessToken": "eyJ…", "refreshToken": "rt_…", "tokenType": "Bearer", "expiresIn": 900 },
  "memberSecret": "base32…",
  "isNewAccount": true,
  "user": { "id": "0193…", "memberNumber": 10234, "firstName": "Ana", "emailVerified": false }
}
```
`isNewAccount` es `true` cuando el request creó la cuenta (registro o primer login social).

**`TokenPair`** (refresh): solo el objeto `tokens`. El `member_secret` del dispositivo no cambia ni se reenvía.

**`GET /app-config`** (según `X-Platform`):
```json
{
  "minSupportedVersion": "0.1.0",
  "latestVersion": "0.3.0",
  "storeUrl": "https://play.google.com/store/apps/details?id=mana.mobile.app",
  "terms": { "version": "2026-11", "termsUrl": "https://…/terminos", "privacyUrl": "https://…/privacidad" },
  "features": { "googleSignIn": true, "appleSignIn": false }
}
```

El registro devuelve la sesión iniciada para que el socio entre directo, sin un login extra (NF1).

**Errores:** `VALIDATION_FAILED`, `AUTH_UNAUTHENTICATED`, `AUTH_INVALID_CREDENTIALS`, `AUTH_EMAIL_TAKEN`, `AUTH_EMAIL_ALREADY_VERIFIED`, `AUTH_TERMS_OUTDATED`, `AUTH_REFRESH_INVALID`, `AUTH_RESET_TOKEN_INVALID`, `NOT_FOUND`, `AUTH_EMAIL_NOT_VERIFIED`, `AUTH_ACCOUNT_DISABLED`, `AUTH_CODE_INVALID`, `AUTH_CODE_EXPIRED`, `AUTH_CODE_ATTEMPTS_EXCEEDED`, `AUTH_OAUTH_TOKEN_INVALID`, `RATE_LIMITED`, `PROFILE_BIRTHDATE_LOCKED`, `ACCOUNT_HAS_CREDIT_BALANCE`.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol mínimo | Req. |
|---|---|---|---|
| POST | `/auth/login` | — (rechaza `CUSTOMER`) · `{ email, password }` → `StaffSession` | R21 |
| POST | `/auth/refresh` | — · `{ refreshToken }` → `TokenPair` | R23 |
| POST | `/auth/logout` | — · `{ refreshToken }` → `204` | R24 |
| POST | `/auth/password/change` | STAFF · `{ currentPassword, newPassword }` → `TokenPair` | R10, R22 |
| GET | `/me` | STAFF | R21, R22 |
| GET | `/members?q=` | STAFF | R18 |
| GET | `/members/{id}` | STAFF | R18 |
| PATCH | `/members/{id}/birth-date` | MANAGER | R12 |
| POST | `/members/{id}/disable` · `/enable` | MANAGER | R19 |

**`StaffSession`:** `{ tokens, user: { id, email, firstName, role, mustChangePassword } }`.

**Errores adicionales del admin:** `AUTH_PASSWORD_CHANGE_REQUIRED` (R22), `AUTH_CURRENT_PASSWORD_INVALID` (`422`, no `401`, para que el BFF no lo tome como sesión vencida) y `AUTH_PASSWORD_REUSED` (la nueva igual a la actual). El BFF suma `BFF_CSRF_INVALID` (`403`).

**Contratos:** la forma exacta de cada endpoint está en `api/openapi-mobile.yaml`, `api/openapi-admin.yaml` y `api/openapi-bff.yaml`. Si este diseño y el contrato difieren, se corrige primero el spec y después el contrato.

**Acceso solo desde el BFF (R26, R27):** todas las rutas `/api/admin/**` exigen `X-BFF-Key` (comparación en tiempo constante contra `BFF_API_KEY`); el filtro corre antes de la autenticación JWT. Solo con la clave válida el backend toma la IP de `X-Forwarded-For` (primer valor) para rate limiting y auditoría. En producción, `/api/admin/**` no se publica en el balanceador público.

Los tokens de staff no llevan `member_secret`. El JWT incluye el claim `role`, y Spring Security mapea la jerarquía `ADMIN > MANAGER > STAFF` con `RoleHierarchy`. La cadena de filtros de `/api/mobile/**` solo acepta `CUSTOMER`, y la de `/api/admin/**` solo roles de staff (constitution P8).

## Flujos

### Registro con email y verificación
1. `POST /auth/register` crea `app_user` + `profile` (email en minúsculas, contraseña con Argon2id), guarda `terms_version` y `terms_accepted_at`, publica `UserRegistered` y devuelve la sesión (`201`).
2. Un listener de `UserRegistered` (`@ApplicationModuleListener`: después del commit, en otro hilo) genera el código `VERIFY_EMAIL` y lo envía por email vía `JavaMailSender` (SMTP; Mailpit en local). El evento solo lleva el `userId`: el código no viaja en el evento porque los eventos quedan guardados en el registro de publicaciones de Spring Modulith (`event_publication`), que reintenta los que fallaron al reiniciar.
3. La app muestra la pantalla "Ingresá el código" con opción de "Hacerlo después". El home muestra un banner hasta que se verifica.
4. `POST /auth/verify-email` valida el código, marca `email_verified` y publica `EmailVerified`.
5. `POST /auth/verify-email/resend` emite un código nuevo (el anterior queda invalidado) con un límite de 1 por minuto por usuario.

**Códigos de 6 dígitos** (`VerificationCodeService`, compartido con la recuperación de contraseña): `SecureRandom`, se guarda `HMAC-SHA256(CODE_PEPPER, userId:propósito:código)`. Si no hay código vigente o venció → `AUTH_CODE_EXPIRED`; el quinto fallo y los siguientes → `AUTH_CODE_ATTEMPTS_EXCEEDED`; si no coincide → `AUTH_CODE_INVALID`. Los intentos fallidos se guardan aunque la respuesta sea un error.

**Guard de email verificado:** `EmailVerificationService.requireVerified(userId)` responde `403 AUTH_EMAIL_NOT_VERIFIED`. Lo llaman los services de canje, cupones y créditos antes de tocar saldos (un método de service y no una anotación, para respetar las capas).

### Recuperación de contraseña
```
forgot(email):
  si existe CUSTOMER activo con password      → crear código RESET_PASSWORD, enviar email con el código
  si existe CUSTOMER activo sin password      → enviar email "Tu cuenta usa Google/Apple" (R9b)
  siempre → 202 (el envío es asincrónico, así el tiempo de respuesta no delata nada)

verify(email, code):
  código vigente, intentos < 5, hash coincide → consumir código, devolver resetToken (JWT firmado, 10 min, propósito RESET, jti de un solo uso)
  si no → attempts++ → AUTH_CODE_INVALID / EXPIRED / ATTEMPTS_EXCEEDED

reset(resetToken, newPassword):
  validar token y jti no usado → nuevo hash → revocar todas las device_session del usuario (R10)
```

### Login social (Google)
1. La app obtiene el `idToken` con Credential Manager (Android, `GetSignInWithGoogleOption` con el **Web client ID** como `serverClientId`) o con Google Sign-In for iOS, mediante `expect/actual`.
2. El backend valida firma, `iss`, expiración y `nonce` contra las JWKs de Google, y que `aud` sea uno de los client IDs configurados (`GOOGLE_OAUTH_CLIENT_IDS`: Web + iOS).
3. Busca `auth_identity(GOOGLE, sub)`. Si existe, inicia sesión en esa cuenta.
4. Si no existe, busca una cuenta por email:
   - **verificada** → vincula el proveedor;
   - **sin verificar** → vincula, marca `email_verified = true`, pone `password_hash = null` y revoca sus sesiones (R3, protección contra el registro previo malicioso);
   - **no existe** → crea la cuenta (`email_verified = true`, nombre del token).
5. Exige la versión vigente de los términos (`422 AUTH_TERMS_OUTDATED`) y la guarda. Una cuenta `DISABLED` o `DELETED` → `403 AUTH_ACCOUNT_DISABLED`.

**Detalles de implementación (SCRUM-47, SCRUM-48):**
- El backend acepta `iss` `accounts.google.com` o `https://accounts.google.com` y exige `email_verified = true` en el token. El nonce es el valor en claro que generó la app (64 caracteres hexadecimales, `Uuid.random()`), comparado en tiempo constante.
- Al reclamar una cuenta sin verificar también se invalidan sus códigos pendientes. Las sesiones se revocan con el motivo `ACCOUNT_CLAIMED` (migración V4).
- `GoogleIdTokenVerifier` no es un `JwtDecoder` de Spring, para no chocar con el del resource server. Los tests usan tokens firmados con una clave propia.
- Android: `GetSignInWithGoogleOption` (botón explícito, siempre muestra el selector) con el Web client ID de `mobile/local.properties` (`google.webClientId`). Sin ese valor la app oculta el botón. No hace falta el plugin `google-services` ni `google-services.json` hasta que lleguen las notificaciones push.
- iOS: pendiente (SCRUM-49); `rememberGoogleSignIn` devuelve "no disponible" y el botón no se muestra.
- Pasos de consola: `docs/google-oauth.md`.

### Refresh con detección de reutilización
```
refresh(rt):
  s = session by sha256(rt)
  if s == null → 401
  if s.revoked_at != null → revocar todas las sesiones con s.token_family → 401   (R6)
  marcar s revocada; crear sesión nueva con la misma token_family y el mismo member_secret
```
Cada refresh token es una fila de `device_session`: rotar marca la fila `ROTATED`, guarda en `replaced_by` la fila nueva y conserva `token_family` y `member_secret_enc`. La búsqueda por hash toma un lock de fila (`FOR UPDATE`), así dos refresh simultáneos con el mismo token se ordenan.

**Gracia de 10 segundos:** si llega un token rotado hace menos de 10 s y la sesión que lo reemplazó sigue activa, se trata como un reintento del cliente que no recibió la respuesta: se rota esa sesión sucesora y se devuelve un par nuevo, sin revocar la familia. Pasada la gracia, es reutilización (R6).

**Vencimiento:** en mobile cada refresh extiende la sesión 30 días (un socio activo no vuelve a iniciar sesión); en staff el vencimiento de 7 días es fijo para toda la familia.

**Access token:** JWT RS256 con `iss = mana-backend`, `aud = mana-mobile`, `sub` = id del usuario, `sid` = sesión y `role`. El resto de `/api/mobile/v1/**` (salvo los endpoints con `security: []`) exige un access token válido.

### Bootstrap del primer ADMIN (R20)
`ApplicationRunner` en el módulo `identity`, dentro de una transacción con `pg_advisory_xact_lock` para que dos instancias no lo creen dos veces. Crea el usuario con `role = ADMIN`, `email_verified = true` y `must_change_password = true`, y escribe en el log solo el email.

### Sesión de staff en el BFF (R21–R24)
- **Stack del BFF:** Node.js + TypeScript con Fastify, `@fastify/session` y un store en PostgreSQL (schema `bff`, misma base que el backend en local).
- La sesión guarda `{ accessToken, refreshToken, accessExpiresAt, user }`. La cookie (`mana_admin_sid`) es httpOnly, `Secure` (salvo en `localhost`) y `SameSite=Lax`.
- **CSRF:** patrón *double submit*. El BFF entrega el token en `GET /bff/session` y exige el header `X-CSRF-Token` en todo método distinto de `GET`.
- **Refresh:** si al proxy le falta menos de 60 s para que venza el access token, el BFF lo renueva antes de reenviar la request. Si el refresh falla, destruye la sesión y responde `401`; el admin redirige a login.
- **Hacia el backend**, toda request lleva `X-BFF-Key` y `X-Forwarded-For` con la IP del navegador (R26, R27).
- **Vencimiento** (R23): la sesión del BFF y el refresh token del staff vencen a las 12 h sin uso o a los 7 días, lo que ocurra primero.
- **Endpoints propios del BFF** (contrato `api/openapi-bff.yaml`, que consume el admin web):

  | Método | Ruta | Descripción |
  |---|---|---|
  | GET | `/bff/health` | Estado del BFF |
  | POST | `/bff/login` | `{ email, password }` → `{ user, csrfToken }` + cookie de sesión |
  | POST | `/bff/logout` | Destruye la sesión → `204` |
  | GET | `/bff/session` | `{ user, csrfToken }` o `401` |
  | POST | `/bff/password/change` | Cambia la contraseña y guarda los tokens nuevos en la sesión → `{ user }` |

  El cambio de contraseña es propio del BFF (no pasa por el proxy) porque el backend devuelve tokens nuevos que el BFF tiene que guardar. El resto, `/bff/api/*`, se reenvía a `/api/admin/v1/*` con el JWT del staff, y su forma está en `openapi-admin.yaml`.

### Eliminación de cuenta (R17)
En una sola transacción: `status = DELETED`, email reemplazado por `deleted+<id>@invalid`, perfil vaciado, sesiones revocadas, avatar borrado del storage y evento `UserDeleted`. Los demás módulos escuchan ese evento: `notifications` borra dispositivos e inbox, `tournaments` y `events` cancelan inscripciones futuras. Los ledgers conservan el `user_id`, que ya no se puede asociar a una persona.

## Configuración

| Variable | Uso |
|---|---|
| `JWT_SIGNING_KEY` | Clave privada RS256 (PEM). En el perfil `local`, si falta, se genera una al arrancar. |
| `CODE_PEPPER` | Secreto para el HMAC de los códigos de 6 dígitos |
| `MEMBER_SECRET_ENCRYPTION_KEY` | Clave AES-256-GCM (32 bytes en Base64) para cifrar `member_secret`. El perfil `local` trae una fija de desarrollo. |
| `GOOGLE_OAUTH_CLIENT_IDS` | Client IDs aceptados como `aud` (Web, iOS), separados por coma |
| `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD` / `BOOTSTRAP_ADMIN_NAME` | Primer ADMIN (R20) |
| `BFF_API_KEY` | Secreto compartido backend ↔ BFF (R26). El BFF lo lee con el mismo nombre. |
| `TERMS_VERSION`, `TERMS_URL`, `PRIVACY_URL` | Términos vigentes que devuelve `app-config` (R1) |
| `SPRING_MAIL_*` | SMTP (Mailpit en local) |

## Mobile

- **Identificadores:** `applicationId` / bundle ID `mana.mobile.app` (dev: `mana.mobile.app.dev`), paquete Kotlin `mana.mobile.app`. Ver `architecture.md` §8.
- **Flavors:** `dev` (apunta al backend local: `http://10.0.2.2:8080` en emulador; HTTP en claro permitido solo en debug vía `network_security_config.xml`) y `prod`.
- **Almacenamiento seguro** (interfaz `SecureStore` con una implementación por plataforma, inyectada con `platformModule()`):
  - Android: AES-256-GCM con una clave de Android Keystore y el resultado en SharedPreferences privadas. No se usa EncryptedSharedPreferences porque `androidx.security:security-crypto` está deprecado. La clave no viaja en backups (además `allowBackup="false"`), así que un valor que no se puede descifrar se descarta.
  - iOS: Keychain, `kSecClassGenericPassword` con `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
  - La sesión (tokens, `memberSecret`, datos del socio) se guarda como un único valor JSON, así nunca queda a medio escribir. El `installationId` es un UUID v4 que se genera la primera vez.
- **Ktor**: dos clientes. El público (sin token) sirve para `app-config`, login, registro y refresh. El autenticado usa el plugin `Auth` con `bearer { refreshTokens { … } }`. `SessionRepository.refresh` tiene un mutex y recibe el refresh token del request que falló: si otro request ya renovó, devuelve el par nuevo sin llamar al backend.
- **Resultado del refresh**: un `401`/`400` del refresh cierra la sesión y la app vuelve a la bienvenida. Un error de red o `5xx` conserva la sesión y el request falla.
- **Estado de sesión**: `SessionRepository` expone `StateFlow<SessionState>` (`Unknown | LoggedOut | LoggedIn(user)`). `RootViewModel` lo combina con `app-config`: splash hasta resolver los dos, actualización obligatoria, bienvenida u home.
- **Navegación:** `navigation-compose` con dos grafos, uno sin sesión (bienvenida → registro) y otro con sesión (home, "Ingresá el código"). Al iniciar o cerrar sesión se cambia de grafo, así "volver" nunca cruza de uno al otro. Recién registrado (`SessionState.LoggedIn.promptEmailVerification`), el grafo con sesión arranca en "Ingresá el código"; "Hacerlo después" va al home, que muestra el banner hasta verificar.
- **Registro (AUTH-R1, NF1):** nombre, email, contraseña y aceptación de términos en una sola pantalla; la app valida lo mismo que el backend antes de enviar. Se envía la versión de términos de `app-config`; si el backend responde `AUTH_TERMS_OUTDATED`, la app vuelve a pedir `app-config` y desmarca la aceptación.
- **Código (AUTH-R2):** 6 dígitos, se envía solo al completar el sexto. "Reenviar código" queda bloqueado 60 s después de cada reenvío (o lo que diga `Retry-After`).
- **Pantallas de esta fase:**
  - Splash (resuelve `SessionState` y consulta `/app-config`)
  - Bienvenida (R0)
  - Registro → Ingresá el código de verificación (con "Hacerlo después")
  - Login con email
  - Recuperar contraseña: email → código → nueva contraseña
  - Home provisorio: saludo con el nombre, banner de email sin verificar y botón "Cerrar sesión" (lo reemplaza el home real de las features 02+)

## Admin web

- React + TypeScript con Vite, React Router y TanStack Query. Habla solo con el BFF (`/bff/*`).
- **Navegación:** `navigation-compose` con dos grafos, uno sin sesión (bienvenida → registro) y otro con sesión (home, "Ingresá el código"). Al iniciar o cerrar sesión se cambia de grafo, así "volver" nunca cruza de uno al otro. Recién registrado (`SessionState.LoggedIn.promptEmailVerification`), el grafo con sesión arranca en "Ingresá el código"; "Hacerlo después" va al home, que muestra el banner hasta verificar.
- **Registro (AUTH-R1, NF1):** nombre, email, contraseña y aceptación de términos en una sola pantalla; la app valida lo mismo que el backend antes de enviar. Se envía la versión de términos de `app-config`; si el backend responde `AUTH_TERMS_OUTDATED`, la app vuelve a pedir `app-config` y desmarca la aceptación.
- **Código (AUTH-R2):** 6 dígitos, se envía solo al completar el sexto. "Reenviar código" queda bloqueado 60 s después de cada reenvío (o lo que diga `Retry-After`).
- **Pantallas de esta fase:** Login, Cambio de contraseña obligatorio (R22), layout protegido con el nombre y rol del staff y botón "Cerrar sesión".

## Decisiones
- **Tokens propios en vez de Firebase Auth/Keycloak**: menos piezas para una sola cafetería, y control total sobre `member_secret`. Si crece, se puede migrar a Keycloak manteniendo los contratos.
- **Email no verificado puede sumar puntos**: prioriza no perder la primera compra (R2).
- **Códigos de 6 dígitos en vez de enlaces**: funcionan sin dominio propio y se prueban en local.
- **Sesión de staff del lado del servidor**: los JWT del staff nunca llegan al navegador.
