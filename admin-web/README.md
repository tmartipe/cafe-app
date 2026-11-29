# Admin web · Maná App

React 19 + TypeScript + Vite + React Router + TanStack Query. Habla solo con el BFF (`/bff/*`), que Vite reenvía a `http://127.0.0.1:3001` en desarrollo.

```powershell
npm install
npm run dev      # http://localhost:5173 (con el BFF corriendo)
npm test
```

## Sesión (SCRUM-60)
- `/login`: email y contraseña contra `POST /bff/login`. El navegador solo recibe la cookie httpOnly del BFF.
- El layout consulta `GET /bff/session`: sin sesión lleva a `/login`; con sesión muestra el nombre y el rol del staff y "Cerrar sesión" (manda el `X-CSRF-Token`).
- En local entrás con `admin@mana.local` / `cambiar-en-el-primer-login` (lo crea el backend al arrancar).

## Pendiente
- Cambio de contraseña obligatorio: SCRUM-62. Mientras tanto, una cuenta con "debe cambiar la contraseña" ve solo un aviso.
