# 01 · Autenticación y perfiles — Tareas

> Formato: `- [ ] Tarea` → requisitos cubiertos · clave de Jira. Cada tarea incluye sus tests (constitution P10).
> Tablero: proyecto **SCRUM** en Jira. La fase actual cubre bienvenida, registro, login (email y Google), recuperación, logout y acceso del staff. Perfil y eliminación de cuenta quedan para una fase siguiente.

## Fase 0 · Fundaciones — epic SCRUM-5

### Monorepo y esqueletos — SCRUM-8
- [ ] Crear el repo en GitHub y mover specs y docker-compose → — · SCRUM-12
- [ ] Esqueleto del backend: Spring Boot 4 + Spring Modulith → — · SCRUM-13
- [ ] Esqueleto mobile: KMP + Compose Multiplatform (`mana.mobile.app`) → — · SCRUM-14
- [ ] Esqueleto del BFF admin: Node.js + TypeScript + Fastify → — · SCRUM-15
- [ ] Esqueleto del admin web: React + TypeScript + Vite → — · SCRUM-16

### CI en GitHub Actions — SCRUM-9
- [ ] Workflow del backend → — · SCRUM-17
- [ ] Workflow mobile (Android + compilación iOS) → — · SCRUM-18
- [ ] Workflow del BFF y del admin web → — · SCRUM-19
- [ ] Workflow del contrato OpenAPI → P1 · SCRUM-20

### Contrato OpenAPI de autenticación — SCRUM-10
- [ ] `common.yaml` (Problem, errores, TokenPair) y `openapi-bff.yaml` → R21–R24 · SCRUM-63
- [ ] `openapi-mobile.yaml` con los endpoints de auth → R0–R10, R25 · SCRUM-21
- [ ] `openapi-admin.yaml` con auth de staff → R21–R24, R26, R27 · SCRUM-22
- [ ] Generar cliente Ktor y tipos TypeScript → P1 · SCRUM-23

### Base transversal de la API — SCRUM-11
- [ ] Manejo global de errores RFC 9457 → — · SCRUM-24
- [ ] Enmascarado de datos sensibles en logs → NF3 · SCRUM-25
- [ ] Infraestructura de rate limiting → R7 · SCRUM-26
- [ ] `app-config` y pantalla de actualización obligatoria → arquitectura §5 · SCRUM-27

## Fase 1 · Autenticación de socios — epic SCRUM-6

### Bienvenida y sesión persistente — SCRUM-28
- [x] Backend: migraciones de identity y tokens con rotación → R5, R6, R25 · SCRUM-36
- [x] Mobile: `SecureStore` expect/actual (incluye `installationId`) → R5, R25 · SCRUM-37
- [x] Mobile: cliente Ktor con refresh y `SessionRepository` → R6 · SCRUM-38
- [x] Mobile: splash, bienvenida y home provisorio → R0 · SCRUM-39

### Registro con email y verificación por código — SCRUM-29
- [x] Backend: registro con Argon2id → R1, NF2 · SCRUM-40
- [x] Backend: códigos de 6 dígitos, email y verificación → R2 · SCRUM-41
- [x] Mobile: pantalla de registro → R1, NF1 · SCRUM-42
- [x] Mobile: pantalla de código y banner en el home → R2 · SCRUM-43

### Login con email — SCRUM-30
- [x] Backend: login con rate limiting → R5, R7 · SCRUM-44
- [x] Mobile: pantalla de login → R5, R7 · SCRUM-45

### Login con Google — SCRUM-31
- [x] Configurar los OAuth clients de Google (dev), guía en `docs/google-oauth.md` → R3 · SCRUM-46
- [x] Backend: validación del `idToken` y vinculación → R3 · SCRUM-47
- [x] Mobile Android: Credential Manager → R3 · SCRUM-48
- [ ] Mobile iOS: Google Sign-In (requiere Mac) → R3 · SCRUM-49

### Recuperación de contraseña — SCRUM-32
- [x] Backend: forgot, verify y reset → R9, R9b, R10 · SCRUM-50
- [x] Mobile: email → código → nueva contraseña → R9 · SCRUM-51

### Cerrar sesión — SCRUM-33
- [ ] Backend: logout → R8 · SCRUM-52
- [ ] Mobile: cerrar sesión y limpiar datos locales → R8 · SCRUM-53

### Verificación
- [ ] Test E2E del flujo de autenticación en Android → R0–R10 · SCRUM-35

### Fase 2 (bloqueada por Apple Developer + Mac)
- [ ] Sign in with Apple → R3, R4 · SCRUM-34

## Fase 1 · Acceso del staff — epic SCRUM-7

### Primer ADMIN — SCRUM-54
- [ ] Backend: `ApplicationRunner` de bootstrap → R20 · SCRUM-57

### Login y logout de staff — SCRUM-55
- [ ] Backend: auth admin, `X-BFF-Key`, `X-Forwarded-For` y seguridad por rol → R21, R23, R24, R26, R27, P8 · SCRUM-58
- [ ] BFF: sesión en servidor, CSRF, proxy con refresh y `/bff/password/change` → R21–R24, R26, R27 · SCRUM-59
- [ ] Admin web: login, layout protegido y logout → R21, R24 · SCRUM-60

### Cambio de contraseña obligatorio — SCRUM-56
- [ ] Backend: cambio de contraseña y bloqueo → R10, R22 · SCRUM-61
- [ ] Admin web: pantalla de cambio obligatorio → R22 · SCRUM-62

## Fase siguiente (sin tickets todavía)
- [ ] Perfil: GET/PATCH con bloqueo de fecha de nacimiento + avatar → R11–R14
- [ ] Eliminación de cuenta + `UserDeleted` → R15–R17
- [ ] Búsqueda y ficha de socios en el admin; desactivar cuenta → R18, R19
- [ ] Gestión de usuarios staff (alta, roles, reseteo de contraseña)
- [ ] Revisar checklists de App Store (eliminación de cuenta, Sign in with Apple) y Play Store (Data safety)
