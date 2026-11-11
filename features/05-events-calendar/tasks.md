# 05 · Calendario de eventos — Tareas

## Backend
- [ ] **5.1** Migraciones: `event_category`, `event`, `event_rsvp`, `event_checkin`, `event_reminder_sent`. → R1–R3
- [ ] **5.2** Contrato OpenAPI mobile y admin de eventos y calendario. → todos
- [ ] **5.3** CRUD de categorías y eventos con máquina de estados. → R1–R4
- [ ] **5.4** Publicar, cancelar, duplicar + eventos `EventPublished`, `EventChanged`, `EventCancelled`. → R5–R8
- [ ] **5.5** Confirmación y cancelación con cupo atómico. → R13–R15, NF1
- [ ] **5.6** `GET /calendar` unificado (eventos + torneos vía `TournamentCalendarQuery`; stub vacío hasta que exista la feature 06). → R9, R10
- [ ] **5.7** Detalle con `myStatus` y `spotsLeft`. → R11
- [ ] **5.8** Generación de `.ics`. → R16
- [ ] **5.9** Job de recordatorios con deduplicación. → R17
- [ ] **5.10** Check-in con sesión de escaneo. → R18
- [ ] **5.11** Listado y exportación de asistentes. → R19
- [ ] **5.12** Test de concurrencia: 50 confirmaciones simultáneas para 10 cupos → exactamente 10. → NF1

## BFF + Admin web
- [ ] **5.13** Calendario administrativo + formulario de evento con vista previa. → R1, R2, R4
- [ ] **5.14** ABM de categorías. → R3
- [ ] **5.15** Acciones publicar, cancelar (con mensaje) y duplicar. → R5–R8
- [ ] **5.16** Pantalla de check-in en la puerta. → R18
- [ ] **5.17** Lista de asistentes con exportación. → R19

## Mobile
- [ ] **5.18** Pantalla Agenda: lista por día y vista mensual, filtros por categoría y "solo a los que voy". → R9, R10
- [ ] **5.19** Detalle de evento con confirmar/cancelar y estados de error (lleno, cerrado). → R11, R13–R15
- [ ] **5.20** "Agregar al calendario" expect/actual (Android `CalendarContract`, iOS EventKitUI). → R16
- [ ] **5.21** Cache offline del calendario en Room. → R12
- [ ] **5.22** Deep link `cafeapp://events/{id}`. → R17
- [ ] **5.23** "Próximo evento" en el home. → arquitectura §5

## Verificación
- [ ] **5.24** Revisar horarios en un dispositivo configurado en otra zona horaria. → NF2
