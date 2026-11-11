# 05 · Calendario de eventos — Requisitos

## Contexto
La cafetería organiza eventos: música en vivo, catas, talleres de barismo, noches de juegos de mesa, presentaciones. Los socios los ven en un calendario, confirman asistencia cuando hace falta y reciben recordatorios. Los **torneos** (06) también aparecen en este calendario, pero tienen su propia lógica de inscripción.

## Historias de usuario

- **H1.** Como socio, quiero ver los próximos eventos en un calendario y en una lista.
- **H2.** Como socio, quiero filtrar eventos por categoría.
- **H3.** Como socio, quiero confirmar asistencia a un evento con cupo y cancelar si no puedo ir.
- **H4.** Como socio, quiero agregar un evento al calendario de mi teléfono.
- **H5.** Como socio, quiero recibir un recordatorio antes de un evento al que confirmé.
- **H6.** Como encargado, quiero publicar, editar y cancelar eventos, y ver quiénes confirmaron.
- **H7.** Como staff, quiero registrar la asistencia en la puerta.

## Criterios de aceptación

### Gestión (admin)
- **EVT-R1.** EL `MANAGER` DEBERÁ poder crear eventos con: título, descripción, categoría, imagen, sucursal, inicio, fin, precio informativo opcional ("Entrada: $5.000, se abona en el lugar") y modo de asistencia.
- **EVT-R2.** Los modos de asistencia DEBERÁN ser: `OPEN` (sin confirmación), `RSVP` (confirmación sin cupo) y `RSVP_LIMITED` (confirmación con cupo máximo).
- **EVT-R3.** Las categorías DEBERÁN ser administrables por el `MANAGER` (nombre, color, ícono).
- **EVT-R4.** Un evento DEBERÁ pasar por los estados `DRAFT` → `PUBLISHED` → (`CANCELLED` | finalizado por fecha). Solo los publicados son visibles en la app.
- **EVT-R5.** CUANDO se publica un evento, EL sistema DEBERÁ publicar `EventPublished`, para notificar a los socios suscriptos a esa categoría.
- **EVT-R6.** CUANDO se modifica la fecha, hora o lugar de un evento publicado, EL sistema DEBERÁ notificar a los socios que confirmaron.
- **EVT-R7.** CUANDO el `MANAGER` cancela un evento, EL sistema DEBERÁ exigir un mensaje para los asistentes y publicar `EventCancelled`.
- **EVT-R8.** EL `MANAGER` DEBERÁ poder duplicar un evento para crear rápidamente uno similar (ej. la noche de juegos de cada jueves).

### Calendario (mobile)
- **EVT-R9.** EL socio DEBERÁ ver los eventos y torneos publicados en una vista de lista (agrupada por día) y en una vista mensual con marcas en los días con actividad.
- **EVT-R10.** EL socio DEBERÁ poder filtrar por categoría y por "solo a los que voy".
- **EVT-R11.** El detalle del evento DEBERÁ mostrar: imagen, título, fecha y hora en hora local, sucursal con enlace a mapas, descripción, precio informativo, cupos disponibles (si aplica) y estado de la confirmación del socio.
- **EVT-R12.** EL calendario DEBERÁ funcionar sin conexión mostrando los últimos datos descargados.

### Asistencia
- **EVT-R13.** CUANDO el socio confirma un evento `RSVP` o `RSVP_LIMITED`, EL sistema DEBERÁ registrar la confirmación. SI el evento es `RSVP_LIMITED` y no quedan cupos, ENTONCES DEBERÁ rechazarla (`EVENT_FULL`).
- **EVT-R14.** EL socio DEBERÁ poder cancelar su confirmación hasta el inicio del evento, liberando el cupo.
- **EVT-R15.** SI el evento ya empezó o fue cancelado, ENTONCES EL sistema NO DEBERÁ aceptar confirmaciones.
- **EVT-R16.** EL socio DEBERÁ poder agregar el evento al calendario del dispositivo con título, horario, lugar y descripción.
- **EVT-R17.** 24 horas y 2 horas antes de un evento, EL sistema DEBERÁ publicar `EventReminderDue` para cada socio confirmado.
- **EVT-R18.** EL staff DEBERÁ poder registrar la asistencia de un socio escaneando su código de socio en el evento (check-in). Si el evento es `OPEN`, el check-in DEBERÁ funcionar sin confirmación previa.

### Reportes
- **EVT-R19.** EL `MANAGER` DEBERÁ ver por evento: confirmados, cancelados, cupos restantes y asistentes con check-in, y exportar la lista de confirmados.

## Requisitos no funcionales
- **EVT-NF1.** Dos confirmaciones simultáneas por el último cupo DEBERÁN resultar en una sola aceptada.
- **EVT-NF2.** Las horas se muestran siempre en la zona horaria del dispositivo, pero se crean en el admin en hora ART.

## Fuera de alcance
- Venta de entradas o cobro dentro de la app.
- Lista de espera para eventos (sí existe para torneos).
- Eventos recurrentes con regla de repetición (se cubre con "duplicar").

## Preguntas abiertas
- ¿El check-in a un evento debería sumar puntos? Se podría modelar como una promoción de puntos fija por asistencia.
- ¿Se quiere una opción de "Me interesa" para eventos `OPEN`, que habilite recordatorios sin ocupar cupo?
