# 06 · Torneos — Requisitos

## Contexto
La cafetería organiza torneos (juegos de mesa, cartas, videojuegos). A diferencia de un evento, un torneo tiene **inscripción con cupo, lista de espera, check-in obligatorio, resultados y premios**. Los torneos aparecen en el calendario (05) y tienen su propia sección en la app.

En esta versión, el armado de llaves o rondas se hace fuera del sistema. La app se encarga de anunciar, inscribir, hacer el check-in y publicar resultados.

## Historias de usuario

- **H1.** Como socio, quiero ver los torneos anunciados con sus reglas, fecha, cupo y premios.
- **H2.** Como socio, quiero inscribirme y, si está lleno, quedar en lista de espera.
- **H3.** Como socio, quiero que me avisen si se liberó un lugar o si cambió algo del torneo.
- **H4.** Como socio, quiero ver los resultados y el podio cuando termina.
- **H5.** Como encargado, quiero crear torneos, gestionar inscriptos y publicar resultados.
- **H6.** Como encargado, quiero entregar premios en créditos o puntos a los ganadores desde el sistema.

## Criterios de aceptación

### Gestión (admin)
- **TRN-R1.** EL `MANAGER` DEBERÁ poder crear torneos con: nombre, juego, descripción, reglas, imagen, sucursal, inicio, duración estimada, formato (informativo: eliminación directa, round robin, suizo, libre), cupo máximo, apertura y cierre de inscripción, costo de inscripción informativo y premios por posición.
- **TRN-R2.** EL `MANAGER` DEBERÁ poder pedir un dato adicional al inscribirse (ej. "Tu usuario de Steam"), definido por torneo, opcional u obligatorio.
- **TRN-R3.** Un torneo DEBERÁ pasar por los estados `DRAFT` → `PUBLISHED` → `IN_PROGRESS` → `FINISHED`, o `CANCELLED` desde cualquier estado previo a `FINISHED`. El estado de inscripción (`NOT_OPEN`, `OPEN`, `CLOSED`) se calcula a partir de las fechas, el estado y el cupo.
- **TRN-R4.** CUANDO se publica un torneo, EL sistema DEBERÁ publicar `TournamentPublished`.
- **TRN-R5.** CUANDO cambian la fecha, la hora, la sucursal o las reglas de un torneo publicado, EL sistema DEBERÁ notificar a inscriptos y a la lista de espera.
- **TRN-R6.** CUANDO se cancela un torneo, EL sistema DEBERÁ exigir un mensaje y notificar a inscriptos y lista de espera.
- **TRN-R7.** EL `MANAGER` DEBERÁ poder dar de baja a un inscripto con un motivo, lo que libera el cupo.

### Inscripción (mobile)
- **TRN-R8.** EL socio DEBERÁ ver los torneos publicados en una sección propia, con pestañas **Próximos** y **Finalizados**.
- **TRN-R9.** MIENTRAS la inscripción esté abierta y haya cupo, EL socio DEBERÁ poder inscribirse completando el dato adicional si corresponde.
- **TRN-R10.** SI no hay cupo, ENTONCES EL socio DEBERÁ poder anotarse en la lista de espera y ver su posición.
- **TRN-R11.** SI el email del socio no está verificado, ENTONCES EL sistema DEBERÁ rechazar la inscripción (`AUTH_EMAIL_NOT_VERIFIED`).
- **TRN-R12.** EL socio DEBERÁ poder cancelar su inscripción o su lugar en la lista de espera hasta el cierre de la inscripción. Después del cierre, solo el staff puede darlo de baja.
- **TRN-R13.** CUANDO se libera un cupo antes del cierre de inscripción, EL sistema DEBERÁ promover automáticamente al primero de la lista de espera y notificarlo.
- **TRN-R14.** CUANDO se confirma una inscripción (directa o por promoción), EL sistema DEBERÁ publicar `TournamentRegistrationConfirmed`.
- **TRN-R15.** 24 horas antes del inicio, EL sistema DEBERÁ recordar a los inscriptos el horario y que deben hacer check-in.

### Día del torneo
- **TRN-R16.** EL staff DEBERÁ poder hacer check-in de los inscriptos escaneando su código de socio, desde 1 hora antes del inicio.
- **TRN-R17.** CUANDO el `MANAGER` pasa el torneo a `IN_PROGRESS`, EL sistema DEBERÁ marcar como `NO_SHOW` a los inscriptos sin check-in.
- **TRN-R18.** DONDE haya lugares libres al inicio, EL staff DEBERÁ poder inscribir y hacer check-in en el momento a socios presentes (walk-in), aunque la inscripción esté cerrada.

### Resultados y premios
- **TRN-R19.** EL `MANAGER` DEBERÁ poder cargar la posición final de los participantes (al menos el podio) y una nota opcional, y publicar los resultados. Esto pasa el torneo a `FINISHED`.
- **TRN-R20.** CUANDO se publican los resultados, EL sistema DEBERÁ publicar `TournamentResultsPublished` y mostrar el podio en el detalle del torneo.
- **TRN-R21.** DONDE un premio por posición sea en créditos o puntos, CUANDO se publican los resultados, EL sistema DEBERÁ acreditarlo al ganador vía los módulos `credits` (bonificación) y `loyalty` (ajuste), con el torneo como motivo. Cada premio se acredita una sola vez aunque se republiquen los resultados.
- **TRN-R22.** EL socio DEBERÁ ver en su perfil un historial de los torneos en los que participó y su posición.

## Requisitos no funcionales
- **TRN-NF1.** Inscripción y promoción desde la lista de espera DEBERÁN ser consistentes ante concurrencia: nunca más inscriptos confirmados que el cupo.

## Fuera de alcance
- Generación automática de llaves, rondas o emparejamientos.
- Torneos por equipos.
- Cobro de la inscripción desde la app.
- Rankings acumulados entre torneos (temporadas).

## Preguntas abiertas
- ¿Se penaliza a quien no se presenta? (ej. con 2 `NO_SHOW` en 90 días, no puede inscribirse por 30 días).
- ¿La inscripción debería poder pagarse con créditos en caja al hacer check-in? El flujo actual lo permite como un consumo normal, pero no queda vinculado al torneo.
- ¿Se quieren llaves visibles en la app en una fase 2? Condiciona el modelo de `tournament_match`.
