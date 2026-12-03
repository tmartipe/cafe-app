# 02 · Tarjeta de puntos — Tareas

> Epic SCRUM-64. Historias: 1) Mi tarjeta y escanear en caja SCRUM-65 · 2) Sumar puntos y saldo SCRUM-66 · 3) Historial SCRUM-67 · 4) Catálogo, sellos y canje SCRUM-68 · 5) Configuración y promociones SCRUM-69 · 6) Reversos y ajustes SCRUM-70.

## Backend
- [ ] **2.1** Migraciones: `loyalty_config`, `points_promotion`, `member_scan_session`, `points_ledger`, `points_balance`, `reward` + índices. → R6, R7
- [x] **2.2** Contrato OpenAPI mobile y admin de loyalty y scan sessions. → todos
- [x] **2.3** Validador TOTP (tests con vectores de RFC 6238, ventana ±1, tiempo constante). → R1, R4
- [x] **2.4** `POST /scan-sessions` con anti-replay, ingreso manual *(se reemplaza en 2.26)* y armado del resumen del socio (consulta interfaces públicas de `credits` y `coupons`, tolerando que aún no existan). → R3–R5
- [ ] **2.5** Servicio de ledger genérico: lock del balance, `balance_after`, idempotencia. → NF2, constitution P2/P3
- [ ] **2.6** Sumar puntos: cálculo con `pesosPorPunto` y promociones, ticket duplicado, tope diario + override de manager, evento `PointsEarned`. → R6–R10
- [ ] **2.7** CRUD de premios con imágenes y sellos + catálogo mobile con `missingPoints`. → R11, R12, R20
- [ ] **2.8** Canje de premio con validaciones y stock atómico. → R13, R14
- [ ] **2.9** Historial paginado por cursor. → R15
- [ ] **2.10** Reverso y ajustes manuales con motivo y auditoría. → R16, R17
- ~~**2.11** Jobs de vencimiento y aviso~~ (decisión: los puntos no vencen).
- [x] **2.26** Código de caja en el backend: derivación de `cashier_key`, TOTP de 8 dígitos y 180 s, índice por paso con invalidación al abrir o revocar sesiones de dispositivo, `MEMBER_CODE_AMBIGUOUS`. Quitar `memberNumber` de `ScanSessionRequest` y `openManual`; `method` pasa a `QR | CODE` y `totp_step` a `code_step` con `unique (member_id, method, code_step)` (si V8 ya se aplicó en algún entorno, va en una migración nueva). Contrato `openapi-admin.yaml` 1.1.0 (el endpoint todavía no llegó a `main`, así que el cambio entra en la misma versión). → R1b, R4, R5, R5b, R5c
- [x] **2.27** Bloqueo por códigos de caja fallidos (5 en 10 min, 20 en 24 h) con el `RateLimiter`, `429` + `Retry-After` y `WARN` de auditoría. → NF4
- [ ] **2.12** Test de carga: 20 cargas concurrentes al mismo socio → saldo correcto; p95 < 1 s. → NF1, NF2

## BFF + Admin web
- [x] **2.13** Pantalla "Caja": escaneo con cámara y lector USB, ingreso manual *(se reemplaza en 2.28)*, ficha del socio, contador de sesión. → R3–R5
- [x] **2.28** Pantalla "Caja": reemplazar el ingreso del número de socio por el campo de código de caja (8 dígitos agrupados de a 4, envío automático) y los mensajes de vencido, ambiguo y bloqueo. → R5, R5b, R5c, NF4
- [ ] **2.14** Formulario "Sumar puntos" con monto, ticket y resumen (puntos, promo aplicada, saldo final). → R6–R10
- [ ] **2.15** Canje de premio desde la ficha. → R13, R14
- [ ] **2.16** ABM de premios, promociones y configuración. → R6, R8, R10, R11
- [ ] **2.17** Historial del socio con acción de reverso y ajuste (solo `MANAGER`). → R16, R17

## Mobile
- [x] **2.18** Generador TOTP en `commonMain` + test compartido con los mismos vectores que el backend. → R1
- [x] **2.19** Pantalla "Mi tarjeta": QR rotativo, barra de 30 s, número de socio, brillo máximo. → R1, R2, NF3
- [x] **2.29** Código de caja en `commonMain` (derivación de `cashier_key` + TOTP de 8 dígitos y 180 s) con test compartido con el backend, y mostrarlo en "Mi tarjeta" debajo del QR con su barra de 3 minutos. El número de socio queda solo como dato informativo. → R1b
- [ ] **2.20** Resumen de puntos en el home. → R12
- [ ] **2.21** Historial de movimientos con paginación infinita. → R15
- [ ] **2.22** Catálogo de premios con barra de progreso y tarjeta de sellos. → R12, R20
- [ ] **2.23** Cache en Room para modo offline de "Mi tarjeta". → R1

## Verificación
- [ ] **2.24** Prueba de mostrador: escanear con un lector USB real y con la cámara de una tablet; medir el tiempo total por operación.
- [ ] **2.25** Prueba de screenshot: un QR capturado debe fallar después de ~60 s.
- [ ] **2.30** Prueba de mostrador del código de caja: dictado y tipeado en menos de 15 s; un código anotado deja de servir a los 6 min como máximo; un código ya usado se rechaza; tipear el número de socio no abre sesión.
