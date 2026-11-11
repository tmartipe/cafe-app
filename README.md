# Maná App · monorepo `cafe-app`

App de fidelidad de la cafetería: tarjeta de puntos, créditos, cupones, eventos, torneos y notificaciones.

| Carpeta | Qué es | Stack |
|---|---|---|
| [`backend/`](backend) | API (`/api/mobile/v1`, `/api/admin/v1`) | Java 21, Spring Boot 4.1, Spring Modulith 2.1, PostgreSQL 16 |
| [`mobile/`](mobile) | App Android e iOS | Kotlin 2.4, Compose Multiplatform 1.12, AGP 9.3 |
| [`admin-bff/`](admin-bff) | BFF del admin panel | Node.js 24, TypeScript, Fastify |
| [`admin-web/`](admin-web) | Admin panel del staff | React 19, TypeScript, Vite |
| [`api/`](api) | Contratos OpenAPI (fuente de verdad) | OpenAPI 3.1 |
| [`specs/`](specs) | Specs SDD: constitution, arquitectura y features | Markdown |

Antes de cambiar comportamiento, se cambia el spec (`specs/README.md`).

## Requisitos

- Docker Desktop
- JDK 21 (o dejar que Gradle lo descargue con el toolchain)
- Android Studio con soporte para AGP 9.3 y el plugin de Kotlin Multiplatform
- Node.js 24 (`.nvmrc` en `admin-bff/` y `admin-web/`)
- Para iOS: una Mac con Xcode y XcodeGen

## Levantar todo en local

```powershell
# 1. Servicios: PostgreSQL :5432, S3 (SeaweedFS) :8333, Mailpit :1025 / UI :8025
copy .env.example .env
docker compose up -d

# 2. Backend → http://localhost:8080/actuator/health
cd backend; $env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat bootRun

# 3. BFF → http://127.0.0.1:3001/bff/health
cd admin-bff; copy .env.example .env; npm install; npm run dev

# 4. Admin web → http://localhost:5173
cd admin-web; npm install; npm run dev

# 5. App Android: abrir mobile/ en Android Studio y correr androidApp (variante devDebug)
```

## Convenciones

- Identificadores, paquetes y deep links: `specs/architecture.md` §8.
- Commits y PRs en español; cada PR referencia su ticket de Jira (`SCRUM-n`).
- Cada criterio de aceptación tiene un test que lo nombra por ID (`AUTH-R5: …`), según constitution P10.
