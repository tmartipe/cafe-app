# 02 · Tarjeta de puntos — Diseño

## Modelo de datos

```sql
-- módulo loyalty
create table loyalty_config (                -- una fila por sucursal
  branch_id            uuid primary key,
  pesos_per_point_minor bigint not null default 10000,   -- $100,00
  max_earns_per_day    int not null default 5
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
  method        text not null check (method in ('QR','CODE')),   -- QR escaneado o código de caja tipeado
  code_step     bigint not null,             -- paso aceptado: de 30 s si es QR, de 180 s si es CODE
  created_at    timestamptz not null,
  expires_at    timestamptz not null,        -- created_at + 5 min
  unique (member_id, method, code_step)      -- PTS-R4: cada código abre una sola sesión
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

## Validación del QR

```
payload = "CAFE1:<memberPublicId>:<totp6>"

validate(payload):
  parse; si el prefijo no es CAFE1 → INVALID_CODE
  sesiones activas del socio = device_session no revocadas
  para cada sesión: para step en [now-1, now, now+1]:
     si HOTP(member_secret, step) == totp6 → match(step)
  sin match → MEMBER_CODE_EXPIRED
  insertar member_scan_session(member, 'QR', step)  → si viola unique → MEMBER_CODE_ALREADY_USED
```

La comparación se hace en tiempo constante. Un socio con varios dispositivos tiene un secreto por dispositivo, y se prueban todos (en la práctica, 1 o 2).

## Código de caja (PTS-R1b, R5, R5b, NF4)

```
cashier_key = HMAC-SHA1(member_secret, "mana-cashier-code-v1")   // 20 bytes, por dispositivo
code8       = TOTP(cashier_key, paso = 180 s, dígitos = 8)       // RFC 6238 (HOTP truncado mod 10^8)

pasos aceptados(now):
  s = floor(now / 180)
  [s-1, s]  +  [s+1] si now >= (s+1)*180 - 30      // tolerancia de 30 s de reloj adelantado

validateCashierCode(code8):
  si el staff está bloqueado (NF4) → 429 con Retry-After
  si no son 8 dígitos → registrar falla → MEMBER_CODE_INVALID
  candidatos = para cada paso aceptado: índice[paso].get(code8)    // set de member_id
  sin candidatos → registrar falla → MEMBER_CODE_EXPIRED
  más de un member_id distinto → MEMBER_CODE_AMBIGUOUS (no cuenta como falla)
  un socio → validar cuenta activa (PTS-R4)
           → insertar member_scan_session(member, 'CODE', paso) → si viola unique → MEMBER_CODE_ALREADY_USED
```

**Índice por paso** (`CashierCodeIndex`). El backend no recibe el `member_id`, así que tiene que encontrar al socio a partir del código. Para cada paso arma en memoria un mapa `code8 → {member_id}`: descifra el `member_secret` de cada `device_session` mobile activa de socios no eliminados, deriva `cashier_key` y calcula el código. Con 10.000 dispositivos son 10.000 descifrados y HMAC (unos pocos ms).
- Se arma al primer uso del paso y se descartan los pasos que salieron de la ventana.
- **Dispositivo nuevo:** al abrir una sesión mobile de socio, `TokenService` invalida el índice (después del commit), así el código funciona de inmediato. Además, si un código no aparece y el índice de ese paso tiene más de 5 s, se rearma una vez: cubre otra instancia del backend.
- **Dispositivo revocado:** cada candidato se confirma recalculando el código con los secretos activos del socio en ese momento, así un logout deja de servir al instante sin invalidar nada.
- El backend hoy corre en una sola instancia. Si se escala a varias, cada una arma su propio índice (es determinístico) y el rearmado por fallo cubre los logins hechos en otra instancia.

**Colisiones.** Con N dispositivos y 10⁸ códigos posibles, la chance de que el código de un socio coincida con el de otro en el mismo paso es ≈ N/10⁸: con 10.000 dispositivos, 1 de cada 10.000 ingresos por código. En ese caso se responde `MEMBER_CODE_AMBIGUOUS` y el socio muestra el código siguiente o el QR. Los dispositivos de un mismo socio que coinciden no son ambigüedad.

**Adivinar un código (NF4).** Un código al azar coincide con algún socio con probabilidad ≈ 2N/10⁸ (dos pasos aceptados): 1 en 5.000 con 10.000 dispositivos. Con el tope de 20 fallas en 24 h por staff, la chance de acertar en un día es ≈ 0,4 %, y cada rechazo queda en el log con el `staff_id`. Los dos topes usan el `RateLimiter` existente (claves `cashier-code-10m` y `cashier-code-day`, solo cuentan rechazos), y al llegar al tope de 24 h se registra un `WARN` de auditoría. Un código ambiguo, ya usado o de una cuenta desactivada no cuenta como rechazo: el código existe.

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
{ "code": "CAFE1:0193…:482913" }        // QR escaneado (o tipeado por un lector USB)
{ "code": "48291307" }                  // código de caja tipeado; se aceptan espacios ("4829 1307")
```
El backend distingue el tipo por el formato: si empieza con `CAFE1:` es QR, si son 8 dígitos (sin contar espacios) es código de caja. No existe la variante con `memberNumber`.

**Errores:** `422 MEMBER_CODE_INVALID` (formato), `422 MEMBER_CODE_EXPIRED` (no coincide con ningún socio en la ventana), `409 MEMBER_CODE_ALREADY_USED`, `409 MEMBER_CODE_AMBIGUOUS` (solo código de caja), `404 MEMBER_NOT_FOUND`, `422 MEMBER_DISABLED`, `429` (rate limit o bloqueo por NF4, con `Retry-After`).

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
- **Pantalla "Mi tarjeta"**: QR grande con su barra de 30 segundos y, debajo, el **código de caja** en grupos de 4 (`4829 1307`, tipografía monoespaciada, fácil de dictar) con su barra de 3 minutos y el texto "Si no te pueden escanear, dictá este código". Se muestran también el número de socio (solo informativo) y el saldo.
- **Código de caja** en `commonMain`: deriva `cashier_key` con el HMAC propio y reutiliza el generador TOTP con paso de 180 s y 8 dígitos. Test compartido con el backend: mismos vectores de RFC 6238 en 8 dígitos y un vector propio de derivación de `cashier_key`.
- **TOTP** en `commonMain` con `kotlincrypto` (HMAC-SHA1). Test con los vectores de RFC 6238.
- **Brillo** (R2): `expect fun setMaxBrightness(enabled: Boolean)` → `WindowManager.LayoutParams.screenBrightness` en Android y `UIScreen.main.brightness` en iOS.
- **Cache offline**: saldo e historial se guardan en Room, de modo que "Mi tarjeta" funciona sin red mostrando "actualizado hace X".
- **QR**: encoder propio en `commonMain` (modo byte, corrección M), así Android e iOS dibujan el mismo QR sin dependencias por plataforma. Los tests de Android lo decodifican con ZXing.
- **TOTP**: SHA-1 y HMAC propios en `commonMain` (sin dependencias), verificados con los vectores de RFC 2202 y RFC 6238.

## Admin web
- **Pantalla "Caja"** con un único flujo: escanear (cámara del navegador con `BarcodeDetector` o lector USB que tipea) **o tipear el código de caja de 8 dígitos** → ficha del socio → acciones (sumar puntos, canjear premio, créditos, cupones).
- Es el mismo campo que usa el lector USB: si lo tipeado es numérico, lo agrupa de a 4 ("4829 1307"), corta en 8 dígitos y envía solo al completar el octavo; si empieza con `CAFE1:` lo deja como viene. No hay campo de número de socio: tipear el número muestra "el número de socio no sirve".
- Mensajes: código vencido o inexistente → "Código incorrecto o vencido. Pedile el código que ve ahora en la app"; ambiguo → "Pedile al socio el próximo código o escaneá el QR"; bloqueo → "Demasiados códigos incorrectos. Probá de nuevo en X min o escaneá el QR".
- Un contador visible muestra el tiempo restante de la sesión de escaneo.
