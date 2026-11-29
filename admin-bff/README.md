# BFF admin · Maná App

Node.js 24 + TypeScript + Fastify. El admin web habla solo con este BFF, que guarda la sesión del staff y reenvía las requests a `/api/admin/v1` del backend (ver `specs/features/01-auth-profiles/design.md`, "Sesión de staff en el BFF").

```powershell
copy .env.example .env
npm install
npm run dev      # http://127.0.0.1:3001/bff/health
npm test
```

## Sesión del staff (SCRUM-59)
- `POST /bff/login`, `GET /bff/session`, `POST /bff/logout`, `POST /bff/password/change` y el proxy `/bff/api/*` → `/api/admin/v1/*` (contrato: `api/openapi-bff.yaml`).
- Al navegador solo le llega la cookie `mana_admin_sid` (httpOnly, `SameSite=Lax`, `Secure` salvo en localhost). Los JWT quedan en el BFF.
- CSRF: todo método distinto de `GET` exige `X-CSRF-Token` con el token que devuelven el login y `/bff/session`.
- El access token se renueva solo cuando le falta menos de un minuto. La sesión vence a las 12 h sin uso o a los 7 días.
- Hacia el backend, toda request lleva `X-BFF-Key` (`BFF_API_KEY`) y `X-Forwarded-For` con la IP del navegador.

## Pendiente
- Las sesiones se guardan en memoria (`MemorySessionStore`): si el BFF se reinicia, el staff vuelve a iniciar sesión. El diseño prevé PostgreSQL; se suma implementando `SessionStore` cuando agreguemos la dependencia `pg`.
