# 06 · Torneos — Tareas

## Backend
- [ ] **6.1** Migraciones: `tournament`, `tournament_prize`, `tournament_registration`, `tournament_prize_award`, secuencia de lista de espera. → R1, R2
- [ ] **6.2** Contrato OpenAPI mobile y admin de torneos. → todos
- [ ] **6.3** CRUD con máquina de estados y estado de inscripción calculado. → R1–R3
- [ ] **6.4** Publicar, cancelar e iniciar + eventos `TournamentPublished`, `TournamentChanged`, `TournamentCancelled`. → R4–R6, R17
- [ ] **6.5** Inscripción y lista de espera con lock del torneo y promoción automática. → R9–R14, NF1
- [ ] **6.6** Baja por staff con motivo. → R7
- [ ] **6.7** Check-in, `NO_SHOW` al iniciar y walk-ins. → R16–R18
- [ ] **6.8** Carga y publicación de resultados + premios automáticos idempotentes vía `CreditsCommands` y `LoyaltyCommands`. → R19–R21
- [ ] **6.9** Endpoints mobile: lista, detalle, historial del socio. → R8, R20, R22
- [ ] **6.10** `TournamentCalendarQuery` para la feature 05. → EVT-R9
- [ ] **6.11** Job de recordatorio a 24 h. → R15
- [ ] **6.12** Test de concurrencia: 30 inscripciones simultáneas para 16 cupos + cancelaciones → 16 confirmados, el resto en lista de espera en orden. → NF1
- [ ] **6.13** Test: republicar resultados no duplica premios. → R21

## BFF + Admin web
- [ ] **6.14** Formulario de torneo con premios por puesto y dato adicional. → R1, R2
- [ ] **6.15** Lista de inscriptos con baja y exportación. → R7
- [ ] **6.16** Panel del día: check-in, walk-in, iniciar torneo. → R16–R18
- [ ] **6.17** Carga de resultados con drag & drop y preview de premios. → R19–R21

## Mobile
- [ ] **6.18** Sección Torneos con tabs Próximos / Finalizados. → R8
- [ ] **6.19** Detalle con botón de estado (inscribirse, lista de espera, cancelar) y formulario de dato adicional. → R9–R12
- [ ] **6.20** Podio y resultados. → R20
- [ ] **6.21** Historial de torneos en el perfil. → R22
- [ ] **6.22** Deep link `cafeapp://tournaments/{id}`. → R13, R15
- [ ] **6.23** Torneos con inscripción abierta en el home. → arquitectura §5

## Verificación
- [ ] **6.24** Simulacro de torneo completo con 4 cuentas de prueba: inscripción, lista de espera, cancelación con promoción, check-in, walk-in, resultados y premio en créditos.
