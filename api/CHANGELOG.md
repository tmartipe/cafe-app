# Changelog de los contratos

Cada contrato tiene su propia versión semántica en `info.version`. Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).

| Contrato | Versión actual | Ruta |
|---|---|---|
| `openapi-mobile.yaml` | 1.0.0 | `/api/mobile/v1` |
| `openapi-admin.yaml` | 1.0.0 | `/api/admin/v1` |
| `openapi-bff.yaml` | 1.0.0 | `/bff` |
| `common.yaml` | 1.0.0 | — |

## openapi-mobile.yaml

### 1.0.0 — 2026-11-12
- Versión inicial: `app-config`, registro y verificación de email, login con email y Google, Apple (fase 2), refresh, logout, recuperación de contraseña y `GET /me` (SCRUM-21).

## openapi-admin.yaml

### 1.0.0 — 2026-11-12
- Versión inicial: login, refresh, logout y cambio de contraseña del staff, y `GET /me`, con `X-BFF-Key` (SCRUM-22).

## openapi-bff.yaml

### 1.0.0 — 2026-11-12
- Versión inicial: health, login, sesión, logout y cambio de contraseña del staff (SCRUM-63).

## common.yaml

### 1.0.0 — 2026-11-12
- Versión inicial: `Problem`, respuestas de error, `TokenPair`, `StaffUser` y tipos base (SCRUM-63).
