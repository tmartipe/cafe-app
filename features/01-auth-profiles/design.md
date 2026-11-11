# 01 · Autenticación y perfiles — Diseño

## Modelo de datos

```sql
-- módulo identity
create table app_user (
  id              uuid primary key,              -- UUIDv7
  member_number   bigint unique not null,        -- visible: "Socio #10234"
  email           citext unique not null,
  email_verified  boolean not null default false,
  password_hash   text,                          -- null si solo usa login social
  role            text not null check (role in ('CUSTOMER','STAFF','MANAGER','ADMIN')),
  status          text not null default 'ACTIVE' check (status in ('ACTIVE','DISABLED','DELETED')),
  created_at      timestamptz not null default now(),
  deleted_at      timestamptz
);

create table auth_identity (            -- proveedores vinculados
  user_id     uuid references app_user,
  provider    text check (provider in ('GOOGLE','APPLE')),
  subject     text not null,            -- "sub" del id_token
  primary key (provider, subject)
);

create table device_session (
  id                  uuid primary key,
  user_id             uuid not null references app_user,
  platform            text not null,              -- android | ios
  refresh_hash        text not null,              -- SHA-256 del refresh token
  token_family        uuid not null,
  member_secret_enc   bytea not null,             -- cifrado con clave del servidor (KMS)
  created_at          timestamptz not null,
  last_used_at        timestamptz not null,
  revoked_at          timestamptz
);

create table one_time_token (            -- verificación de email y reseteo de contraseña
  token_hash  text primary key,
  user_id     uuid not null references app_user,
  purpose     text not null check (purpose in ('VERIFY_EMAIL','RESET_PASSWORD')),
  expires_at  timestamptz not null,
  used_at     timestamptz
);

-- módulo profile
create table profile (
  user_id          uuid primary key references app_user,
  first_name       text not null,
  last_name        text,
  phone            text,
  birth_date       date,
  birth_date_locked boolean not null default false,
  favorite_drink   text,
  avatar_key       text,              -- clave en object storage
  updated_at       timestamptz not null
);
```

`member_number` sale de una secuencia que arranca en 10000. Es el "código corto" de respaldo descrito en `architecture.md` §4.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| POST | `/auth/register` | Registro con email | R1, R2 |
| POST | `/auth/login` | Login con email | R5, R7 |
| POST | `/auth/oauth/{google\|apple}` | Body: `{ idToken, nonce, firstName? }` | R3, R4 |
| POST | `/auth/refresh` | Rotación de tokens | R6 |
| POST | `/auth/logout` | Cierra la sesión del dispositivo | R8 |
| POST | `/auth/verify-email/resend` | Reenvía la verificación | R2 |
| POST | `/auth/password/forgot` | Siempre responde `202` | R9 |
| POST | `/auth/password/reset` | `{ token, newPassword }` | R9, R10 |
| GET | `/me` | Cuenta + perfil | R11, R14 |
| PATCH | `/me/profile` | Edición parcial | R11, R12 |
| PUT | `/me/avatar` | `multipart/form-data` | R13 |
| DELETE | `/me` | Elimina la cuenta | R15–R17 |

**Respuesta de login:**
```json
{
  "accessToken": "eyJ…",
  "refreshToken": "rt_…",
  "expiresIn": 900,
  "memberSecret": "base32…",
  "user": { "id": "0193…", "memberNumber": 10234, "emailVerified": false }
}
```

**Errores:** `AUTH_INVALID_CREDENTIALS`, `AUTH_EMAIL_TAKEN`, `AUTH_EMAIL_NOT_VERIFIED`, `AUTH_ACCOUNT_DISABLED`, `PROFILE_BIRTHDATE_LOCKED`, `ACCOUNT_HAS_CREDIT_BALANCE`.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol mínimo | Req. |
|---|---|---|---|
| GET | `/members?q=` | STAFF | R18 |
| GET | `/members/{id}` | STAFF | R18 |
| PATCH | `/members/{id}/birth-date` | MANAGER | R12 |
| POST | `/members/{id}/disable` · `/enable` | MANAGER | R19 |

## Flujos

### Login social
1. La app obtiene el `idToken` con Credential Manager (Android) o AuthenticationServices (iOS), mediante `expect/actual`.
2. El backend valida firma, `aud`, `iss`, expiración y `nonce` contra las JWKs del proveedor.
3. Busca `auth_identity(provider, sub)`. Si no existe, busca por email verificado y vincula (R3). Si tampoco existe, crea la cuenta.
4. Apple solo envía el nombre en el primer login, por eso la app lo manda en `firstName`.

### Refresh con detección de reutilización
```
refresh(rt):
  s = session by sha256(rt)
  if s == null → 401
  if s.revoked_at != null → revocar todas las sesiones con s.token_family → 401   (R6)
  marcar s revocada; crear sesión nueva con la misma token_family y el mismo member_secret
```
Para tolerar dos requests concurrentes con el mismo refresh token, se acepta el token recién rotado durante 10 segundos.

### Eliminación de cuenta (R17)
En una sola transacción: `status = DELETED`, email reemplazado por `deleted+<id>@invalid`, perfil vaciado, sesiones revocadas, avatar borrado del storage y evento `UserDeleted`. Los demás módulos escuchan ese evento: `notifications` borra dispositivos e inbox, `tournaments` y `events` cancelan inscripciones futuras. Los ledgers conservan el `user_id`, que ya no se puede asociar a una persona.

## Mobile

- **Almacenamiento seguro** (`expect/actual SecureStore`): EncryptedSharedPreferences/Keystore en Android y Keychain en iOS (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`).
- **Ktor**: plugin `Auth` con `bearer { refreshTokens { … } }` y un mutex para que un solo refresh esté en vuelo a la vez.
- **Pantallas**: Bienvenida → Login / Registro → Verificá tu email (no bloqueante) → Home. Perfil → Editar perfil, Cambiar contraseña, Eliminar cuenta.
- **Estado de sesión**: `SessionRepository` expone `StateFlow<SessionState>` (`Unknown | LoggedOut | LoggedIn(user)`), y la navegación raíz reacciona a ese estado.

## Decisiones
- **Tokens propios en vez de Firebase Auth/Keycloak**: menos piezas para una sola cafetería, y control total sobre `member_secret`. Si crece, se puede migrar a Keycloak manteniendo los contratos.
- **Email no verificado puede sumar puntos**: prioriza no perder la primera compra (R2).
