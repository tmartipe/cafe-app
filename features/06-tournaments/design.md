# 06 · Torneos — Diseño

## Modelo de datos

```sql
-- módulo tournaments
create table tournament (
  id                     uuid primary key,
  name                   text not null,
  game                   text not null,
  description            text,
  rules                  text,
  image_key              text,
  branch_id              uuid not null,
  starts_at              timestamptz not null,
  estimated_duration_min int,
  format                 text check (format in ('SINGLE_ELIMINATION','ROUND_ROBIN','SWISS','FREE')),
  capacity               int not null check (capacity > 0),
  confirmed_count        int not null default 0,
  registration_opens_at  timestamptz not null,
  registration_closes_at timestamptz not null check (registration_closes_at <= starts_at),
  entry_fee_info         text,
  extra_field_label      text,                    -- TRN-R2
  extra_field_required   boolean not null default false,
  status                 text not null check (status in ('DRAFT','PUBLISHED','IN_PROGRESS','FINISHED','CANCELLED')),
  cancel_message         text,
  results_note           text,
  results_published_at   timestamptz,
  updated_at             timestamptz not null
);

create table tournament_prize (
  tournament_id  uuid references tournament,
  position       int not null check (position >= 1),
  description    text not null,                 -- "Mazo edición limitada + $10.000 en créditos"
  credits_minor  bigint,                        -- premio automático opcional
  points         int,
  primary key (tournament_id, position)
);

create table tournament_registration (
  id              uuid primary key,
  tournament_id   uuid not null references tournament,
  member_id       uuid not null,
  status          text not null check (status in ('CONFIRMED','WAITLISTED','CANCELLED','REMOVED','CHECKED_IN','NO_SHOW')),
  waitlist_seq    bigint,                       -- orden en la lista de espera
  extra_field     text,
  source          text not null check (source in ('APP','WALK_IN')),
  final_position  int,
  removed_reason  text,
  created_at      timestamptz not null,
  updated_at      timestamptz not null,
  unique (tournament_id, member_id)
);
create index on tournament_registration (tournament_id, status, waitlist_seq);

create table tournament_prize_award (            -- TRN-R21: idempotencia de premios
  tournament_id  uuid,
  position       int,
  member_id      uuid not null,
  credits_entry_id uuid,
  points_entry_id  uuid,
  awarded_at     timestamptz not null,
  primary key (tournament_id, position)
);
```

## Inscripción y lista de espera (NF1)

Todo ocurre con un lock del torneo: `SELECT … FROM tournament WHERE id=? FOR UPDATE`.

```
register(t, member):
  validar estado PUBLISHED, now ∈ [opens, closes), email verificado, extra_field si es obligatorio
  si t.confirmed_count < t.capacity → CONFIRMED, confirmed_count++ , TournamentRegistrationConfirmed
  si no → WAITLISTED con waitlist_seq = nextval('tournament_waitlist_seq')

cancel(reg):          // socio antes del cierre, o staff (REMOVED)
  si reg.status == CONFIRMED:
     confirmed_count--
     si now < closes: promover al WAITLISTED con menor waitlist_seq → CONFIRMED, confirmed_count++,
                      TournamentRegistrationConfirmed(promoted = true)
```

Si una cuenta que estaba en lista de espera se reinscribe después de cancelar, pasa al final de la lista: reusa la fila y se le asigna un `waitlist_seq` nuevo.

**Posición en la lista de espera:** `count(*) WHERE status='WAITLISTED' AND waitlist_seq < mi_seq` + 1.

## Premios automáticos (R21)
Al publicar resultados, para cada `tournament_prize` con `credits_minor` o `points`:
1. Si ya existe `tournament_prize_award(tournament, position)`, se saltea.
2. Si no, invoca `CreditsCommands.grant(member, amount, reason="Torneo <nombre> – puesto N", idempotencyKey = hash(tournament, position, 'credits'))` y/o `LoyaltyCommands.adjust(...)`, y registra el award.

Todo en la misma transacción, que se ejecuta en el módulo `tournaments` pero llama a las interfaces públicas de los otros módulos.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/tournaments?tab=UPCOMING\|FINISHED&cursor=` | Lista | R8 |
| GET | `/tournaments/{id}` | Detalle + premios + `myRegistration` + podio | R8, R20 |
| PUT | `/tournaments/{id}/registration` | `{ extraField? }` → `CONFIRMED` o `WAITLISTED` + posición | R9–R11, R14 |
| DELETE | `/tournaments/{id}/registration` | Cancelar | R12, R13 |
| GET | `/me/tournaments` | Historial con posiciones | R22 |

Errores: `TOURNAMENT_REGISTRATION_CLOSED`, `TOURNAMENT_EXTRA_FIELD_REQUIRED`, `TOURNAMENT_ALREADY_REGISTERED`, `AUTH_EMAIL_NOT_VERIFIED`.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| CRUD | `/tournaments` (incluye premios) | MANAGER | R1–R3 |
| POST | `/tournaments/{id}/publish` · `/cancel` · `/start` | MANAGER | R3–R6, R17 |
| GET | `/tournaments/{id}/registrations` | STAFF | R7 |
| POST | `/tournaments/{id}/registrations/{regId}/remove` | MANAGER | R7 |
| POST | `/tournaments/{id}/checkins` `{ scanSessionId }` | STAFF | R16 |
| POST | `/tournaments/{id}/walk-ins` `{ scanSessionId, extraField? }` | STAFF | R18 |
| PUT | `/tournaments/{id}/results` `{ positions: [{ registrationId, position }], note }` | MANAGER | R19 |
| POST | `/tournaments/{id}/results/publish` | MANAGER | R19–R21 |

## Integración
- `TournamentCalendarQuery.findPublishedBetween(from, to, memberId)` para el calendario (05).
- Recordatorio de 24 horas: job propio (mismo patrón que `EventReminderDue`) que publica `TournamentReminderDue`.

## Mobile
- Sección **Torneos**: tab propia en la navegación inferior (Inicio · Mi tarjeta · Agenda · Torneos · Perfil).
- Detalle con: banner, juego, fecha, cupos ("12/16"), reglas expandibles, premios por puesto y botón de estado:
  - "Inscribirme" → "Inscripto ✓ (cancelar)"
  - "Sumarme a la lista de espera" → "En lista de espera · posición 3"
  - "Inscripción cerrada"
- Para torneos finalizados: podio con avatar, nombre y puesto.
- Deep link `cafeapp://tournaments/{id}`.

## Admin web
- Formulario de torneo con editor de premios por puesto.
- Panel del día del torneo: lista de inscriptos con estado, escáner para check-in, botón "Agregar walk-in" e "Iniciar torneo".
- Carga de resultados arrastrando a los participantes al orden final, con previsualización de los premios automáticos antes de publicar.
