# 03 · Créditos de tienda — Tareas

## Backend
- [ ] **3.1** Migraciones: `credits_config`, `credits_ledger` (con constraints), `credits_balance`, `staff_pin`; `REVOKE UPDATE, DELETE` sobre el ledger. → NF2
- [ ] **3.2** Contrato OpenAPI mobile y admin de créditos. → todos
- [ ] **3.3** Reutilizar el servicio de ledger de 2.5 (o extraer una abstracción común `MoneyLedger`). → NF1
- [ ] **3.4** Recarga con límites de monto y de saldo + `CreditsAdded`. → R4–R6, R8
- [ ] **3.5** PIN de manager: alta, validación, bloqueo por intentos. → R11
- [ ] **3.6** Consumo con chequeo de saldo, email verificado y autorización si es manual + `CreditsSpent`. → R9–R13
- [ ] **3.7** Bonificación sin sesión de escaneo. → R7, R8
- [ ] **3.8** Anulación (mismo día comercial, una sola vez, sin saldo negativo) y ajuste de admin. → R14–R16
- [ ] **3.9** Endpoints mobile de saldo e historial. → R1, R2
- [ ] **3.10** Reportes: saldo en circulación y cierre diario con exportación CSV. → R17–R19
- [ ] **3.11** Job nocturno de conciliación ledger vs. balance con alerta. → R17
- [ ] **3.12** Test de arquitectura (ArchUnit): ninguna clase llama a `save()` sobre una entidad de ledger existente. → NF2
- [ ] **3.13** Exponer `CreditsQuery.balanceOf` para AUTH-R16 y para la sesión de escaneo. → AUTH-R16, PTS-R3

## BFF + Admin web
- [ ] **3.14** Acciones de caja: Cargar (con medio de pago) y Cobrar con créditos (con "usar todo el saldo"). → R4, R9, R10
- [ ] **3.15** Modal de PIN de manager reutilizable. → R11
- [ ] **3.16** Bonificar créditos desde la ficha del socio. → R7
- [ ] **3.17** Historial del socio con acción de anular. → R14, R15
- [ ] **3.18** Pantalla de cierre diario + exportación. → R18, R19

## Mobile
- [ ] **3.19** Formateador de moneda es-AR en `commonMain` con tests. → R1
- [ ] **3.20** Saldo en home y "Mi tarjeta". → R1
- [ ] **3.21** Historial de créditos + banner "Podés cargar créditos en caja". → R2, R3

## Verificación
- [ ] **3.22** Conciliación manual de un día de prueba: el cierre diario coincide con lo cobrado en caja.
- [ ] **3.23** Resolver con el contador las preguntas abiertas (vencimiento, tratamiento contable) antes de salir a producción.
