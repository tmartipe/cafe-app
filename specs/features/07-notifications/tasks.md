# 07 · Notificaciones — Tareas

> La parte de infraestructura (7.1–7.8) se implementa justo después de la feature 01. El resto de los mapeos se agrega a medida que existen los eventos de cada feature.

## Backend: infraestructura
- [ ] **7.1** Configurar el proyecto de Firebase (Android + iOS, clave APNs) y las credenciales del servidor por variable de entorno/secret. → —
- [ ] **7.2** Migraciones: `push_device`, `notification_preference`, `notification`, `notification_delivery`, `notification_campaign`. → R1, R5, R13
- [ ] **7.3** Contrato OpenAPI mobile y admin de notificaciones. → todos
- [ ] **7.4** Registro y baja de tokens + listener de `UserDeleted` y del logout. → R1, R3, R4
- [ ] **7.5** Preferencias con `marketing_consent_at`. → R5, R6
- [ ] **7.6** `NotificationGenerator` con plantillas, deduplicación y reglas de grupo, horario silencioso y tope diario. → R7, R9, R10, R11
- [ ] **7.7** `DeliveryWorker` con FCM HTTP v1, `SKIP LOCKED`, reintentos con backoff y baja de tokens inválidos. → R3, R12, NF1, NF3
- [ ] **7.8** Bandeja: listado, no leídas, marcar leídas, apertura; job de purga a 90 días. → R13–R15

## Backend: mapeos por feature
- [ ] **7.9** Puntos y créditos: `PointsEarned`, `RewardRedeemed`, `PointsExpiringSoon`, `CreditsAdded`, `CreditsSpent`. → R8
- [ ] **7.10** Cupones: `CouponAssigned`, `CouponsAssignedBatch`, `CouponExpiringSoon`. → R8
- [ ] **7.11** Eventos: `EventPublished` (por categoría), `EventChanged`, `EventCancelled`, `EventReminderDue`. → R8
- [ ] **7.12** Torneos: `TournamentPublished`, `TournamentRegistrationConfirmed`, `TournamentChanged`, `TournamentCancelled`, `TournamentReminderDue`, `TournamentResultsPublished`. → R8

## Backend: campañas
- [ ] **7.13** Extraer `MemberSegmentResolver` compartido con `coupons`. → R17, CPN-R4
- [ ] **7.14** CRUD, preview de audiencia, envío de prueba, envío inmediato y programado, cancelación. → R16–R19
- [ ] **7.15** Estadísticas por campaña. → R20
- [ ] **7.16** Test de carga: campaña a 10.000 socios < 5 min con FCM simulado. → NF2

## BFF + Admin web
- [ ] **7.17** Editor de campaña con vista previa Android/iOS y selector de destino. → R16
- [ ] **7.18** Selector de audiencia con conteo, envío de prueba, programación. → R17–R19
- [ ] **7.19** Calendario y estadísticas de campañas. → R18, R20

## Mobile
- [ ] **7.20** Integración FCM en Android e iOS (incluye Notification Service Extension para imágenes). → R1, R12
- [ ] **7.21** Pantalla previa al permiso + `PermissionPromptCoordinator` en los momentos de valor. → R2
- [ ] **7.22** Paso de opt-in de marketing en el onboarding. → R6
- [ ] **7.23** Pantalla de preferencias con suscripción por categoría de eventos. → R5
- [ ] **7.24** Canales de Android por grupo. → R5
- [ ] **7.25** `DeepLinkRouter` en `commonMain` + manejo del tap en la notificación (app cerrada, en segundo plano y abierta). → R11, R14
- [ ] **7.26** Bandeja con no leídas, marcar todas y contador en el home. → R13–R15

## Verificación
- [ ] **7.27** Matriz de pruebas: Android 12/13+/iOS × app cerrada/en segundo plano/abierta × permiso concedido/denegado.
- [ ] **7.28** Verificar que una campaña programada a las 23:00 llega a las 09:00 y que la tercera promoción del día no genera push.
