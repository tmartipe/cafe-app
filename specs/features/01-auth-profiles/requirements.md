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
- **H7.** Como staff, quiero iniciar y cerrar sesión en el admin panel con mi email y contraseña.
- **H8.** Como dueño, quiero que exista una cuenta de administrador desde el primer despliegue, para poder entrar al admin sin tocar la base de datos.

## Criterios de aceptación

### Bienvenida
- **AUTH-R0.** CUANDO se abre la app sin sesión, LA app DEBERÁ mostrar una pantalla de bienvenida con el nombre "Maná App", una breve descripción de los beneficios y las opciones: "Continuar con Google", "Continuar con Apple" (solo en iOS, ver AUTH-R3), "Crear cuenta con email" e "Ya tengo cuenta", con el texto "Al continuar, aceptás los Términos y la Política de privacidad" y enlaces a ambos. Los botones de login social se muestran según `features` de `app-config`. CUANDO hay una sesión válida, LA app DEBERÁ ir directo al home.

### Registro e inicio de sesión
- **AUTH-R1.** CUANDO un usuario se registra con email, EL sistema DEBERÁ exigir email válido (máx. 254 caracteres, se normaliza a minúsculas), contraseña de 8 a 128 caracteres, nombre y aceptación de los términos y la política de privacidad **en su versión vigente**. EL sistema DEBERÁ guardar qué versión aceptó y cuándo. SI la versión enviada no es la vigente, ENTONCES DEBERÁ rechazar el registro (`AUTH_TERMS_OUTDATED`) para que la app muestre los términos actuales. Los términos declaran una **edad mínima de 13 años**. El teléfono **no** se pide en el registro (se puede cargar después en el perfil). SI el email ya está registrado, ENTONCES DEBERÁ responder `AUTH_EMAIL_TAKEN` *(decisión: se acepta revelar que el email existe a cambio de una mejor experiencia)*.
- **AUTH-R2.** CUANDO un usuario se registra con email, EL sistema DEBERÁ enviarle un **código de verificación de 6 dígitos**, válido por 30 minutos. El socio lo ingresa en la app. Cada código admite 5 intentos; pedir uno nuevo invalida el anterior y se permite como máximo un reenvío por minuto. MIENTRAS el email no esté verificado, el socio PODRÁ sumar puntos, pero NO PODRÁ canjear premios, cupones ni usar créditos.
- **AUTH-R3.** CUANDO un usuario inicia sesión con Google o Apple por primera vez, EL sistema DEBERÁ crear la cuenta con el email verificado del proveedor. SI ya existe una cuenta con ese email **verificado**, ENTONCES DEBERÁ vincular el proveedor a esa cuenta. SI ya existe una cuenta con ese email **sin verificar**, ENTONCES DEBERÁ vincular el proveedor, marcar el email como verificado, **borrar la contraseña** y revocar todas las sesiones previas de esa cuenta, porque nadie demostró ser dueño de ese email antes (protección contra el robo de cuenta por registro previo). Como el login social puede crear la cuenta, también exige la versión vigente de los términos, igual que AUTH-R1. *Fases:* Google se implementa primero; Apple se implementa cuando esté la cuenta de Apple Developer y es obligatorio antes de publicar en el App Store.
- **AUTH-R4.** DONDE el usuario use Sign in with Apple con "ocultar mi email", EL sistema DEBERÁ aceptar el email relay de Apple como email de la cuenta.
- **AUTH-R5.** CUANDO el login es exitoso (email, Google, Apple o registro), EL sistema DEBERÁ devolver un access token (15 min), un refresh token (30 días) y el `member_secret` del dispositivo. El refresh no vuelve a entregar el `member_secret`.
- **AUTH-R25.** Todo login y registro desde la app DEBERÁ informar el dispositivo: `installationId` (UUID aleatorio que la app genera al instalarse y guarda en el almacenamiento seguro), plataforma y, opcionalmente, modelo. CUANDO el mismo usuario inicia sesión desde un `installationId` que ya tiene una sesión activa, EL sistema DEBERÁ revocar esa sesión y su `member_secret` y crear una nueva. El `installationId` **no es una credencial**: nunca se usa para autenticar, no deriva de identificadores de hardware ni de publicidad, solo afecta a sesiones del mismo usuario y se borra con la cuenta.
- **AUTH-R6.** CUANDO se usa un refresh token válido, EL sistema DEBERÁ emitir un par nuevo e invalidar el anterior. SI se presenta un refresh token ya rotado, ENTONCES DEBERÁ revocar todas las sesiones de esa familia.
- **AUTH-R7.** SI hay 5 intentos de login fallidos en 1 minuto para el mismo email e IP, ENTONCES EL sistema DEBERÁ responder `429` durante 1 minuto.
- **AUTH-R8.** CUANDO el socio cierra sesión, EL sistema DEBERÁ revocar el refresh token y el `member_secret` de ese dispositivo y dar de baja su token de push. El cierre se identifica con el **refresh token**, no con el access token, para que funcione aunque el access token haya vencido (por ejemplo, al reintentar después de un cierre sin conexión). LA app DEBERÁ borrar los tokens y los datos locales del socio y volver a la pantalla de bienvenida.

### Recuperación de contraseña
- **AUTH-R9.** CUANDO el socio pide recuperar la contraseña, EL sistema DEBERÁ enviar un **código de 6 dígitos** de un solo uso, válido por 15 minutos y con 5 intentos. La respuesta DEBERÁ ser la misma exista o no el email, para no revelar qué emails están registrados. CUANDO el socio ingresa un código válido, EL sistema DEBERÁ permitirle definir una nueva contraseña dentro de los 10 minutos siguientes.
- **AUTH-R9b.** SI la cuenta existe pero no tiene contraseña (solo usa Google o Apple), ENTONCES EL sistema DEBERÁ enviarle un email que lo explique ("Tu cuenta usa Google para iniciar sesión") en lugar del código. La respuesta de la API es la misma que en AUTH-R9, y la app no se entera de cuál de los dos emails se envió.
- **AUTH-R10.** CUANDO se cambia la contraseña, EL sistema DEBERÁ revocar todas las sesiones excepto la actual. Si el cambio viene de la recuperación, revoca todas y el socio inicia sesión de nuevo.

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
- **AUTH-R18.** EL staff DEBERÁ poder buscar socios por nombre, email, teléfono o número de socio y ver un resumen: saldos, cupones activos y últimos movimientos. Buscar no abre una sesión de escaneo ni permite operar sobre la cuenta (PTS-R5c).
- **AUTH-R19.** EL staff `MANAGER` DEBERÁ poder desactivar una cuenta por abuso. Una cuenta desactivada no puede iniciar sesión ni operar con valor.
- **AUTH-R20.** CUANDO el backend arranca y no existe ninguna cuenta `ADMIN`, EL sistema DEBERÁ crear una con el email, la contraseña y el nombre definidos en `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` y `BOOTSTRAP_ADMIN_NAME` (por defecto "Administrador"), marcada con "debe cambiar la contraseña". Las cuentas de staff tienen nombre igual que los socios (`profile.first_name`), que el admin muestra junto al rol. SI ya existe un `ADMIN`, ENTONCES NO DEBERÁ hacer nada, aunque las variables estén definidas. SI no existe un `ADMIN` y faltan las variables, ENTONCES DEBERÁ registrar una advertencia y arrancar igual.
- **AUTH-R21.** CUANDO un usuario staff (`STAFF`, `MANAGER` o `ADMIN`) inicia sesión en el admin con email y contraseña, EL sistema DEBERÁ crear una sesión en el BFF y entregar al navegador solo una cookie httpOnly, `Secure` y `SameSite=Lax` con el ID de sesión. SI la cuenta tiene rol `CUSTOMER`, ENTONCES DEBERÁ rechazar el login con el mismo error que una credencial inválida.
- **AUTH-R22.** MIENTRAS la cuenta staff tenga "debe cambiar la contraseña", EL admin DEBERÁ mostrar únicamente la pantalla de cambio de contraseña. CUANDO la contraseña se cambia, EL sistema DEBERÁ devolver un par de tokens nuevo, para que la sesión actual deje de tener la restricción sin volver a iniciar sesión.
- **AUTH-R23.** EL BFF DEBERÁ exigir un token CSRF en toda request que modifique datos y renovar el access token del staff con el refresh token sin intervención del usuario. La sesión del staff DEBERÁ vencer tras **12 horas sin uso** y, en cualquier caso, a los **7 días** de iniciada (aplica tanto a la sesión del BFF como al refresh token del staff en el backend).
- **AUTH-R24.** CUANDO el staff cierra sesión en el admin, EL sistema DEBERÁ destruir la sesión del BFF, revocar el refresh token en el backend y borrar la cookie.
- **AUTH-R26.** La API admin (`/api/admin/v1`) DEBERÁ ser accesible **solo desde el BFF**: no se expone a internet (únicamente por red interna) y, además, toda request DEBERÁ incluir el header `X-BFF-Key` con un secreto compartido. SI falta o no coincide, ENTONCES EL sistema DEBERÁ responder `401` sin revelar el motivo.
- **AUTH-R27.** EL BFF DEBERÁ reenviar la IP real del navegador en `X-Forwarded-For`. EL backend DEBERÁ usar ese valor para el rate limiting y la auditoría (constitution P9) **solo** cuando la request trae un `X-BFF-Key` válido; en cualquier otro caso usa la IP de la conexión.

## Requisitos no funcionales
- **AUTH-NF1.** El flujo de registro con email hasta ver el QR de socio DEBERÁ completarse en 3 pantallas como máximo (sin contar el ingreso del código de verificación, que no es bloqueante).
- **AUTH-NF2.** Las contraseñas se guardan con Argon2id (o bcrypt con costo ≥ 12). Los códigos de verificación y recuperación se guardan hasheados.
- **AUTH-NF3.** Ningún log registra contraseñas, tokens, códigos ni `member_secret`.

## Fuera de alcance
- Login con número de teléfono / SMS (OTP).
- Cuentas familiares o compartidas.
- Recuperación de contraseña de staff por email: por ahora la resetea un `ADMIN` (se especifica junto con la gestión de usuarios staff).

## Decisiones tomadas
- **Teléfono**: opcional, fuera del registro. *(Antes: pregunta abierta.)*
- **Edad mínima**: 13 años, declarada en los términos. *(Antes: pregunta abierta.)*
- **Verificación y recuperación**: código de 6 dígitos en lugar de enlace, para no depender de un dominio ni de App Links / Universal Links.
- **Apple**: segunda fase, antes de publicar en iOS.
- **Registro con email existente**: responde `AUTH_EMAIL_TAKEN` (se acepta el riesgo menor de enumeración).
- **Acceso a la API admin**: solo desde el BFF, con red interna + `X-BFF-Key` (AUTH-R26).
- **Sesión del staff**: 12 h sin uso, 7 días como máximo (AUTH-R23).
