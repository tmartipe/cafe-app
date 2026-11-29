# 02 · Tarjeta de puntos — Tareas

> Epic SCRUM-64. Historias: 1) Mi tarjeta y escanear en caja SCRUM-65 · 2) Sumar puntos y saldo SCRUM-66 · 3) Historial SCRUM-67 · 4) Catálogo, sellos y canje SCRUM-68 · 5) Configuración y promociones SCRUM-69 · 6) Reversos y ajustes SCRUM-70.

## Backend
- [ ] **2.1** Migraciones: `loyalty_config`, `points_promotion`, `member_scan_session`, `points_ledger`, `points_balance`, `reward` + índices. → R6, R7
- [x] **2.2** Contrato OpenAPI mobile y admin de loyalty y scan sessions. → todos
- [x] **2.3** Validador TOTP (tests con vectores de RFC 6238, ventana ±1, tiempo constante). → R1, R4
- [x] **2.4** `POST /scan-sessions` con anti-replay, ingreso manual y armado del resumen del socio (consulta interfaces públicas de `credits` y `coupons`, tolerando que aún no existan). → R3–R5
- [ ] **2.5** Servicio de ledger genérico: lock del balance, `balance_after`, idempotencia. → NF2, constitution P2/P3
- [ ] **2.6** Sumar puntos: cálculo con `pesosPorPunto` y promociones, ticket duplicado, tope diario + override de manager, evento `PointsEarned`. → R6–R10
- [ ] **2.7** CRUD de premios con imágenes y sellos + catálogo mobile con `missingPoints`. → R11, R12, R20
- [ ] **2.8** Canje de premio con validaciones y stock atómico. → R13, R14
- [ ] **2.9** Historial paginado por cursor. → R15
- [ ] **2.10** Reverso y ajustes manuales con motivo y auditoría. → R16, R17
- ~~**2.11** Jobs de vencimiento y aviso~~ (decisión: los puntos no vencen).
- [ ] **2.12** Test de carga: 20 cargas concurrentes al mismo socio → saldo correcto; p95 < 1 s. → NF1, NF2

## BFF + Admin web
- [ ] **2.13** Pantalla "Caja": escaneo con cámara y lector USB, ingreso manual, ficha del socio, contador de sesión. → R3–R5
- [ ] **2.14** Formulario "Sumar puntos" con monto, ticket y resumen (puntos, promo aplicada, saldo final). → R6–R10
- [ ] **2.15** Canje de premio desde la ficha. → R13, R14
- [ ] **2.16** ABM de premios, promociones y configuración. → R6, R8, R10, R11
- [ ] **2.17** Historial del socio con acción de reverso y ajuste (solo `MANAGER`). → R16, R17

## Mobile
- [x] **2.18** Generador TOTP en `commonMain` + test compartido con los mismos vectores que el backend. → R1
- [x] **2.19** Pantalla "Mi tarjeta": QR rotativo, barra de 30 s, número de socio, brillo máximo. → R1, R2, NF3
- [ ] **2.20** Resumen de puntos en el home. → R12
- [ ] **2.21** Historial de movimientos con paginación infinita. → R15
- [ ] **2.22** Catálogo de premios con barra de progreso y tarjeta de sellos. → R12, R20
- [ ] **2.23** Cache en Room para modo offline de "Mi tarjeta". → R1

## Verificación
- [ ] **2.24** Prueba de mostrador: escanear con un lector USB real y con la cámara de una tablet; medir el tiempo total por operación.
- [ ] **2.25** Prueba de screenshot: un QR capturado debe fallar después de ~60 s.
