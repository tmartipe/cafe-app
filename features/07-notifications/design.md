# 07 · Notificaciones — Diseño

## Arquitectura de envío

```mermaid
flowchart LR
  E[Evento de dominio] -->|"@ApplicationModuleListener<br/>(registro de publicaciones de Modulith)"| G[NotificationGenerator]
  C[Campaña admin] --> J[CampaignJob]
  G --> N[(notification<br/>bandeja)]
  J --> N
  G --> D[(notification_delivery<br/>cola)]
  J --> D
  W[DeliveryWorker<br/>cada 2 s, SKIP LOCKED] --> D
  W -->|FCM HTTP v1| F[FCM]
```

- **Confiabilidad (NF3):** Spring Modulith persiste las publicaciones de eventos y reintenta los listeners que fallan, así que nunca se pierde un evento aunque se caiga el proceso. El envío a FCM ocurre en un worker aparte, fuera de la transacción del negocio.
- **Cola en Postgres:** con `SELECT … FOR UPDATE SKIP LOCKED LIMIT 500` alcanza para el volumen de una cafetería, sin sumar un broker. Si en el futuro hace falta, se reemplaza por una cola dedicada sin cambiar los productores.

## Modelo de datos

```sql
-- módulo notifications
create table push_device (
  id           uuid primary key,
  member_id    uuid not null,
  session_id   uuid not null,                -- device_session de identity
  platform     text not null,
  fcm_token    text not null unique,
  is_test      boolean not null default false, -- dispositivos de staff para NTF-R19
  created_at   timestamptz not null,
  last_seen_at timestamptz not null
);

create table notification_preference (
  member_id         uuid primary key,
  account_activity  boolean not null default true,   -- puntos y créditos
  coupons           boolean not null default true,
  my_events         boolean not null default true,
  promotions        boolean not null default false,
  new_tournaments   boolean not null default false,
  new_event_categories uuid[] not null default '{}', -- categorías suscriptas
  marketing_consent_at timestamptz                   -- prueba de opt-in (constitution P7)
);

create table notification (                  -- bandeja
  id           uuid primary key,
  member_id    uuid not null,
  group_key    text not null,                -- ACCOUNT_ACTIVITY | COUPONS | MY_EVENTS | PROMOTIONS | NEW_EVENTS | NEW_TOURNAMENTS
  kind         text not null check (kind in ('TRANSACTIONAL','MARKETING')),
  title        text not null,
  body         text not null,
  image_url    text,
  deep_link    text not null,
  source_type  text not null,                -- nombre del evento de dominio o 'CAMPAIGN'
  source_id    text not null,
  campaign_id  uuid,
  read_at      timestamptz,
  opened_at    timestamptz,                  -- abierta desde el push
  created_at   timestamptz not null,
  unique (member_id, source_type, source_id)  -- deduplica reintentos de listeners
);
create index on notification (member_id, created_at desc);

create table notification_delivery (
  id              uuid primary key,
  notification_id uuid not null references notification,
  device_id       uuid not null references push_device,
  status          text not null check (status in ('PENDING','SENT','FAILED','SKIPPED')),
  not_before      timestamptz not null,       -- horario silencioso (R9)
  attempts        int not null default 0,
  last_error      text,
  sent_at         timestamptz
);
create index on notification_delivery (status, not_before) where status = 'PENDING';

create table notification_campaign (
  id             uuid primary key,
  title          text not null check (char_length(title) <= 50),
  body           text not null check (char_length(body) <= 150),
  image_key      text,
  deep_link      text not null,
  audience       jsonb not null,             -- { "type": "ALL_PROMOTIONS" } | { "type": "SEGMENT", "filter": {…} }
  scheduled_at   timestamptz,
  status         text not null check (status in ('DRAFT','SCHEDULED','SENDING','SENT','CANCELLED')),
  created_by     uuid not null,
  created_at     timestamptz not null
);
```

**Purga:** un job diario borra las filas de `notification` de más de 90 días y sus entregas (R13).

## Mapeo de eventos a notificaciones (R8)

| Evento | Grupo | Destinatarios | Ejemplo de texto | Deep link |
|---|---|---|---|---|
| `PointsEarned` | ACCOUNT_ACTIVITY | Socio | "Sumaste 12 puntos ☕ Ya tenés 152." | `cafeapp://card` |
| `RewardRedeemed` | ACCOUNT_ACTIVITY | Socio | "¡Disfrutá tu café chico! Usaste 80 puntos." | `cafeapp://card/movements` |
| `PointsExpiringSoon` | ACCOUNT_ACTIVITY | Socio | "Tus 140 puntos vencen el 26/11. ¡Usalos!" | `cafeapp://rewards` |
| `CreditsAdded` | ACCOUNT_ACTIVITY | Socio | "Se acreditaron $10.000. Saldo: $15.500." | `cafeapp://credits` |
| `CreditsSpent` | ACCOUNT_ACTIVITY | Socio | "Pagaste $4.500 con créditos. Saldo: $11.000." | `cafeapp://credits` |
| `CouponAssigned` / `CouponsAssignedBatch` | COUPONS | Socio(s) | "Tenés un cupón nuevo: 20% en tu café." | `cafeapp://coupons/{id}` |
| `CouponExpiringSoon` | COUPONS | Socio | "Tu cupón vence en 3 días." | `cafeapp://coupons/{id}` |
| `EventPublished` | NEW_EVENTS (marketing) | Suscriptos a la categoría | "Nuevo: Jazz en vivo, viernes 21 h." | `cafeapp://events/{id}` |
| `EventChanged` | MY_EVENTS | Confirmados | "Cambió el horario de Jazz en vivo: ahora 22 h." | `cafeapp://events/{id}` |
| `EventCancelled` | MY_EVENTS | Confirmados | "Se canceló Jazz en vivo. {mensaje}" | `cafeapp://events/{id}` |
| `EventReminderDue` | MY_EVENTS | Socio | "Mañana: Jazz en vivo a las 21 h." | `cafeapp://events/{id}` |
| `TournamentPublished` | NEW_TOURNAMENTS (marketing) | Suscriptos | "Nuevo torneo de Catan. Inscripción abierta." | `cafeapp://tournaments/{id}` |
| `TournamentRegistrationConfirmed` | MY_EVENTS | Socio | "¡Estás inscripto en el torneo de Catan!" (o "Se liberó un lugar…") | `cafeapp://tournaments/{id}` |
| `TournamentChanged` / `TournamentCancelled` | MY_EVENTS | Inscriptos + lista de espera | "Cambió el torneo de Catan…" | `cafeapp://tournaments/{id}` |
| `TournamentReminderDue` | MY_EVENTS | Inscriptos | "Mañana es el torneo. Hacé check-in desde las 18 h." | `cafeapp://tournaments/{id}` |
| `TournamentResultsPublished` | MY_EVENTS | Participantes | "Ya están los resultados del torneo de Catan." | `cafeapp://tournaments/{id}` |

Los textos se definen en plantillas (`messages_es_AR.properties`) con parámetros, no en código.

## Reglas de envío

```
crearEntregas(notification):
  pref = preferences(member)
  si grupo desactivado:
     si TRANSACTIONAL → guardar en bandeja, sin entregas           (R7)
     si MARKETING     → no guardar
  notBefore = now
  si MARKETING:
     si hora ART ∈ [22:00, 09:00) → notBefore = próximo 09:00 ART  (R9)
     si ya hay 2 marketing con push hoy (ART) → sin entregas, solo bandeja  (R10)
  una entrega PENDING por cada push_device del socio               (R12)
```

**Worker:** envía con FCM HTTP v1 usando un pool de concurrencia de 20 requests (NF2). Si FCM responde `UNREGISTERED` o `INVALID_ARGUMENT` sobre el token, borra el `push_device` (R3). Ante `UNAVAILABLE` o `INTERNAL`, reintenta con backoff exponencial, hasta 5 intentos.

**Payload FCM:** mensaje con `notification` (título, cuerpo, imagen) + `data` (`notificationId`, `deepLink`). En iOS se usa `apns.payload.aps.mutable-content = 1` para mostrar la imagen con una Notification Service Extension.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| PUT | `/devices/push-token` | `{ token, platform }` | R1 |
| DELETE | `/devices/push-token` | Baja del dispositivo actual | R4 |
| GET/PUT | `/me/notification-preferences` | Preferencias | R5, R6 |
| GET | `/notifications?cursor=` | Bandeja | R13 |
| GET | `/notifications/unread-count` | Para la campana | R15 |
| POST | `/notifications/{id}/read` · `/notifications/read-all` | Marcar como leída | R14 |
| POST | `/notifications/{id}/opened` | Apertura desde el push (métrica) | R14, R20 |

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| CRUD | `/notification-campaigns` | MANAGER | R16 |
| POST | `/notification-campaigns/{id}/audience-preview` | MANAGER | R17 |
| POST | `/notification-campaigns/{id}/test` | MANAGER | R19 |
| POST | `/notification-campaigns/{id}/send` `{ scheduledAt? }` | MANAGER | R18 |
| POST | `/notification-campaigns/{id}/cancel` | MANAGER | R18 |
| GET | `/notification-campaigns/{id}/stats` | MANAGER | R20 |

La audiencia de segmento reutiliza el resolvedor de segmentos de `coupons` (CPN-R4), que conviene extraer a un componente compartido `MemberSegmentResolver`.

## Mobile
- **FCM en KMP:** librería KMPNotifier o `expect/actual` sobre Firebase Messaging (Android) y el SDK de Firebase para iOS vía SPM, con delegados de `UNUserNotificationCenter`.
- **Pedido de permiso** (R2): `NotificationPermissionController` expect/actual (`POST_NOTIFICATIONS` en Android 13+, `requestAuthorization` en iOS), invocado desde los ViewModels de los "momentos de valor" a través de un `PermissionPromptCoordinator` que recuerda si ya se pidió.
- **Deep links:** un `DeepLinkRouter` en `commonMain` traduce `cafeapp://…` a rutas de Navigation Compose. Se usa desde la notificación tocada, la bandeja y los enlaces externos (App Links / Universal Links en una fase posterior).
- **Canales Android:** un canal por grupo (`account_activity`, `coupons`, `my_events`, `marketing`), para que el usuario también los pueda controlar desde los ajustes del sistema.
- **Notificación en primer plano:** si la app está abierta, se muestra un snackbar en lugar del push del sistema y se actualiza el contador.

## Admin web
- Editor de campaña con vista previa del push en Android y en iOS, selector de destino (buscador de eventos, torneos, cupones) y selector de audiencia con conteo.
- Calendario de campañas programadas con opción de cancelar.
- Estadísticas por campaña.
