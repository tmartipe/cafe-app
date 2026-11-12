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

## CI (GitHub Actions)

Un solo workflow, [`.github/workflows/ci.yml`](.github/workflows/ci.yml), que en cada PR y en cada push a `main` corre solo lo que cambió:

| Job | Corre si cambia | Qué hace |
|---|---|---|
| Backend | `backend/`, `api/` | `./gradlew build`: tests con Testcontainers y verificación de módulos |
| Mobile · Android y shared | `mobile/`, `api/` | APK `devDebug` y tests de `shared` |
| Mobile · iOS | `mobile/`, `api/` | Compila el framework `Shared` y corre sus tests en el simulador (runner macOS) |
| Node · admin-bff / admin-web | `admin-bff/`, `admin-web/`, `api/` | `npm ci`, lint, type-check, tests y build |
| Contratos OpenAPI | `api/`, `redocly.yaml` | Verificador propio, lint de Redocly, versión y changelog, cambios incompatibles con oasdiff |
| **resultado** | siempre | Falla si falló algún job; los omitidos cuentan como OK |

**Protección de `main`** (Settings → Branches → Add rule): exigir PR, exigir solo el check **`resultado`** y no permitir push directo. No hay que marcar como obligatorios los demás jobs, porque se omiten cuando su carpeta no cambia.

Los `package-lock.json` de `admin-bff/` y `admin-web/` tienen que estar commiteados (`npm ci` los exige). Dependabot (`.github/dependabot.yml`) abre un PR semanal por grupo para actualizar acciones y dependencias.

## Convenciones

- Identificadores, paquetes y deep links: `specs/architecture.md` §8.
- Commits y PRs en español; cada PR referencia su ticket de Jira (`SCRUM-n`).
- Cada criterio de aceptación tiene un test que lo nombra por ID (`AUTH-R5: …`), según constitution P10.
