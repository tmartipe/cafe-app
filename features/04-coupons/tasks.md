# 04 · Cupones de descuento — Tareas

## Backend
- [ ] **4.1** Migraciones: `coupon_campaign`, `coupon`, `coupon_redemption` + índices únicos parciales. → R1–R3, NF2
- [ ] **4.2** Contrato OpenAPI mobile y admin de cupones. → todos
- [ ] **4.3** Publicar el evento `EmailVerified` desde `identity` al verificar el email por primera vez. → R12
- [ ] **4.4** CRUD de campañas con validaciones por tipo de beneficio y vigencia. → R1, R2, R5
- [ ] **4.5** Resolución de segmentos vía `ProfileQuery`/`LoyaltyQuery` + preview de audiencia. → R3, R4
- [ ] **4.6** Job de asignación masiva paginado con tope global y eventos por lote. → R6, NF1
- [ ] **4.7** Publicar, pausar y finalizar (con revocación de no usados). → R7
- [ ] **4.8** Billetera mobile, detalle y reclamo por código con rate limiting. → R8–R11
- [ ] **4.9** Cupones automáticos: bienvenida (listener) y cumpleaños (job diario) con `issue_key`. → R12, R13
- [ ] **4.10** Listado de cupones aplicables en la sesión de escaneo (agregar al resumen de PTS-R3). → R14
- [ ] **4.11** Canje con cálculo de descuento, validaciones y concurrencia segura; anulación. → R15–R18, NF2
- [ ] **4.12** Jobs de vencimiento y aviso a 3 días. → R19
- [ ] **4.13** Estadísticas por campaña. → R20
- [ ] **4.14** Tests de cálculo de descuento (tope, redondeo, monto menor al descuento fijo). → R15
- [ ] **4.15** Test de carga: campaña a 10.000 socios < 1 min. → NF1

## BFF + Admin web
- [ ] **4.16** Wizard de campaña con preview de audiencia. → R1–R5
- [ ] **4.17** Listado de campañas con estado, acciones y estadísticas. → R7, R20
- [ ] **4.18** Sección Cupones en la ficha de caja + pantalla de confirmación de descuento. → R14–R17
- [ ] **4.19** Anular canje desde el historial del socio. → R18

## Mobile
- [ ] **4.20** Billetera con tabs y tarjetas tipo ticket. → R8
- [ ] **4.21** Detalle de cupón con "Usar en caja" → "Mi tarjeta". → R9
- [ ] **4.22** Bottom sheet "Tengo un código" con manejo de errores. → R10, R11
- [ ] **4.23** Top 3 de cupones en el home. → arquitectura §5

## Verificación
- [ ] **4.24** Escenario completo: crear campaña por código → reclamar en la app → canjear en caja → ver en estadísticas.
