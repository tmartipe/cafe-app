# 01 · Autenticación y perfiles — Requisitos

## Contexto
Toda la app gira alrededor de la identidad del socio: puntos, créditos, cupones e inscripciones se asocian a una cuenta. El registro tiene que ser rápido, porque muchos clientes se van a registrar parados frente a la caja.

## Historias de usuario

- **H1.** Como cliente, quiero registrarme con email o con mi cuenta de Google/Apple, para empezar a sumar puntos en menos de un minuto.
- **H2.** Como socio, quiero mantener la sesión iniciada, para no tener que loguearme cada vez que abro la app.
- **H3.** Como socio, quiero completar y editar mi perfil (nombre, foto, cumpleaños, teléfono), para recibir beneficios personalizados.
- **H4.** Como socio, quiero recuperar mi contraseña si la olvido.
- **H5.** Como socio, quiero eliminar mi cuenta y mis datos desde la app.
- **H6.** Como staff, quiero buscar a un socio por nombre, email o código, para ayudarlo si no puede mostrar su QR.

## Criterios de aceptación

### Registro e inicio de sesión
- **AUTH-R1.** CUANDO un usuario se registra con email, EL sistema DEBERÁ exigir email válido, contraseña de al menos 8 caracteres, nombre y aceptación de términos y política de privacidad.
- **AUTH-R2.** CUANDO un usuario se registra con email, EL sistema DEBERÁ enviar un email de verificación. MIENTRAS el email no esté verificado, el socio PODRÁ sumar puntos, pero NO PODRÁ canjear premios, cupones ni usar créditos.
- **AUTH-R3.** CUANDO un usuario inicia sesión con Google o Apple por primera vez, EL sistema DEBERÁ crear la cuenta con el email verificado del proveedor. SI ya existe una cuenta con ese email verificado, ENTONCES DEBERÁ vincular el proveedor a esa cuenta.
- **AUTH-R4.** DONDE el usuario use Sign in with Apple con "ocultar mi email", EL sistema DEBERÁ aceptar el email relay de Apple como email de la cuenta.
- **AUTH-R5.** CUANDO el login es exitoso, EL sistema DEBERÁ devolver un access token (15 min), un refresh token (30 días) y el `member_secret` del dispositivo.
- **AUTH-R6.** CUANDO se usa un refresh token válido, EL sistema DEBERÁ emitir un par nuevo e invalidar el anterior. SI se presenta un refresh token ya rotado, ENTONCES DEBERÁ revocar todas las sesiones de esa familia.
- **AUTH-R7.** SI hay 5 intentos de login fallidos en 1 minuto para el mismo email e IP, ENTONCES EL sistema DEBERÁ responder `429` durante 1 minuto.
- **AUTH-R8.** CUANDO el socio cierra sesión, EL sistema DEBERÁ revocar el refresh token y el `member_secret` de ese dispositivo y dar de baja su token de push.

### Recuperación de contraseña
- **AUTH-R9.** CUANDO el socio pide recuperar la contraseña, EL sistema DEBERÁ enviar un enlace de un solo uso válido por 30 minutos. La respuesta DEBERÁ ser la misma exista o no el email, para no revelar qué emails están registrados.
- **AUTH-R10.** CUANDO se cambia la contraseña, EL sistema DEBERÁ revocar todas las sesiones excepto la actual.

### Perfil
- **AUTH-R11.** EL socio DEBERÁ poder ver y editar: nombre, apellido, foto de perfil, teléfono (opcional), fecha de nacimiento (opcional) y bebida favorita (opcional).
- **AUTH-R12.** La fecha de nacimiento DEBERÁ poder cargarse **una sola vez** desde la app. Después solo puede cambiarla el staff `MANAGER`, para evitar el abuso del cupón de cumpleaños.
- **AUTH-R13.** CUANDO el socio sube una foto, EL sistema DEBERÁ aceptar JPEG, PNG o HEIC de hasta 5 MB y guardarla redimensionada a 512×512.
- **AUTH-R14.** EL perfil DEBERÁ mostrar el número de socio y la fecha de alta ("Socio desde…").

### Eliminación de cuenta
- **AUTH-R15.** CUANDO el socio pide eliminar su cuenta, EL sistema DEBERÁ pedir confirmación explícita y avisar que perderá sus puntos, cupones y créditos.
- **AUTH-R16.** SI el socio tiene créditos con saldo mayor a cero, ENTONCES EL sistema DEBERÁ bloquear la eliminación desde la app y pedirle que los use o que se acerque a caja.
- **AUTH-R17.** CUANDO se confirma la eliminación, EL sistema DEBERÁ revocar todas las sesiones de inmediato, anonimizar los datos personales y conservar solo los registros de ledger anonimizados necesarios para auditoría contable.

### Staff
- **AUTH-R18.** EL staff DEBERÁ poder buscar socios por nombre, email, teléfono o número de socio y ver un resumen: saldos, cupones activos y últimos movimientos.
- **AUTH-R19.** EL staff `MANAGER` DEBERÁ poder desactivar una cuenta por abuso. Una cuenta desactivada no puede iniciar sesión ni operar con valor.

## Requisitos no funcionales
- **AUTH-NF1.** El flujo de registro con email hasta ver el QR de socio DEBERÁ completarse en 3 pantallas como máximo.
- **AUTH-NF2.** Las contraseñas se guardan con Argon2id (o bcrypt con costo ≥ 12).
- **AUTH-NF3.** Ningún log registra contraseñas, tokens ni `member_secret`.

## Fuera de alcance
- Login con número de teléfono / SMS (OTP).
- Cuentas familiares o compartidas.

## Preguntas abiertas
- ¿Se pide teléfono como obligatorio? Sería útil para identificar al socio en caja, pero agrega fricción al registro.
- ¿Hay una edad mínima para registrarse? Si se permiten menores de 13, la política de privacidad y los términos deben contemplarlo.
