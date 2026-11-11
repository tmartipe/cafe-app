# Arquitectura

## 1. Vista general

```mermaid
flowchart LR
  subgraph Clientes
    M[App mobile<br/>KMP + Compose MP<br/>Android / iOS]
    A[Admin panel<br/>React]
  end

  BFF[BFF admin<br/>Node.js]

  subgraph Backend[Spring Boot - monolito modular]
    MAPI["/api/mobile/v1"]
    AAPI["/api/admin/v1"]
    MOD[Módulos de dominio<br/>identity · profile · loyalty · credits<br/>coupons · events · tournaments · notifications]
    JOBS[Jobs programados<br/>vencimientos · campañas · recordatorios]
  end

  DB[(PostgreSQL)]
  S3[(Object storage)]
  FCM[Firebase Cloud Messaging]

  M -- HTTPS + JWT --> MAPI
  A -- cookie httpOnly --> BFF
  BFF -- JWT de servicio + usuario --> AAPI
  MAPI --> MOD
  AAPI --> MOD
  JOBS --> MOD
  MOD --> DB
  MOD --> S3
  MOD --> FCM
  FCM --> M
```

**Decisión:** la app mobile consume Spring directamente, sin BFF. La API mobile tiene sus propios controladores y DTOs, que pueden incluir endpoints de agregación por pantalla (ej. `GET /home`). Si a futuro el backend se divide en servicios, estos endpoints se extraen a un BFF mobile.

## 2. Roles

| Rol | Quién | Acceso |
|---|---|---|
| `CUSTOMER` | Cliente de la cafetería | API mobile |
| `STAFF` | Personal en caja | Admin: escanear código de socio, sumar puntos, cargar o descontar créditos, canjear cupones y premios, check-in de eventos |
| `MANAGER` | Encargado | Todo lo de `STAFF` + gestionar catálogo de premios, cupones, eventos, torneos y campañas; ajustes manuales |
| `ADMIN` | Dueño / técnico | Todo + configuración, usuarios del staff y reportes |

Los roles de staff son jerárquicos: `ADMIN ⊃ MANAGER ⊃ STAFF`. Un usuario staff no usa la app mobile con el mismo rol; si también es cliente, tiene una cuenta `CUSTOMER` separada.

## 3. Autenticación

- **Clientes mobile**: el backend emite tokens propios.
  - Access token JWT firmado (RS256), duración de 15 minutos.
  - Refresh token opaco, duración de 30 días, con **rotación**: cada uso emite uno nuevo e invalida el anterior. Si se reutiliza un refresh token ya rotado, se revoca toda la familia de tokens.
  - En el dispositivo, los tokens se guardan en Keystore (Android) o Keychain (iOS).
- **Métodos de login**: email + contraseña, Google y Sign in with Apple. Apple es obligatorio en iOS si se ofrece login social.
- **Staff**: login en el admin vía BFF. El BFF guarda la sesión en una cookie httpOnly y llama al backend con el JWT del usuario staff.

## 4. Código de socio (QR)

Es el mecanismo común con el que el staff identifica a un cliente en caja para sumar puntos, cargar o descontar créditos y canjear cupones o premios.

- Al iniciar sesión, el backend entrega al dispositivo un `member_secret` (32 bytes aleatorios por usuario y dispositivo), que se guarda en almacenamiento seguro.
- La app genera un QR con este contenido: `CAFE1:<member_public_id>:<totp>`, donde `totp` es un TOTP de 6 dígitos con paso de 30 segundos (RFC 6238) calculado con `member_secret`.
- El QR **funciona sin conexión** y rota cada 30 segundos. Un screenshot deja de servir en menos de un minuto.
- El backend valida aceptando una ventana de ±1 paso. Además, un mismo `(member, step)` solo se acepta una vez por operación de valor, como protección anti-replay.
- Se muestra también un **código corto alfanumérico** de respaldo, para tipear a mano si falla la cámara.

Ver detalle en [`features/02-loyalty-points/design.md`](features/02-loyalty-points/design.md).

## 5. Convenciones de API

| Tema | Convención |
|---|---|
| Base | `/api/mobile/v1`, `/api/admin/v1` |
| Formato | JSON, campos en `camelCase`, fechas en ISO-8601 UTC (`2026-11-11T17:00:00Z`) |
| IDs | UUIDv7 como string |
| Dinero | `{ "amountMinor": 150000, "currency": "ARS" }` |
| Paginación | Por cursor: `?cursor=…&limit=20` → `{ "items": [], "nextCursor": "…" }` |
| Errores | RFC 9457: `{ "type", "title", "status", "detail", "code", "errors"? }` |
| Idempotencia | Header `Idempotency-Key` (UUID) obligatorio en operaciones con valor. Se guarda 24 horas. |
| Headers de cliente | `X-App-Version`, `X-Platform` (`android`/`ios`), `Accept-Language` |
| Versión mínima | `GET /api/mobile/v1/app-config` devuelve `minSupportedVersion`, `latestVersion` y feature flags. Si la app está por debajo del mínimo, muestra una pantalla de actualización obligatoria. |
| Rate limiting | Login: 5 intentos/min por IP+email. Endpoints de staff de valor: 60/min por actor. |

### Endpoint de agregación del home

`GET /api/mobile/v1/home` devuelve en una sola llamada el saldo de puntos, el saldo de créditos, los cupones activos (top 3), el próximo evento, los torneos con inscripción abierta y la cantidad de notificaciones no leídas. Cada sección es opcional y se omite si su módulo falla, para que el home cargue igual.

## 6. Módulos backend

| Módulo | Responsabilidad | Publica eventos |
|---|---|---|
| `identity` | Cuentas, credenciales, tokens, roles, `member_secret` | `UserRegistered`, `EmailVerified`, `UserDeleted` |
| `profile` | Datos personales y avatar | `ProfileUpdated` |
| `loyalty` | Ledger de puntos, reglas de acumulación, catálogo y canje de premios, vencimientos | `PointsEarned`, `RewardRedeemed`, `PointsExpiringSoon` |
| `credits` | Ledger de créditos de tienda | `CreditsAdded`, `CreditsSpent` |
| `coupons` | Plantillas, asignación, canje | `CouponAssigned`, `CouponsAssignedBatch`, `CouponExpiringSoon` |
| `events` | Eventos, RSVP, check-in | `EventPublished`, `EventChanged`, `EventCancelled`, `EventReminderDue` |
| `tournaments` | Torneos, inscripciones, lista de espera, resultados | `TournamentPublished`, `TournamentChanged`, `TournamentCancelled`, `TournamentRegistrationConfirmed`, `TournamentReminderDue`, `TournamentResultsPublished` |
| `notifications` | Dispositivos, preferencias, inbox, campañas, envío FCM | — (consume eventos de todos) |

## 7. Estructura de repos

```
cafe-app/
├── backend/            # Spring Boot (Gradle)
├── mobile/             # KMP
│   ├── shared/         # domain, data (Ktor, Room), presentation (ViewModels)
│   ├── composeApp/     # UI Compose Multiplatform + entry Android
│   └── iosApp/         # wrapper Xcode
├── admin-bff/          # Node.js
├── admin-web/          # React
├── api/                # openapi-mobile.yaml, openapi-admin.yaml
└── specs/              # este directorio
```

## 8. Glosario

| Término | Definición |
|---|---|
| **Socio** | Cliente registrado en la app |
| **Código de socio** | QR rotativo (o código corto) que identifica al socio en caja |
| **Puntos** | Unidad de fidelidad que se gana comprando y se canjea por premios. No tiene valor monetario. |
| **Premio** | Ítem del catálogo que se obtiene canjeando puntos (ej. un café gratis) |
| **Créditos** | Saldo en pesos que el staff carga en caja y que el socio usa para pagar en la cafetería. Sí tiene valor monetario. |
| **Cupón** | Descuento asignado a un socio, con reglas de uso y vigencia |
| **Ledger** | Registro append-only de movimientos de valor |
| **Sucursal** | Local físico. El modelo soporta varias desde el inicio aunque hoy haya una sola. |
