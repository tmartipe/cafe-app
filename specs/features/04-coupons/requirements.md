# 04 · Cupones de descuento — Requisitos

## Contexto
Los cupones son beneficios que la cafetería da a los socios: "20% en tu próximo café", "$1.000 de descuento", "medialuna gratis". Se crean desde el admin como **campañas** y llegan al socio de distintas formas (a todos, a un segmento, automáticamente o con un código promocional). El socio los ve en su **billetera de cupones** y los usa en caja.

Como no hay integración con el POS, el sistema **registra** el canje y le indica al staff qué descuento aplicar; el descuento en sí se aplica en la caja registradora.

## Historias de usuario

- **H1.** Como socio, quiero ver mis cupones disponibles con su vencimiento y condiciones.
- **H2.** Como socio, quiero ingresar un código promocional (ej. `VERANO26`) para obtener un cupón.
- **H3.** Como socio, quiero recibir un cupón de bienvenida y uno en mi cumpleaños.
- **H4.** Como staff, quiero ver qué cupones puede usar el socio que tengo enfrente y canjear uno.
- **H5.** Como encargado, quiero crear campañas de cupones y elegir a quién llegan.
- **H6.** Como encargado, quiero saber cuántos cupones se canjearon por campaña.

## Criterios de aceptación

### Campañas (admin)
- **CPN-R1.** EL `MANAGER` DEBERÁ poder crear una campaña con: título, descripción, imagen opcional, tipo de beneficio, valor, monto mínimo de compra opcional, términos, y vigencia (fecha fija de fin **o** N días desde que se asigna).
- **CPN-R2.** Los tipos de beneficio DEBERÁN ser: `PERCENT` (1–100%, con tope opcional en pesos), `FIXED_AMOUNT` (pesos) y `FREE_ITEM` (descripción del producto).
- **CPN-R3.** Las formas de distribución DEBERÁN ser:
  - `ALL_MEMBERS`: a todos los socios activos al momento de publicar.
  - `SEGMENT`: a los socios que cumplan un filtro (ver CPN-R4).
  - `SPECIFIC`: a socios elegidos a mano.
  - `PROMO_CODE`: el socio lo reclama ingresando un código.
  - `AUTOMATIC`: se asigna ante un disparador (`WELCOME` o `BIRTHDAY`).
- **CPN-R4.** Los filtros de segmento DEBERÁN incluir: cumpleaños en un mes dado, socios sin compras en los últimos N días, socios registrados en los últimos N días y socios con al menos N puntos. Antes de publicar, EL sistema DEBERÁ mostrar cuántos socios recibirán el cupón.
- **CPN-R5.** Una campaña DEBERÁ poder tener un tope global de cupones (ej. "los primeros 100").
- **CPN-R6.** CUANDO se publica una campaña con distribución directa, EL sistema DEBERÁ asignar los cupones en segundo plano y publicar `CouponAssigned` por cada socio.
- **CPN-R7.** EL `MANAGER` DEBERÁ poder pausar una campaña (deja de asignar y de reclamarse por código) y finalizarla (además invalida los cupones no usados, con confirmación).

### Billetera (mobile)
- **CPN-R8.** EL socio DEBERÁ ver sus cupones en tres pestañas: **Disponibles**, **Usados** y **Vencidos**. Los disponibles se ordenan por vencimiento más próximo.
- **CPN-R9.** CUANDO el socio abre un cupón, LA app DEBERÁ mostrar el beneficio, las condiciones, el vencimiento y la instrucción "Mostrá tu código de socio en caja".
- **CPN-R10.** CUANDO el socio ingresa un código promocional válido, EL sistema DEBERÁ asignarle el cupón. SI el código no existe, la campaña está pausada o vencida, se alcanzó el tope o el socio ya lo reclamó, ENTONCES DEBERÁ responder con el error correspondiente.
- **CPN-R11.** SI hay 10 intentos de código fallidos en 1 hora para el mismo socio, ENTONCES EL sistema DEBERÁ bloquear nuevos intentos durante 1 hora.

### Automáticos
- **CPN-R12.** CUANDO un socio verifica su email por primera vez, EL sistema DEBERÁ asignarle el cupón de bienvenida activo, si existe.
- **CPN-R13.** EL día del cumpleaños del socio (00:00 ART), EL sistema DEBERÁ asignarle el cupón de cumpleaños activo, con validez de 7 días. Un socio recibe como máximo un cupón de cumpleaños por año calendario.

### Canje (admin)
- **CPN-R14.** EN una sesión de escaneo, EL sistema DEBERÁ listar los cupones disponibles del socio indicando cuáles aplican al monto ingresado (monto mínimo).
- **CPN-R15.** CUANDO el staff canjea un cupón, EL sistema DEBERÁ marcarlo como usado, registrar monto de compra, staff y sucursal, y devolver el descuento a aplicar en pesos (para `PERCENT` y `FIXED_AMOUNT`) o el producto (para `FREE_ITEM`).
- **CPN-R16.** SI el cupón está vencido, ya usado, la compra no alcanza el mínimo, o el email del socio no está verificado, ENTONCES EL sistema DEBERÁ rechazar el canje.
- **CPN-R17.** Se DEBERÁ poder canjear **un solo cupón por compra**.
- **CPN-R18.** CUANDO un `MANAGER` anula un canje del mismo día comercial, EL sistema DEBERÁ devolver el cupón al estado disponible si todavía está vigente.

### Avisos y reportes
- **CPN-R19.** 3 días antes de que venza un cupón no usado, EL sistema DEBERÁ publicar `CouponExpiringSoon`.
- **CPN-R20.** EL `MANAGER` DEBERÁ ver por campaña: asignados, canjeados, vencidos, tasa de canje y descuento total otorgado.

## Requisitos no funcionales
- **CPN-NF1.** Asignar una campaña a 10.000 socios DEBERÁ completarse en menos de 1 minuto, sin bloquear la API.
- **CPN-NF2.** El canje de un mismo cupón en dos cajas a la vez DEBERÁ resultar en un solo canje exitoso.

## Fuera de alcance
- Cupones aplicables solo a categorías de productos (requiere catálogo de productos / POS).
- Combinar varios cupones en una compra.
- Cupones transferibles o para regalar.

## Preguntas abiertas
- ¿Se puede usar un cupón en la misma compra en la que se pagan créditos o se canjea un premio? Propuesta: sí con créditos, no con premios.
- ¿La compra con cupón suma puntos sobre el monto con descuento? Propuesta: sí, sobre el monto final pagado.
