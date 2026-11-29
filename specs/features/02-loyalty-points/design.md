# 02 · Tarjeta de puntos — Diseño

## Modelo de datos

```sql
-- módulo loyalty
create table loyalty_config (                -- una fila por sucursal
  branch_id            uuid primary key,
  pesos_per_point_minor bigint not null default 10000,   -- $100,00
  max_earns_per_day    int not null default 5,
  manual_entry_requires_manager boolean not null default false
);

create table points_promotion (              -- multiplicadores
  id          uuid primary key,
  name        text not null,
  multiplier  numeric(3,1) not null check (multiplier >= 1),
  days_of_week int[],                        -- 1=lunes … 7=domingo; null = todos
  starts_at   timestamptz not null,
  ends_at     timestamptz not null
);

create table member_scan_session (
  id            uuid primary key,
  member_id     uuid not null,
  staff_id      uuid not null,
  branch_id     uuid not null,
  method        text not null check (method in ('QR','MANUAL')),
  totp_step     bigint,                      -- para anti-replay
  created_at    timestamptz not null,
  expires_at    timestamptz not null,        -- created_at + 5 min
  unique (member_id, totp_step)              -- PTS-R4: un paso abre una sola sesión
);

create table points_ledger (                 -- append-only (constitution P2)
  id              uuid primary key,
  member_id       uuid not null,
  type            text not null check (type in ('EARN','REDEEM','REVERSAL','ADJUSTMENT')),
  points          int not null,              -- positivo o negativo
  balance_after   int not null check (balance_after >= 0),
  purchase_amount_minor bigint,
  ticket_number   text,
  multiplier      numeric(3,1),
  reward_id       uuid,
  reverses_id     uuid references points_ledger,
  reason          text,
  scan_session_id uuid,
  actor_id        uuid,
  branch_id       uuid,
  idempotency_key uuid unique,
  created_at      timestamptz not null
);
create unique index on points_ledger (branch_id, ticket_number, (created_at at time zone 'America/Argentina/Buenos_Aires')::date)
  where ticket_number is not null and type = 'EARN';       -- PTS-R7

create table points_balance (
  member_id       uuid primary key,
  balance         int not null check (balance >= 0),
  last_activity_at timestamptz not null,
  version         bigint not null              -- optimistic locking
);

create table reward (
  id           uuid primary key,
  name         text not null,
  description  text,
  image_key    text,
  cost_points  int not null check (cost_points > 0),
  stock        int,                            -- null = ilimitado
  stamps       int check (stamps between 2 and 20),  -- PTS-R20: tarjeta de sellos (null = premio común)
  active       boolean not null default true,
  valid_from   timestamptz,
  valid_until  timestamptz
);
```

**Concurrencia (NF2):** toda escritura al ledger hace `SELECT … FROM points_balance WHERE member_id = ? FOR UPDATE`, calcula `balance_after`, inserta en el ledger y actualiza el balance en la misma transacción. El stock de premios se decrementa con `UPDATE reward SET stock = stock - 1 WHERE id = ? AND stock > 0`.

## Validación del código de socio

```
payload = "CAFE1:<memberPublicId>:<totp6>"

validate(payload):
  parse; si el prefijo no es CAFE1 → INVALID_CODE
  sesiones activas del socio = device_session no revocadas
  para cada sesión: para step en [now-1, now, now+1]:
     si HOTP(member_secret, step) == totp6 → match(step)
  sin match → MEMBER_CODE_EXPIRED
  insertar member_scan_session(member, step)  → si viola unique → MEMBER_CODE_ALREADY_USED
```

La comparación se hace en tiempo constante. Un socio con varios dispositivos tiene un secreto por dispositivo, y se prueban todos (en la práctica, 1 o 2).

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/loyalty/summary` | `{ balance, nextReward? }` | R12 |
| GET | `/loyalty/movements?cursor=` | Historial | R15 |
| GET | `/loyalty/rewards` | Catálogo con `missingPoints` por premio | R12 |

El QR se genera localmente, así que no requiere endpoint.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| POST | `/scan-sessions` | STAFF | R3–R5 |
| GET | `/scan-sessions/{id}` | STAFF | R3 |
| POST | `/scan-sessions/{id}/points-earn` | STAFF | R6–R10 |
| POST | `/scan-sessions/{id}/reward-redemptions` | STAFF | R13, R14 |
| POST | `/points-ledger/{entryId}/reversal` | MANAGER | R16 |
| POST | `/members/{id}/points-adjustments` | MANAGER | R17 |
| CRUD | `/rewards` | MANAGER | R11 |
| CRUD | `/points-promotions` | MANAGER | R10 |
| GET/PUT | `/loyalty-config` | ADMIN | R6, R8 |

**Request de escaneo:**
```json
{ "code": "CAFE1:0193…:482913" }        // o { "memberNumber": 10234 }
```
**Respuesta (resumen del socio):**
```json
{
  "scanSessionId": "0193…",
  "expiresAt": "2026-11-11T17:05:00Z",
  "member": { "id": "…", "name": "Ana P.", "memberNumber": 10234, "avatarUrl": "…", "emailVerified": true },
  "points": { "balance": 140 },
  "credits": { "balance": { "amountMinor": 500000, "currency": "ARS" } },
  "applicableCoupons": [ … ],
  "redeemableRewards": [ … ]
}
```
**Sumar puntos** (con `Idempotency-Key`):
```json
// request
{ "purchaseAmount": { "amountMinor": 450000, "currency": "ARS" }, "ticketNumber": "A-001234" }
// response
{ "pointsEarned": 90, "multiplier": 2.0, "promotion": "Doble puntos martes", "balanceAfter": 230 }
```

Las operaciones de créditos (03) y cupones (04) cuelgan de la misma sesión: `/scan-sessions/{id}/credit-*`, `/scan-sessions/{id}/coupon-redemptions`.

## Vencimiento
Por decisión del 29/11/2026 los puntos no vencen, así que no hay jobs. `points_balance.last_activity_at` se mantiene igual, para poder sumar el vencimiento por inactividad más adelante sin migrar datos.

## Tarjeta de sellos (PTS-R20)
Es un `reward` con `stamps` (N). En el catálogo mobile se devuelve `stamps` y la app dibuja N casilleros: cada uno vale `cost_points / N` puntos y se llenan `min(N, floor(balance / (cost_points / N)))`. El canje es el de cualquier premio.

## Mobile
- **Pantalla "Mi tarjeta"**: QR grande (generado con una librería KMP de QR o con `expect/actual`: ZXing en Android, CoreImage en iOS), barra de progreso de 30 segundos, número de socio y saldo.
- **TOTP** en `commonMain` con `kotlincrypto` (HMAC-SHA1). Test con los vectores de RFC 6238.
- **Brillo** (R2): `expect fun setMaxBrightness(enabled: Boolean)` → `WindowManager.LayoutParams.screenBrightness` en Android y `UIScreen.main.brightness` en iOS.
- **Cache offline**: saldo e historial se guardan en Room, de modo que "Mi tarjeta" funciona sin red mostrando "actualizado hace X".
- **QR**: encoder propio en `commonMain` (modo byte, corrección M), así Android e iOS dibujan el mismo QR sin dependencias por plataforma. Los tests de Android lo decodifican con ZXing.
- **TOTP**: SHA-1 y HMAC propios en `commonMain` (sin dependencias), verificados con los vectores de RFC 2202 y RFC 6238.

## Admin web
- **Pantalla "Caja"** con un único flujo: escanear (cámara del navegador con `BarcodeDetector` o lector USB que tipea) → ficha del socio → acciones (sumar puntos, canjear premio, créditos, cupones).
- Un contador visible muestra el tiempo restante de la sesión de escaneo.
