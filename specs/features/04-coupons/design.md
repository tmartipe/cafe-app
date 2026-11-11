# 04 · Cupones de descuento — Diseño

## Modelo de datos

```sql
-- módulo coupons
create table coupon_campaign (
  id                uuid primary key,
  title             text not null,
  description       text,
  terms             text,
  image_key         text,
  benefit_type      text not null check (benefit_type in ('PERCENT','FIXED_AMOUNT','FREE_ITEM')),
  percent           int check (percent between 1 and 100),
  max_discount_minor bigint,                  -- tope para PERCENT
  amount_minor      bigint,                   -- FIXED_AMOUNT
  free_item         text,                     -- FREE_ITEM
  min_purchase_minor bigint,
  distribution      text not null check (distribution in ('ALL_MEMBERS','SEGMENT','SPECIFIC','PROMO_CODE','AUTOMATIC')),
  segment_filter    jsonb,                    -- ver abajo
  promo_code        citext unique,            -- solo PROMO_CODE
  trigger           text check (trigger in ('WELCOME','BIRTHDAY')),
  max_coupons       int,                      -- tope global
  issued_count      int not null default 0,
  valid_until       timestamptz,              -- fin fijo …
  valid_days        int,                      -- … o días desde la asignación
  status            text not null check (status in ('DRAFT','ACTIVE','PAUSED','ENDED')),
  created_by        uuid not null,
  created_at        timestamptz not null,
  constraint one_validity check ((valid_until is null) <> (valid_days is null))
);
-- un solo WELCOME y un solo BIRTHDAY activos a la vez
create unique index on coupon_campaign (trigger) where status = 'ACTIVE' and trigger is not null;

create table coupon (
  id             uuid primary key,
  campaign_id    uuid not null references coupon_campaign,
  member_id      uuid not null,
  status         text not null check (status in ('AVAILABLE','REDEEMED','EXPIRED','REVOKED')),
  issued_at      timestamptz not null,
  expires_at     timestamptz not null,
  issue_key      text,                       -- ej. 'BIRTHDAY:2026' para CPN-R13
  version        bigint not null default 0,
  unique (campaign_id, member_id, issue_key)  -- un socio no recibe dos veces la misma campaña
);
create index on coupon (member_id, status, expires_at);

create table coupon_redemption (
  id                  uuid primary key,
  coupon_id           uuid not null references coupon,
  purchase_amount_minor bigint not null,
  discount_minor      bigint,               -- calculado; null para FREE_ITEM
  scan_session_id     uuid not null,
  actor_id            uuid not null,
  branch_id           uuid not null,
  business_date       date not null,
  voided_at           timestamptz,
  voided_by           uuid,
  void_reason         text,
  idempotency_key     uuid unique,
  created_at          timestamptz not null
);
create unique index on coupon_redemption (coupon_id) where voided_at is null;  -- NF2
```

**`segment_filter`** (validado con un JSON Schema):
```json
{ "birthMonth": 11, "inactiveDays": 30, "registeredWithinDays": 60, "minPoints": 100 }
```
Los criterios presentes se combinan con AND. Para resolverlos, `coupons` consulta las interfaces públicas `ProfileQuery` y `LoyaltyQuery`, no las tablas de otros módulos.

## Cálculo del descuento
```
PERCENT:      d = min(round(purchase × percent / 100), max_discount ?: ∞)
FIXED_AMOUNT: d = min(amount, purchase)
FREE_ITEM:    d = null; se devuelve free_item
```
El redondeo es half-up al peso entero, porque la caja no maneja centavos.

## Asignación masiva (NF1)
1. Al publicar, se crea un job `CouponIssuanceJob(campaignId)` (tabla de jobs + `@Scheduled` poller, o Spring Batch).
2. El job recorre los socios elegibles en páginas de 1.000 y hace `INSERT … ON CONFLICT DO NOTHING` + `UPDATE coupon_campaign SET issued_count = issued_count + n` respetando `max_coupons`.
3. Por cada página publica un `CouponsAssignedBatch(memberIds)`, para que `notifications` envíe en lote y no emita 10.000 eventos sueltos.

## Concurrencia en el canje (NF2)
`UPDATE coupon SET status='REDEEMED', version = version+1 WHERE id=? AND status='AVAILABLE' AND expires_at > now()`. Si afecta 0 filas → `COUPON_NOT_AVAILABLE`. El índice único parcial en `coupon_redemption` es una segunda barrera.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/coupons?status=AVAILABLE\|REDEEMED\|EXPIRED&cursor=` | Billetera | R8 |
| GET | `/coupons/{id}` | Detalle | R9 |
| POST | `/coupons/claim` | `{ "code": "VERANO26" }` | R10, R11 |

**Ejemplo de cupón:**
```json
{
  "id": "…", "title": "20% en tu café", "benefit": { "type": "PERCENT", "percent": 20, "maxDiscount": { "amountMinor": 200000, "currency": "ARS" } },
  "minPurchase": null, "expiresAt": "2026-11-30T02:59:59Z", "status": "AVAILABLE", "imageUrl": "…", "terms": "…"
}
```
Errores de reclamo: `COUPON_CODE_INVALID`, `COUPON_CAMPAIGN_INACTIVE`, `COUPON_SOLD_OUT`, `COUPON_ALREADY_CLAIMED`, `RATE_LIMITED`.

## API admin (`/api/admin/v1`)

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| CRUD | `/coupon-campaigns` | MANAGER | R1–R5 |
| POST | `/coupon-campaigns/{id}/audience-preview` | MANAGER | R4 |
| POST | `/coupon-campaigns/{id}/publish` · `/pause` · `/end` | MANAGER | R6, R7 |
| GET | `/coupon-campaigns/{id}/stats` | MANAGER | R20 |
| GET | `/scan-sessions/{id}/coupons?purchaseAmountMinor=` | STAFF | R14 |
| POST | `/scan-sessions/{id}/coupon-redemptions` | STAFF | R15–R17 |
| POST | `/coupon-redemptions/{id}/void` | MANAGER | R18 |

## Eventos consumidos
- `EmailVerified` (de `identity`) → cupón `WELCOME` (R12).
- Job diario 00:05 ART → socios que cumplen años hoy → cupón `BIRTHDAY` con `issue_key = 'BIRTHDAY:<año>'` (R13).
- Job diario → cupones que vencen en 3 días → `CouponExpiringSoon` (R19); cupones vencidos → `status = EXPIRED`.

## Mobile
- **Billetera** con tabs y tarjetas visuales tipo "ticket" (borde dentado) con el beneficio en grande.
- Botón **"Tengo un código"** → bottom sheet con input en mayúsculas.
- En el detalle, un botón **"Usar en caja"** abre directamente "Mi tarjeta" (el QR de socio). No hay QR por cupón: el staff los ve en la sesión de escaneo.

## Admin web
- Wizard de campaña en 4 pasos: Beneficio → Audiencia (con conteo en vivo) → Vigencia y tope → Revisión y publicación.
- En la ficha de caja, la sección **Cupones** muestra los aplicables al monto cargado; al canjear, se muestra en grande "Aplicar $1.200 de descuento" o "Entregar: medialuna".
