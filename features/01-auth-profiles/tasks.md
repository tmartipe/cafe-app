# 01 · Autenticación y perfiles — Tareas

> Formato: `- [ ] Tarea` → requisitos cubiertos. Cada tarea incluye sus tests.

## Backend
- [ ] **1.1** Migración Flyway: `app_user`, `auth_identity`, `device_session`, `one_time_token`, `profile`, secuencia `member_number`. → R1, R14
- [ ] **1.2** Contrato OpenAPI de los endpoints `/auth/*` y `/me*`. → todos
- [ ] **1.3** Registro con email + hashing Argon2id + envío del email de verificación (interfaz `MailSender` con implementación SMTP). → R1, R2, NF2
- [ ] **1.4** Emisión de JWT RS256 + refresh opaco + generación y cifrado de `member_secret`. → R5
- [ ] **1.5** Refresh con rotación, detección de reutilización y gracia de 10 s. → R6
- [ ] **1.6** Login social Google y Apple (validación de `idToken` con JWKs cacheadas). → R3, R4
- [ ] **1.7** Rate limiting de login (Bucket4j o filtro propio con Postgres/Redis). → R7
- [ ] **1.8** Logout, recuperación y cambio de contraseña. → R8, R9, R10
- [ ] **1.9** Perfil: GET/PATCH con bloqueo de fecha de nacimiento + subida de avatar a S3 con redimensionado. → R11–R13
- [ ] **1.10** Guard de "email verificado" reutilizable (anotación `@RequiresVerifiedEmail`) para los módulos de valor. → R2
- [ ] **1.11** Eliminación de cuenta + evento `UserDeleted` + chequeo de saldo de créditos (vía interfaz pública del módulo `credits`). → R15–R17
- [ ] **1.12** Endpoints admin de búsqueda, detalle, desactivar y editar fecha de nacimiento. → R12, R18, R19
- [ ] **1.13** Filtro de logs que enmascara tokens y secretos + test. → NF3

## BFF + Admin web
- [ ] **1.14** Login de staff en el BFF con cookie httpOnly + CSRF. → —
- [ ] **1.15** Pantalla de búsqueda de socios + ficha del socio. → R18
- [ ] **1.16** Acciones de `MANAGER`: desactivar/activar cuenta, corregir fecha de nacimiento. → R12, R19

## Mobile
- [ ] **1.17** `SecureStore` expect/actual (Keystore / Keychain) + tests en ambas plataformas. → R5
- [ ] **1.18** Cliente Ktor con refresh automático y mutex; manejo de `401` → logout. → R6
- [ ] **1.19** Pantallas de bienvenida, login, registro y recuperación de contraseña. → R1, R9, NF1
- [ ] **1.20** Sign in with Google (Credential Manager) y Sign in with Apple (AuthenticationServices). → R3, R4
- [ ] **1.21** Banner de "verificá tu email" + reenvío. → R2
- [ ] **1.22** Pantallas de perfil y edición (incluye selector de foto y fecha de nacimiento con confirmación de "no se puede cambiar"). → R11–R14
- [ ] **1.23** Flujo de eliminación de cuenta con confirmación y manejo de `ACCOUNT_HAS_CREDIT_BALANCE`. → R15–R17
- [ ] **1.24** `GET /app-config` al iniciar + pantalla de actualización obligatoria. → arquitectura §5

## Verificación
- [ ] **1.25** Test E2E: registro → login → refresh → logout en Android e iOS.
- [ ] **1.26** Revisar los checklists de App Store (eliminación de cuenta, Sign in with Apple) y Play Store (formulario de Data safety).
