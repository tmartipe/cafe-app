# 03 · Créditos de tienda — Diseño

## Modelo de datos

```sql
-- módulo credits
create table credits_config (
  branch_id               uuid primary key,
  topup_min_minor         bigint not null default 100000,     -- $1.000
  topup_max_minor         bigint not null default 10000000,   -- $100.000
  balance_max_minor       bigint not null default 30000000    -- $300.000
);

create table credits_ledger (                 -- append-only
  id               uuid primary key,
  member_id        uuid not null,
  type             text not null check (type in ('TOPUP','GRANT','SPEND','VOID','ADJUSTMENT')),
  amount_minor     bigint not null,           -- + acredita, − debita
  currency         char(3) not null default 'ARS',
  balance_after_minor bigint not null check (balance_after_minor >= 0),
  payment_method   text check (payment_method in ('CASH','CARD','TRANSFER','OTHER')),  -- solo TOPUP
  voids_id         uuid unique references credits_ledger,   -- CRD-R14: una sola anulación
  reason           text,
  scan_session_id  uuid,
  authorized_by    uuid,                       -- manager que autorizó (R11)
  actor_id         uuid not null,
  branch_id        uuid not null,
  business_date    date not null,              -- día comercial en ART
  idempotency_key  uuid unique,
  created_at       timestamptz not null,
  constraint topup_has_method check (type <> 'TOPUP' or payment_method is not null),
  constraint reason_required check (type not in ('GRANT','VOID','ADJUSTMENT') or reason is not null)
);
create index on credits_ledger (member_id, created_at desc);
create index on credits_ledger (branch_id, business_date);

create table credits_balance (
  member_id      uuid primary key,
  balance_minor  bigint not null check (balance_minor >= 0),
  version        bigint not null
);
```

Además de la protección por código, el usuario de base de datos de la aplicación tiene **revocados `UPDATE` y `DELETE`** sobre `credits_ledger` (CRD-NF2).

**Saldo histórico (R17):** `SELECT sum(amount_minor) FROM credits_ledger WHERE created_at < :fecha`. Para la fecha actual se usa `sum(credits_balance.balance_minor)`. Un job nocturno compara ambos valores y alerta si hay diferencia.

## API mobile (`/api/mobile/v1`)

| Método | Ruta | Descripción | Req. |
|---|---|---|---|
| GET | `/credits/summary` | `{ balance: Money }` | R1 |
| GET | `/credits/movements?cursor=` | Historial | R2 |

## API admin (`/api/admin/v1`)

Todas las escrituras requieren `Idempotency-Key`.

| Método | Ruta | Rol | Req. |
|---|---|---|---|
| POST | `/scan-sessions/{id}/credit-topups` | STAFF | R4–R6, R8 |
| POST | `/scan-sessions/{id}/credit-spends` | STAFF (+ MANAGER si es manual) | R9–R13 |
| POST | `/members/{id}/credit-grants` | MANAGER | R7, R8 |
| POST | `/credits-ledger/{entryId}/void` | MANAGER | R14, R15 |
| POST | `/members/{id}/credit-adjustments` | ADMIN | R16 |
| GET | `/members/{id}/credit-movements` | STAFF | R2 |
| GET | `/reports/credits/outstanding?at=` | ADMIN | R17 |
| GET | `/reports/credits/daily-close?branchId=&date=` (`Accept: text/csv` para exportar) | MANAGER | R18, R19 |
| GET/PUT | `/credits-config` | ADMIN | R5, R6 |

**Consumo:**
```json
// request
{ "amount": { "amountMinor": 450000, "currency": "ARS" },
  "managerApproval": { "managerId": "…", "pin": "…" } }   // solo si la sesión es MANUAL
// response 201
{ "entryId": "…", "balanceAfter": { "amountMinor": 550000, "currency": "ARS" } }
// response 422
{ "code": "CREDITS_INSUFFICIENT", "available": { "amountMinor": 300000, "currency": "ARS" } }
```

### Autorización de manager en caja
Para R11 (y PTS-R5/R8), el `MANAGER` ingresa un **PIN de 4–6 dígitos** propio en la misma pantalla de caja, sin cerrar la sesión del staff. El PIN se guarda hasheado en `staff_pin(user_id, pin_hash)` y se bloquea tras 5 intentos fallidos. El ledger guarda `authorized_by`.

## Integración con otros módulos
- `credits` expone `CreditsQuery.balanceOf(memberId)` para el resumen de la sesión de escaneo (02) y para el chequeo de eliminación de cuenta (AUTH-R16).
- `tournaments` puede invocar `CreditsCommands.grant(...)` cuando un `MANAGER` publica los premios de un torneo (06).
- `notifications` escucha `CreditsAdded` y `CreditsSpent`.

## Mobile
- Tarjeta de créditos en el home y en "Mi tarjeta" con el saldo formateado en es-AR (`$ 5.500,00`), usando un formateador propio en `commonMain` porque `NumberFormat` no existe en KMP.
- Pantalla de historial con íconos por tipo y un banner fijo "Podés cargar créditos en caja" (R3).

## Admin web
- En la ficha de caja: botones **Cargar** y **Cobrar con créditos**, con teclado numérico grande y confirmación que muestra el saldo resultante.
- En **Cobrar**, si el saldo no alcanza, se ofrece "Usar todo el saldo ($3.000) y cobrar el resto aparte", que manda un consumo por el saldo disponible.
- Pantalla de **Cierre diario** con totales por medio de pago y exportación a CSV.
