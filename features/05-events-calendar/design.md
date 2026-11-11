# 05 · Calendario de eventos — Diseño

## Modelo de datos

```sql
-- módulo events
create table event_category (
  id      uuid primary key,
  name    text not null unique,
  color   char(7) not null,          -- '#C0392B'
  icon    text not null,             -- clave de ícono del set de la app
  active  boolean not null default true
);

create table event (
  id               uuid primary key,
  title            text not null,
  description      text,
  category_id      uuid not null references event_category,
  image_key        text,
  branch_id        uuid not null,
  starts_at        timestamptz not null,
  ends_at          timestamptz not null check (ends_at > starts_at),
  price_info       text,                         -- informativo, no se cobra
  attendance_mode  text not null check (attendance_mode in ('OPEN','RSVP','RSVP_LIMITED')),
  capacity         int check (capacity > 0),
  rsvp_count       int not null default 0,
  status           text not null check (status in ('DRAFT','PUBLISHED','CANCELLED')),
  cancel_message   text,
  updated_at       timestamptz not null,
  constraint capacity_when_limited check (attendance_mode <> 'RSVP_LIMITED' or capacity is not null)
);
create index on event (status, starts_at);

create table event_rsvp (
  event_id     uuid references event,
  member_id    uuid not null,
  status       text not null check (status in ('CONFIRMED','CANCELLED')),
  created_at   timestamptz not null,
  cancelled_at timestamptz,
  primary key (event_id, member_id)
);

create table event_checkin (
  event_id        uuid references event,
  member_id       uuid not null,
  scan_session_id uuid not null,
  actor_id        uuid not null,
  created_at      timestamptz not null,
  primary key (event_id, member_id)
);

create table event_reminder_sent (           -- evita duplicar recordatorios
  event_id   uuid,
  member_id  uuid,
  kind       text check (kind in ('H24','H2')),
  primary key (event_id, member_id, kind)
);
```

**Cupo atómico (NF1):** confirmar ejecuta
`UPDATE event SET rsvp_count = rsvp_count + 1 WHERE id=? AND status='PUBLISHED' AND starts_at > now() AND (capacity IS NULL OR rsvp_count < capacity)`. Si afecta 0 filas → `EVENT_FULL` o `EVENT_CLOSED`, según el caso. La cancelación decrementa en la misma transacción que cambia el `event_rsvp`.

## Calendario unificado con torneos
`GET /calendar` devuelve ítems de ambos módulos con una forma común. El módulo `events` expone el endpoint y consulta `TournamentCalendarQuery` (interfaz pública de `tournaments`) para traer los torneos publicados en el rango.

```json
{
  "items": [
    { "kind": "EVENT", "id": "…", "title": "Jazz en vivo", "startsAt": "…", "endsAt": "…",
      "category": { "name": "Música", "color": "#8E44AD", "icon": "music" },
      "imageUrl": "…", "myStatus": "CONFIRMED", "spotsLeft": 4 },
    { "kind": "TOURNAMENT", "id": "…", "title": "Torneo de Catan", "startsAt": "…",
      "registrationStatus": "OPEN", "myStatus": "REGISTERED" }
  ]
}
```

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/calendar?from=&to=&categoryId=&mine=` | Eventos + torneos en el rango (máx. 62 días) | R9, R10 |
| GET | `/event-categories` | Categorías activas | R10 |
| GET | `/events/{id}` | Detalle | R11 |
| PUT | `/events/{id}/rsvp` | Confirmar (idempotente) | R13, R15 |
| DELETE | `/events/{id}/rsvp` | Cancelar | R14 |
| GET | `/events/{id}.ics` | Archivo iCalendar (alternativa a R16) | R16 |

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| CRUD | `/event-categories` | MANAGER | R3 |
| CRUD | `/events` | MANAGER | R1, R2, R4 |
| POST | `/events/{id}/publish` · `/cancel` · `/duplicate` | MANAGER | R4–R8 |
| GET | `/events/{id}/attendees` (`text/csv` para exportar) | MANAGER | R19 |
| POST | `/events/{id}/checkins` `{ scanSessionId }` | STAFF | R18 |

## Eventos de dominio
| Evento | Cuándo | Payload |
|---|---|---|
| `EventPublished` | Al publicar | `eventId, categoryId` |
| `EventChanged` | Cambió fecha, hora o lugar de un evento publicado | `eventId, changedFields` |
| `EventCancelled` | Al cancelar | `eventId, message` |
| `EventReminderDue` | Job cada 5 min busca eventos en ventana [24h, 24h+5m) y [2h, 2h+5m) | `eventId, memberId, kind` |

## Mobile
- **Pantalla Agenda** con un toggle Lista/Mes. Para la vista mensual se usa un componente Compose propio o una librería KMP de calendario; la vista de lista usa `LazyColumn` con `stickyHeader` por día.
- **Agregar al calendario** (R16): `expect/actual` → `Intent.ACTION_INSERT` con `CalendarContract.Events` en Android y `EKEventEditViewController` (EventKitUI) en iOS. No pide permisos de lectura del calendario.
- **Mapa:** el enlace a la sucursal abre Google Maps o Apple Maps con un deep link.
- **Offline (R12):** se guarda el rango del mes actual y el siguiente en Room; refresco en pull-to-refresh y al volver al foreground.
- **Deep link** `cafeapp://events/{id}` para abrir el detalle desde una notificación.

## Admin web
- Calendario mensual con los eventos en borrador y publicados (con FullCalendar o similar).
- Formulario de evento con vista previa de cómo se verá en la app.
- Pantalla de **check-in en la puerta**: reutiliza el escáner de caja, pero solo con la acción "Registrar asistencia" y un contador de asistentes.
