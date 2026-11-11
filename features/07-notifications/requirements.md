# 07 · Notificaciones — Requisitos

## Contexto
Las notificaciones son el canal para que los socios vuelvan: promociones, eventos nuevos, torneos, puntos sumados, cupones por vencer. Hay dos tipos con reglas distintas:

- **Transaccionales**: consecuencia directa de algo que hizo o tiene el socio (sumó puntos, se confirmó su inscripción, se canceló un evento al que va). Activadas por defecto.
- **Marketing**: promociones y anuncios (campañas, nuevos eventos y torneos). **Opt-in**, con horario y frecuencia limitados.

Toda notificación queda además en una **bandeja dentro de la app**, para que no se pierda si el socio no tiene los permisos de push activados.

## Historias de usuario

- **H1.** Como socio, quiero recibir avisos de lo que pasa con mis puntos, créditos, cupones e inscripciones.
- **H2.** Como socio, quiero elegir qué promociones y anuncios recibo.
- **H3.** Como socio, quiero ver una bandeja con mis notificaciones, aunque haya rechazado el permiso de push.
- **H4.** Como socio, al tocar una notificación quiero ir directo a la pantalla correspondiente.
- **H5.** Como encargado, quiero enviar o programar una notificación de promoción a todos o a un segmento.
- **H6.** Como encargado, quiero saber cuántos la recibieron y cuántos la abrieron.

## Criterios de aceptación

### Dispositivos y permisos
- **NTF-R1.** CUANDO la app obtiene un token de FCM (al iniciar sesión o cuando el token rota), EL sistema DEBERÁ registrarlo asociado al socio y al dispositivo.
- **NTF-R2.** LA app NO DEBERÁ pedir el permiso de notificaciones en el primer arranque. DEBERÁ pedirlo después de un momento de valor (primera carga de puntos, primera confirmación a un evento o inscripción a un torneo), precedido de una pantalla propia que explique para qué se usan.
- **NTF-R3.** SI FCM informa que un token es inválido, ENTONCES EL sistema DEBERÁ darlo de baja.
- **NTF-R4.** CUANDO el socio cierra sesión o elimina la cuenta, EL sistema DEBERÁ dar de baja los tokens correspondientes.

### Preferencias
- **NTF-R5.** EL socio DEBERÁ poder activar o desactivar cada grupo de notificaciones:

  | Grupo | Tipo | Por defecto |
  |---|---|---|
  | Mis puntos y créditos | Transaccional | Activado |
  | Mis cupones | Transaccional | Activado |
  | Mis eventos y torneos (recordatorios, cambios, cancelaciones) | Transaccional | Activado |
  | Promociones | Marketing | Desactivado |
  | Nuevos eventos (por categoría) | Marketing | Desactivado |
  | Nuevos torneos | Marketing | Desactivado |

- **NTF-R6.** DURANTE el onboarding, LA app DEBERÁ ofrecer activar las notificaciones de marketing con un único switch, sin preseleccionar.
- **NTF-R7.** Las preferencias DEBERÁN aplicarse tanto al push como a la bandeja: si un grupo está desactivado, no se envía push, pero sí se guarda en la bandeja si es transaccional.

### Envío
- **NTF-R8.** EL sistema DEBERÁ generar notificaciones a partir de los eventos de dominio según la tabla de mapeo de `design.md`.
- **NTF-R9.** SI una notificación de marketing se generaría entre las 22:00 y las 09:00 (ART), ENTONCES EL sistema DEBERÁ postergarla hasta las 09:00. Las transaccionales se envían en el momento.
- **NTF-R10.** EL sistema NO DEBERÁ enviar más de 2 notificaciones push de marketing por socio por día. Las excedentes solo van a la bandeja.
- **NTF-R11.** Toda notificación DEBERÁ incluir un deep link a la pantalla relacionada (`cafeapp://…`).
- **NTF-R12.** SI el socio tiene varios dispositivos, ENTONCES EL sistema DEBERÁ enviar a todos.

### Bandeja (mobile)
- **NTF-R13.** EL socio DEBERÁ ver una bandeja con las notificaciones de los últimos 90 días, de la más nueva a la más vieja, con indicador de no leídas.
- **NTF-R14.** EL socio DEBERÁ poder marcar una o todas como leídas. Abrir una notificación desde el push o la bandeja la marca como leída.
- **NTF-R15.** EL home DEBERÁ mostrar la cantidad de no leídas en el ícono de la campana.

### Campañas (admin)
- **NTF-R16.** EL `MANAGER` DEBERÁ poder crear una campaña con: título (máx. 50 caracteres), cuerpo (máx. 150), imagen opcional, destino (deep link a un evento, torneo, cupón, premio o pantalla) y audiencia.
- **NTF-R17.** La audiencia DEBERÁ poder ser: todos los socios con "Promociones" activado, o un segmento con los mismos filtros que los cupones (CPN-R4). Antes de enviar, EL sistema DEBERÁ mostrar la cantidad de destinatarios.
- **NTF-R18.** EL `MANAGER` DEBERÁ poder enviar una campaña al instante o programarla, y cancelar una campaña programada antes de su envío.
- **NTF-R19.** EL `MANAGER` DEBERÁ poder enviarse una prueba a su propio dispositivo de prueba antes de publicar.
- **NTF-R20.** EL `MANAGER` DEBERÁ ver por campaña: destinatarios, enviadas, fallidas y abiertas.

## Requisitos no funcionales
- **NTF-NF1.** Una notificación transaccional DEBERÁ llegar a FCM en menos de 10 segundos desde el evento de dominio (p95).
- **NTF-NF2.** Una campaña a 10.000 socios DEBERÁ completarse en menos de 5 minutos.
- **NTF-NF3.** Un fallo de FCM NO DEBERÁ afectar la operación de origen (sumar puntos, inscribirse): el envío es asincrónico y con reintentos.

## Fuera de alcance
- Email marketing y SMS (solo emails transaccionales de cuenta, cubiertos en 01).
- Notificaciones por geolocalización ("estás cerca de la cafetería").
- Pruebas A/B de mensajes.

## Preguntas abiertas
- ¿Los recordatorios de eventos deberían poder desactivarse por separado de los cambios y cancelaciones?
- ¿Hace falta soporte para enviar en otro idioma? Hoy todo es es-AR.
