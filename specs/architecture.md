# Arquitectura

## 1. Vista general

```mermaid
flowchart LR
  subgraph Clientes
    M[App mobile<br/>KMP + Compose MP<br/>Android / iOS]
    A[Admin panel<br/>React]
  end

  BFF[BFF admin<br/>Node.js]

  subgraph Backend[Spring Boot - monolito por capas]
    MAPI["/api/mobile/v1"]
    AAPI["/api/admin/v1"]
    MOD[Dominios<br/>identity · profile · loyalty · credits<br/>coupons · events · tournaments · notifications]
    JOBS[Jobs programados<br/>vencimientos · campañas · recordatorios]
  end

  DB[(PostgreSQL)]
  S3[(Object storage)]
  FCM[Firebase Cloud Messaging]

  M -- HTTPS + JWT --> MAPI
  A -- cookie httpOnly --> BFF
  BFF -- "red interna: X-BFF-Key + JWT del staff" --> AAPI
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
- **Métodos de login**: email + contraseña, Google y Sign in with Apple. Apple es obligatorio en iOS si se ofrece login social, así que debe estar listo **antes de publicar en el App Store**. Se implementa cuando esté la cuenta de Apple Developer; hasta entonces la app iOS ofrece email y Google.
- **Códigos por email**: la verificación de email y la recuperación de contraseña usan un **código de 6 dígitos** que el socio tipea en la app, no un enlace. Así no se necesita dominio propio ni App Links / Universal Links, y el flujo se prueba en local con Mailpit.
- **Staff**: login en el admin vía BFF. El BFF llama a `POST /api/admin/v1/auth/login`, guarda el access y el refresh token del staff **en una sesión del lado del servidor** y le entrega al navegador solo una cookie httpOnly con el ID de sesión (más un token CSRF). El navegador nunca ve los JWT. La sesión del staff vence a las 12 h sin uso o a los 7 días.
- **API admin solo desde el BFF**: `/api/admin/v1` no se expone a internet y además exige el header `X-BFF-Key` (secreto compartido). El BFF reenvía la IP del navegador en `X-Forwarded-For`, y el backend solo confía en ese header cuando la clave es válida.
- **Dispositivos mobile**: cada instalación de la app se identifica con un `installationId` (UUID aleatorio, no es una credencial). Hay una sola sesión activa por usuario e instalación.
- **Primer ADMIN**: al arrancar, si no existe ninguna cuenta `ADMIN`, el backend crea una con `BOOTSTRAP_ADMIN_EMAIL` y `BOOTSTRAP_ADMIN_PASSWORD`. Esa cuenta debe cambiar la contraseña en el primer login.

## 4. Código de socio (QR y código de caja)

Es el mecanismo común con el que el staff identifica a un cliente en caja para sumar puntos, cargar o descontar créditos y canjear cupones o premios. Hay dos formas de presentarlo, las dos generadas en el teléfono y sin conexión:

- Al iniciar sesión, el backend entrega al dispositivo un `member_secret` (32 bytes aleatorios por usuario y dispositivo), que se guarda en almacenamiento seguro.
- **QR**: la app genera un QR con este contenido: `CAFE1:<member_public_id>:<totp>`, donde `totp` es un TOTP de 6 dígitos con paso de 30 segundos (RFC 6238) calculado con `member_secret`. Rota cada 30 segundos: un screenshot deja de servir en menos de un minuto. El backend acepta una ventana de ±1 paso.
- **Código de caja**: debajo del QR se muestra un código numérico de **8 dígitos** (`4829 1307`) que **rota cada 3 minutos**, para tipear a mano cuando no se puede escanear. Es un TOTP de 8 dígitos con paso de 180 segundos, calculado con una clave derivada `cashier_key = HMAC-SHA1(member_secret, "mana-cashier-code-v1")`, de modo que no tiene relación con el TOTP del QR. **Identifica al socio por sí solo**: el staff no tipea el número de socio.
- El backend acepta el código de caja del paso actual y del anterior (validez máxima de 6 minutos), y el del paso siguiente solo durante los últimos 30 s del paso actual (reloj del teléfono adelantado).
- **Anti-replay**: un mismo `(socio, tipo de código, paso)` abre una sola sesión de escaneo.
- **El número de socio no identifica en caja.** Es un dato visible del perfil ("Socio #10234") y sirve para buscar al socio en el admin, pero no abre una sesión de escaneo ni permite operar (decisión del 03/12/2026: es fijo y se puede leer o adivinar).

Ver detalle en [`features/02-loyalty-points/design.md`](features/02-loyalty-points/design.md).

## 5. Convenciones de API

| Tema | Convención |
|---|---|
| Base | `/api/mobile/v1`, `/api/admin/v1` (backend) · `/bff` (BFF, lo consume el admin web) |
| Contratos | `api/openapi-mobile.yaml`, `api/openapi-admin.yaml`, `api/openapi-bff.yaml`. Esquemas compartidos (`Problem`, paginación, `Money`) en `api/common.yaml`, referenciados con `$ref` y unidos con Redocly para generar código. |
| Formato | JSON, campos en `camelCase`, fechas en ISO-8601 UTC (`2026-11-11T17:00:00Z`) |
| IDs | UUIDv7 como string |
| Dinero | `{ "amountMinor": 150000, "currency": "ARS" }` |
| Paginación | Por cursor: `?cursor=…&limit=20` → `{ "items": [], "nextCursor": "…" }` |
| Errores | RFC 9457: `{ "type", "title", "status", "detail", "code", "errors"? }`. `errors[]` = `{ "field", "code", "message" }` |
| Códigos HTTP | `400` validación (`VALIDATION_FAILED`) · `401` no autenticado o credenciales inválidas · `403` sin permiso, cuenta desactivada o acción pendiente · `404` no existe · `409` conflicto (duplicado) · `422` regla de negocio (código vencido, saldo insuficiente) · `429` rate limit con `Retry-After` |
| Campos | Email ≤ 254 caracteres, normalizado a minúsculas. Contraseña de 8 a 128 caracteres. Strings libres con `maxLength` siempre declarado. |
| Versionado de contratos | Cada YAML tiene su versión semántica en `info.version`: MAJOR solo con una ruta nueva (`/v2`), MINOR para cambios aditivos, PATCH para documentación. Todo cambio de contrato sube la versión y se registra en `api/CHANGELOG.md`. El CI rechaza cambios incompatibles dentro de una misma ruta. Detalle en `api/README.md`. |
| Idempotencia | Header `Idempotency-Key` (UUID) obligatorio en operaciones con valor. Se guarda 24 horas. |
| Headers de cliente | Mobile: `X-App-Version` y `X-Platform` (`android`/`ios`) obligatorios, `Accept-Language` opcional. Admin: `X-BFF-Key` y `X-Forwarded-For`, los pone el BFF. |
| Versión mínima | `GET /api/mobile/v1/app-config` devuelve, para la plataforma de `X-Platform`, `minSupportedVersion`, `latestVersion`, la URL de la tienda, los términos vigentes (versión y URLs) y feature flags. Si la app está por debajo del mínimo, muestra una pantalla de actualización obligatoria. |
| Rate limiting | Login: 5 intentos/min por IP+email. Endpoints de staff de valor: 60/min por actor. |

### Endpoint de agregación del home

`GET /api/mobile/v1/home` devuelve en una sola llamada el saldo de puntos, el saldo de créditos, los cupones activos (top 3), el próximo evento, los torneos con inscripción abierta y la cantidad de notificaciones no leídas. Cada sección es opcional y se omite si su módulo falla, para que el home cargue igual.

## 6. Dominios del backend

El código está organizado por capas (constitution §3). Estos dominios son agrupaciones lógicas: definen qué service es dueño de cada dato y qué eventos se publican. En los specs, "módulo X" significa "el dominio X" y "interfaz pública" significa "el service de ese dominio".


| Dominio | Responsabilidad | Publica eventos |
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
├── backend/            # Spring Boot 4.1 (Gradle)
├── mobile/             # KMP (Gradle)
│   ├── shared/         # KMP: domain, data (Ktor), presentation (ViewModels) y ui (Compose)
│   ├── androidApp/     # Entrada Android: Application, Activity, flavors dev/prod
│   └── iosApp/         # Proyecto Xcode generado con XcodeGen (project.yml)
├── admin-bff/          # Node.js
├── admin-web/          # React
├── api/                # openapi-mobile.yaml, openapi-admin.yaml, openapi-bff.yaml, common.yaml
├── infra/              # scripts de init de los servicios locales
├── scripts/            # utilidades del repo
├── docker-compose.yml  # entorno local
└── specs/              # este directorio
```

**Por qué `androidApp` separado:** desde AGP 9 el plugin de aplicación Android no puede aplicarse en un módulo multiplataforma. Es la estructura por defecto actual de JetBrains para proyectos KMP. Consecuencia: los *flavors* (`dev`/`prod`) y `BuildConfig` existen solo en `androidApp`; `shared` recibe la configuración (URL base, versión) por inyección de dependencias (`AppConfig`).

Los specs se importaron al monorepo con su historial (`scripts/bootstrap-repo.ps1`). El repo `app-spec` queda archivado.

## 8. Identificadores

| Qué | Valor |
|---|---|
| Nombre visible de la app | **Maná App** (en dev: "Maná App (dev)") |
| Android `applicationId` | `mana.mobile.app` (flavor `dev`: `mana.mobile.app.dev`) |
| iOS bundle ID | `mana.mobile.app` (configuración dev: `mana.mobile.app.dev`) |
| Paquete raíz Kotlin (mobile) | `mana.mobile.app` |
| Paquete raíz Java (backend) | `mana.backend`, por capas (`controller`, `service`, `repository`, …) |
| Esquema de deep links | `mana://` |
| Repositorio | Monorepo `cafe-app` en GitHub; CI con GitHub Actions |

El `applicationId` y el bundle ID **no se pueden cambiar** después de publicar en las tiendas.

## 9. Glosario

| Término | Definición |
|---|---|
| **Socio** | Cliente registrado en la app |
| **Código de socio** | QR rotativo (30 s) o código de caja de 8 dígitos (3 min) que identifica al socio en caja |
| **Número de socio** | Número fijo y visible del socio ("Socio #10234"). Sirve para buscarlo, no para identificarlo en caja |
| **Puntos** | Unidad de fidelidad que se gana comprando y se canjea por premios. No tiene valor monetario. |
| **Premio** | Ítem del catálogo que se obtiene canjeando puntos (ej. un café gratis) |
| **Créditos** | Saldo en pesos que el staff carga en caja y que el socio usa para pagar en la cafetería. Sí tiene valor monetario. |
| **Cupón** | Descuento asignado a un socio, con reglas de uso y vigencia |
| **Ledger** | Registro append-only de movimientos de valor |
| **Sucursal** | Local físico. El modelo soporta varias desde el inicio aunque hoy haya una sola. |
