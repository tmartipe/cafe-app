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

## Pendiente (tickets siguientes)
- Registro de publicaciones de eventos de Modulith (`spring-modulith-starter-jdbc`) con su migración: entra con el primer evento de dominio (SCRUM-40).
- Cadenas de seguridad JWT para `/api/mobile/**` y `/api/admin/**`: SCRUM-36 y SCRUM-58.
