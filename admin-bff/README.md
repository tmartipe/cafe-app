# BFF admin · Maná App

Node.js 24 + TypeScript + Fastify. El admin web habla solo con este BFF, que guarda la sesión del staff y reenvía las requests a `/api/admin/v1` del backend (ver `specs/features/01-auth-profiles/design.md`, "Sesión de staff en el BFF").

```powershell
copy .env.example .env
npm install
npm run dev      # http://127.0.0.1:3001/bff/health
npm test
```

## Pendiente
- Sesión en PostgreSQL, cookie httpOnly, CSRF y refresh del JWT: SCRUM-59.
- Tipos generados desde `api/openapi-admin.yaml`: SCRUM-23.
