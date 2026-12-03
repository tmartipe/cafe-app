# 03 · Créditos de tienda — Requisitos

## Contexto
Los créditos son saldo en pesos que el socio tiene en la cafetería. **Solo el staff puede acreditarlos**, desde el admin panel, en dos casos:
- **Recarga**: el socio paga en caja (efectivo, tarjeta, transferencia) y se le acredita el mismo monto.
- **Bonificación**: la cafetería regala saldo (premio de torneo, compensación por un error, promoción).

El socio usa sus créditos para pagar en caja, total o parcialmente. La app solo muestra el saldo y el historial. A diferencia de los puntos, **los créditos tienen valor monetario** y son una deuda de la cafetería con el socio, por eso las reglas de auditoría son más estrictas.

## Historias de usuario

- **H1.** Como socio, quiero ver mi saldo de créditos y en qué lo gasté.
- **H2.** Como socio, quiero pagar total o parcialmente con mis créditos mostrando mi código.
- **H3.** Como staff, quiero cargar créditos a un socio que me paga en caja.
- **H4.** Como staff, quiero descontar créditos cuando el socio paga con ellos.
- **H5.** Como encargado, quiero bonificar créditos (ej. premio de un torneo) y anular operaciones erróneas.
- **H6.** Como dueño, quiero saber cuánto saldo de créditos hay en circulación y conciliar las recargas con la caja.

## Criterios de aceptación

### Consulta (mobile)
- **CRD-R1.** EL socio DEBERÁ ver su saldo actual de créditos en el home y en "Mi tarjeta".
- **CRD-R2.** EL socio DEBERÁ ver su historial paginado: fecha, tipo (recarga, bonificación, consumo, anulación, ajuste), monto, saldo resultante y sucursal.
- **CRD-R3.** LA app NO DEBERÁ ofrecer ninguna forma de cargar créditos. DEBERÁ mostrar el texto informativo "Podés cargar créditos en caja".

### Recarga y bonificación (admin)
- **CRD-R4.** CUANDO el staff registra una recarga dentro de una sesión de escaneo, EL sistema DEBERÁ exigir monto y medio de pago (`CASH`, `CARD`, `TRANSFER`, `OTHER`) y acreditar el monto completo.
- **CRD-R5.** EL monto de una recarga DEBERÁ estar entre un mínimo y un máximo configurables (por defecto $1.000 y $100.000).
- **CRD-R6.** SI una recarga dejaría el saldo por encima del máximo configurable (por defecto $300.000), ENTONCES EL sistema DEBERÁ rechazarla (`CREDITS_BALANCE_LIMIT`).
- **CRD-R7.** CUANDO un `MANAGER` registra una bonificación, EL sistema DEBERÁ exigir un motivo y DEBERÁ poder hacerla sin sesión de escaneo, buscando al socio (ej. premio de torneo cargado después).
- **CRD-R8.** CUANDO se acreditan créditos, EL sistema DEBERÁ publicar `CreditsAdded` para notificar al socio.

### Consumo (admin)
- **CRD-R9.** CUANDO el staff registra un consumo dentro de una sesión de escaneo, EL sistema DEBERÁ descontar el monto indicado.
- **CRD-R10.** SI el monto supera el saldo, ENTONCES EL sistema DEBERÁ rechazar la operación (`CREDITS_INSUFFICIENT`) e informar el saldo disponible, para que el staff cobre la diferencia por otro medio.
- ~~**CRD-R11.**~~ *(Decisión 03/12/2026: ya no existe la sesión "manual" por número de socio. Una sesión abierta con el código de caja de 8 dígitos tiene la misma garantía que una abierta con QR (PTS-R5), así que el consumo no requiere autorización de un `MANAGER`.)*
- **CRD-R12.** SI el email del socio no está verificado, ENTONCES EL sistema DEBERÁ rechazar el consumo (`AUTH_EMAIL_NOT_VERIFIED`). Sí se permite la recarga.
- **CRD-R13.** CUANDO se consumen créditos, EL sistema DEBERÁ publicar `CreditsSpent` para notificar al socio ("Pagaste $4.500 con créditos. Saldo: $5.500").

### Anulaciones y ajustes
- **CRD-R14.** CUANDO un `MANAGER` anula una operación del mismo día comercial, EL sistema DEBERÁ crear un movimiento compensatorio que referencie al original, con motivo obligatorio. Una operación solo puede anularse una vez.
- **CRD-R15.** SI anular una recarga dejaría el saldo negativo, ENTONCES EL sistema DEBERÁ rechazar la anulación.
- **CRD-R16.** EL `ADMIN` DEBERÁ poder hacer ajustes manuales con motivo obligatorio. El saldo nunca puede quedar negativo.

### Reportes
- **CRD-R17.** EL `ADMIN` DEBERÁ poder ver el total de créditos en circulación (suma de saldos) a una fecha dada.
- **CRD-R18.** EL `MANAGER` DEBERÁ poder ver un cierre diario por sucursal: recargas por medio de pago, bonificaciones, consumos y anulaciones, con el detalle de qué staff hizo cada operación.
- **CRD-R19.** EL cierre diario DEBERÁ poder exportarse en CSV.

## Requisitos no funcionales
- **CRD-NF1.** Las mismas garantías de concurrencia e idempotencia que los puntos (PTS-NF2, constitution P3).
- **CRD-NF2.** Ningún endpoint permite modificar ni borrar movimientos de créditos. Se debe verificar con un test de arquitectura.

## Fuera de alcance
- Recarga online desde la app (decisión de producto: solo en caja).
- Transferir créditos entre socios.
- Reembolso de créditos en efectivo desde el sistema (si se hace, se registra como ajuste con motivo).

## Preguntas abiertas
- ¿Los créditos **vencen**? Conviene revisarlo con el contador: el saldo prepago es una obligación de la cafetería y puede haber implicancias de defensa del consumidor.
- ¿Las recargas suman puntos? Propuesta: **no** (los puntos se ganan al consumir, no al recargar), para no premiar dos veces el mismo dinero.
- ¿El consumo con créditos suma puntos? Propuesta: **sí**, igual que cualquier otro medio de pago.
- ¿Los créditos se pueden usar en todas las sucursales?
