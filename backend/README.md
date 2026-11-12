# Backend · Maná App

Spring Boot 4.1 + Spring Modulith 2.1 · Java 21 · PostgreSQL 16 · Flyway.

## Correr en local

1. Desde la raíz del monorepo: `docker compose up -d`.
2. Correr `BackendApplication` con el perfil `local`:
   ```powershell
   cd backend
   $env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat bootRun
   ```
3. `http://localhost:8080/actuator/health` debe responder `{"status":"UP"}`.

En IntelliJ: abrir la carpeta `backend/` como proyecto Gradle y agregar `SPRING_PROFILES_ACTIVE=local` a la run configuration.

## Tests

```powershell
.\gradlew.bat test
```
Los tests de integración usan Testcontainers, así que Docker tiene que estar corriendo.

## Módulos

Un paquete por módulo de Spring Modulith bajo `mana.backend` (`identity`, `profile`, …). `platform` es transversal (seguridad, errores, configuración). `ModularityTests` falla si un módulo accede a internos de otro.

## Piezas transversales (`platform`, SCRUM-11)

| Pieza | Uso desde un módulo |
|---|---|
| **Errores RFC 9457** | `throw new ApiException(HttpStatus.CONFLICT, "AUTH_EMAIL_TAKEN")`. El título sale de `messages.properties` (`problem.<CODE>.title`). Bean Validation, JSON inválido, 404, 405, etc. ya salen como Problem con su `code`. |
| **Rate limiting** | `rateLimiter.consume(RateLimitKey.of("login", email, ip), 5, Duration.ofMinutes(1))` lanza `RateLimitExceededException` → `429 RATE_LIMITED` con `Retry-After`. Ventana fija en PostgreSQL; las claves se guardan hasheadas. |
| **Cliente mobile** | En `/api/mobile/**`, `X-App-Version` y `X-Platform` son obligatorios. `MobileClient.from(request)` devuelve versión y plataforma ya validadas. |
| **Logs** | `logback-spring.xml` enmascara contraseñas, tokens, códigos de 6 dígitos y secretos (AUTH-NF3). Igual: no loguear datos sensibles a propósito. |
| **Reloj** | Inyectar `java.time.Clock` (UTC) en lugar de `Instant.now()`, para poder testear el paso del tiempo. |

`GET /api/mobile/v1/app-config` se configura en `application.yml` (`mana.app-config.*`), con variables de entorno para las versiones mínimas por plataforma (`APP_ANDROID_MIN_VERSION`, `APP_IOS_MIN_VERSION`), los términos (`TERMS_VERSION`, `TERMS_URL`, `PRIVACY_URL`) y los feature flags (`FEATURE_GOOGLE_SIGN_IN`, `FEATURE_APPLE_SIGN_IN`).

## Pendiente (tickets siguientes)
- Registro de publicaciones de eventos de Modulith (`spring-modulith-starter-jdbc`) con su migración: entra con el primer evento de dominio (SCRUM-40).
- Cadenas de seguridad JWT para `/api/mobile/**` y `/api/admin/**`: SCRUM-36 y SCRUM-58.
