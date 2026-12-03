# 02 · Tarjeta de puntos — Requisitos

## Contexto
Los socios suman puntos por cada compra y los canjean por premios del catálogo (ej. "Café chico gratis = 80 puntos"). La operación ocurre en caja: el staff escanea el código de socio desde el admin panel (tablet o PC con cámara/lector). Esta feature también define el **escaneo del código de socio**, que reutilizan créditos (03) y cupones (04).

## Historias de usuario

- **H1.** Como socio, quiero mostrar mi código en caja, para sumar puntos con cada compra.
- **H2.** Como socio, quiero ver mi saldo de puntos y el historial de movimientos.
- **H3.** Como socio, quiero ver el catálogo de premios y cuántos puntos me faltan para cada uno.
- **H4.** Como staff, quiero escanear el código de un socio y sumarle puntos según el monto de la compra.
- **H5.** Como staff, quiero canjear un premio para un socio en caja.
- **H6.** Como encargado, quiero configurar cuántos puntos se ganan por peso y gestionar el catálogo de premios.
- **H7.** Como encargado, quiero revertir una carga de puntos hecha por error.

## Criterios de aceptación

### Código de socio
- **PTS-R1.** EL sistema DEBERÁ mostrar en la app un QR con el código de socio que rota cada 30 segundos y funciona sin conexión (ver `architecture.md` §4).
- **PTS-R1b.** EL sistema DEBERÁ mostrar debajo del QR un **código de caja de 8 dígitos** (formato `4829 1307`) que rota cada 3 minutos, con una barra del tiempo restante, y que funciona sin conexión. El código DEBERÁ identificar al socio por sí solo, sin el número de socio.
- **PTS-R2.** MIENTRAS se muestra el QR, LA app DEBERÁ subir el brillo de la pantalla al máximo y restaurarlo al salir.
- **PTS-R3.** CUANDO el staff escanea un código válido, EL sistema DEBERÁ abrir una **sesión de escaneo** válida por 5 minutos y mostrar: nombre, foto, número de socio, saldo de puntos, saldo de créditos, cupones aplicables y premios alcanzables.
- **PTS-R4.** SI el código está vencido (QR fuera de la ventana de ±1 paso; código de caja fuera de la ventana descrita en `architecture.md` §4), ya fue usado para abrir otra sesión, o la cuenta está desactivada, ENTONCES EL sistema DEBERÁ rechazarlo con un mensaje claro para el staff.
- **PTS-R5.** CUANDO el staff tipea el código de caja en lugar de escanear el QR, EL sistema DEBERÁ identificar al socio con ese código, abrir la sesión de escaneo y registrar que fue por código (`CODE`). Una sesión abierta por código permite las mismas operaciones que una abierta por QR.
- **PTS-R5b.** SI el código de caja coincide con más de un socio, ENTONCES EL sistema NO DEBERÁ abrir la sesión y DEBERÁ responder `MEMBER_CODE_AMBIGUOUS`, para que el staff pida el código siguiente o escanee el QR.
- **PTS-R5c.** EL sistema NO DEBERÁ abrir una sesión de escaneo a partir del número de socio. El número solo sirve para buscar al socio (AUTH-R18), sin operar sobre su cuenta.

### Acumulación
- **PTS-R6.** CUANDO el staff registra una compra con monto M dentro de una sesión de escaneo, EL sistema DEBERÁ acreditar `floor(M / pesosPorPunto) × multiplicador` puntos, donde `pesosPorPunto` es configurable (por defecto $100) y `multiplicador` vale 1 salvo promoción activa.
- **PTS-R7.** EL sistema DEBERÁ permitir registrar un número de ticket opcional. SI se repite un número de ticket ya usado en la misma sucursal y el mismo día, ENTONCES DEBERÁ rechazarlo (`POINTS_DUPLICATE_TICKET`).
- **PTS-R8.** SI un socio ya tiene N cargas de puntos en el día (N configurable, por defecto 5), ENTONCES EL sistema DEBERÁ rechazar nuevas cargas salvo autorización de un `MANAGER`.
- **PTS-R9.** CUANDO se acreditan puntos, EL sistema DEBERÁ publicar `PointsEarned`, para que el socio reciba una notificación ("Sumaste 12 puntos ☕").
- **PTS-R10.** DONDE haya una promoción de multiplicador activa (ej. "doble puntos los martes"), EL sistema DEBERÁ aplicarla automáticamente y mostrarla en el resumen de la operación.

### Catálogo y canje de premios
- **PTS-R11.** EL encargado DEBERÁ poder crear, editar, activar y desactivar premios con: nombre, descripción, imagen, costo en puntos, stock opcional y vigencia opcional.
- **PTS-R12.** EL socio DEBERÁ ver los premios activos ordenados por costo, con el progreso hacia cada uno ("te faltan 20 puntos").
- **PTS-R13.** CUANDO el staff canjea un premio dentro de una sesión de escaneo, EL sistema DEBERÁ descontar los puntos, decrementar el stock si corresponde y registrar el canje.
- **PTS-R14.** SI el saldo es insuficiente, el premio no tiene stock o el email del socio no está verificado, ENTONCES EL sistema DEBERÁ rechazar el canje (`POINTS_INSUFFICIENT`, `REWARD_OUT_OF_STOCK`, `AUTH_EMAIL_NOT_VERIFIED`).

### Historial, reversos y vencimiento
- **PTS-R15.** EL socio DEBERÁ ver su historial paginado: fecha, tipo (compra, canje, reverso, ajuste), puntos y saldo resultante.
- **PTS-R16.** CUANDO un `MANAGER` revierte una carga dentro de los 7 días, EL sistema DEBERÁ crear un movimiento compensatorio que referencie al original, con un motivo obligatorio. SI el saldo actual no alcanza para el reverso, ENTONCES DEBERÁ rechazarlo y sugerir un ajuste manual.
- **PTS-R17.** EL `MANAGER` DEBERÁ poder hacer ajustes manuales (positivos o negativos) con motivo obligatorio. El saldo nunca puede quedar negativo.
- ~~**PTS-R18.**~~ ~~**PTS-R19.**~~ *(Decisión 29/11/2026: por ahora los puntos **no vencen**. Si más adelante se agrega vencimiento, se retoma la propuesta de vencer el saldo tras 12 meses sin movimientos, con aviso 15 días antes.)*

### Tarjeta de sellos
- **PTS-R20.** EL encargado DEBERÁ poder marcar un premio como **tarjeta de sellos** con N sellos (ej. "10 cafés = 1 café gratis"). LA app DEBERÁ mostrarlo como una tarjeta con N casilleros, donde cada sello equivale a `costo / N` puntos y los sellos llenos son `floor(saldo / (costo / N))`, hasta N. Canjearlo descuenta el costo completo, como cualquier premio. *(Decisión 29/11/2026: sellos desde el inicio, modelados como premio de costo fijo.)*

## Requisitos no funcionales
- **PTS-NF1.** Escanear y sumar puntos DEBERÁ resolverse en menos de 1 segundo (p95) del lado del servidor. Es una operación de mostrador.
- **PTS-NF2.** Dos cargas o canjes concurrentes sobre el mismo socio NO DEBERÁN producir un saldo inconsistente.
- **PTS-NF3.** El QR DEBERÁ ser legible por lectores 2D comunes con nivel de corrección de errores M.
- **PTS-NF4.** Adivinar un código de caja DEBERÁ ser impráctico: SI un staff acumula 5 códigos de caja rechazados en una ventana de 10 minutos, ENTONCES EL sistema DEBERÁ bloquearle el ingreso por código hasta que termine esa ventana (`429` con `Retry-After`); SI acumula 20 en una ventana de 24 horas, ENTONCES DEBERÁ bloqueárselo hasta que termine esa ventana y registrar un evento de auditoría. Las ventanas empiezan con el primer rechazo. El escaneo de QR no se bloquea.

## Fuera de alcance
- Integración automática con el sistema de punto de venta (POS). El staff carga el monto a mano. Se evalúa en una fase futura.
- Niveles de socio (bronce, plata, oro).
- Transferir puntos entre socios.
- Vencimiento de puntos (ver Decisiones).

## Preguntas abiertas
- ¿Qué premios iniciales tendrá el catálogo y con qué costos? (se cargan desde el admin; no bloquea el desarrollo)

## Decisiones
- **29/11/2026:** los puntos no vencen (PTS-R18 y R19 quedan fuera); hay tarjeta de sellos desde el inicio (PTS-R20).
- **03/12/2026:** se elimina el ingreso por número de socio, porque es fijo y se puede leer o adivinar. Lo reemplaza un código de caja de 8 dígitos que rota cada 3 minutos e identifica al socio por sí solo (PTS-R1b, R5, R5b, R5c, NF4). Con eso deja de existir la sesión "manual" y la confirmación de `MANAGER` asociada (ver también CRD-R11).
