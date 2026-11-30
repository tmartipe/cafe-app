# Backend · Maná App

Spring Boot 4.1 · Java 21 · PostgreSQL 16 · Flyway.

## Correr en local

1. Desde la raíz del monorepo: `docker compose up -d`.
2. Correr el backend con el perfil `local`:
   ```powershell
   cd backend
   .\gradlew.bat bootRunLocal
   ```
3. `http://localhost:8080/actuator/health` debe responder `{"status":"UP"}`.

En IntelliJ aparece la run configuration **bootRunLocal** (`.run/`), tanto si abrís `backend/` como si abrís la raíz del repo (ahí se llama **backend: bootRunLocal**). Sirve para correr y para debuggear.

## Tests

```powershell
.\gradlew.bat test
```
Los tests de integración usan Testcontainers, así que Docker tiene que estar corriendo.

## Estructura de paquetes

Por capas, bajo `mana.backend` (constitution §3):

```
mana.backend
├── BackendApplication.java
├── config/          Configuración de Spring (beans, MVC, reloj) y config/properties (@ConfigurationProperties)
├── controller/      @RestController: solo HTTP (entrada/salida), sin lógica de negocio
├── service/         @Service: lógica de negocio y transacciones
├── repository/      @Repository: acceso a datos (Spring Data JPA o JdbcTemplate)
├── model/           Entidades JPA, enums y value objects del dominio
├── dto/             Requests y responses de la API, con la forma exacta del contrato OpenAPI
├── exception/       ApiException, códigos de error y GlobalExceptionHandler (RFC 9457)
├── security/        Spring Security: cadenas de filtros, JWT, handlers
└── common/          Utilidades transversales que no son de una capa (logging, interceptores web)
```

Reglas, verificadas por `ArchitectureTest` (ArchUnit) en cada build:
- `controller → service → repository`: un controller nunca usa un repository, y un repository nunca usa un service.
- `model` y `dto` no dependen de ninguna capa.
- No hay dependencias cíclicas entre paquetes.
- Los nombres siguen la capa: `*Controller`, `*Repository`, y los services llevan `@Service`.

Cuando un paquete crezca mucho, se agrupa por dominio *dentro* de la capa (por ejemplo `service/auth/`, `service/loyalty/`), sin cambiar las reglas.

## Piezas transversales (SCRUM-11)

| Pieza | Uso desde un módulo |
|---|---|
| **Errores RFC 9457** | `throw new ApiException(HttpStatus.CONFLICT, "AUTH_EMAIL_TAKEN")`. El título sale de `messages.properties` (`problem.<CODE>.title`). Bean Validation, JSON inválido, 404, 405, etc. ya salen como Problem con su `code`. |
| **Rate limiting** | `rateLimiter.consume(RateLimitKey.of("login", email, ip), 5, Duration.ofMinutes(1))` lanza `RateLimitExceededException` → `429 RATE_LIMITED` con `Retry-After`. Ventana fija en PostgreSQL; las claves se guardan hasheadas. |
| **Cliente mobile** | En `/api/mobile/**`, `X-App-Version` y `X-Platform` son obligatorios. `MobileClient.from(request)` devuelve versión y plataforma ya validadas. |
| **Logs** | `logback-spring.xml` enmascara contraseñas, tokens, códigos de 6 dígitos y secretos (AUTH-NF3). Igual: no loguear datos sensibles a propósito. |
| **Reloj** | Inyectar `java.time.Clock` (UTC) en lugar de `Instant.now()`, para poder testear el paso del tiempo. |

`GET /api/mobile/v1/app-config` se configura en `application.yml` (`mana.app-config.*`), con variables de entorno para las versiones mínimas por plataforma (`APP_ANDROID_MIN_VERSION`, `APP_IOS_MIN_VERSION`), los términos (`TERMS_VERSION`, `TERMS_URL`, `PRIVACY_URL`) y los feature flags (`FEATURE_GOOGLE_SIGN_IN`, `FEATURE_APPLE_SIGN_IN`).

## Pendiente (tickets siguientes)
- Registro de publicaciones de eventos (`spring-modulith-starter-jdbc`, solo para eventos de dominio confiables; no se usan los módulos de Modulith): entra con el primer evento (SCRUM-40).
- Cadenas de seguridad JWT para `/api/mobile/**` y `/api/admin/**`: SCRUM-36 y SCRUM-58.
