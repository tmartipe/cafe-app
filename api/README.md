# Contratos de la API

Fuente de verdad de la API (constitution P1, contract-first):

- `openapi-mobile.yaml` → `/api/mobile/v1` (SCRUM-21)
- `openapi-admin.yaml` → `/api/admin/v1` (SCRUM-22)

El cliente Ktor y los tipos TypeScript del BFF se generan desde estos archivos (SCRUM-23), y el CI falla si quedan desactualizados (SCRUM-20).
