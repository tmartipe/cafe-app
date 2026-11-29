# Login con Google en desarrollo (SCRUM-46)

Guía para crear los OAuth clients de Google que usa "Continuar con Google" en el entorno de desarrollo.
Ningún valor de esta guía es secreto: los client IDs viajan dentro de la app. **No hace falta Firebase** para
el login con Google; Firebase se suma con las notificaciones push.

## 1. Proyecto y pantalla de consentimiento

1. Entrá a <https://console.cloud.google.com/> y creá un proyecto, por ejemplo `mana-app-dev`.
2. **APIs y servicios → Pantalla de consentimiento de OAuth** (en la consola nueva: **Google Auth Platform → Branding**):
   - Tipo de usuario: **Externo**.
   - Nombre de la app: `Maná App`, email de asistencia y email del desarrollador: el tuyo.
   - Permisos (scopes): no agregues ninguno. Alcanzan `openid`, `email` y `profile`, que vienen por defecto.
3. **Público / Audience**: dejá la app en modo **Testing** y agregá tu cuenta de Google (y las de quienes prueben)
   como **usuarios de prueba**. En Testing solo esas cuentas pueden iniciar sesión.

## 2. Client ID Web (el que valida el backend)

**APIs y servicios → Credenciales → Crear credenciales → ID de cliente de OAuth**:

- Tipo: **Aplicación web**. Nombre: `Maná App (web, dev)`.
- No hace falta cargar orígenes ni URIs de redireccionamiento.
- Copiá el **ID de cliente** (termina en `.apps.googleusercontent.com`). El secreto del cliente **no se usa**.

## 3. Client ID Android (habilita el selector de cuentas en el emulador o celular)

Primero sacá el **SHA-1 del keystore de debug**. Desde `E:\Mana\Repos\cafe-app\mobile`:

```powershell
.\gradlew.bat :androidApp:signingReport
```

Buscá la variante `devDebug` y copiá el valor `SHA1`. También sirve:

```powershell
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

Después, **Crear credenciales → ID de cliente de OAuth**:

- Tipo: **Android**. Nombre: `Maná App (android, dev)`.
- Nombre del paquete: `mana.mobile.app.dev`.
- Huella digital SHA-1: la del paso anterior.

Este client ID **no se configura en ningún lado**: Google lo usa para reconocer la app por paquete + SHA-1. Cada PC
tiene su propio keystore de debug, así que si probás desde otra máquina agregá su SHA-1 (podés crear otro client
Android con el mismo paquete).

## 4. Dónde cargar el client ID Web

| Dónde | Valor |
|---|---|
| Backend local: `mana.auth.google.client-ids` en `application-local.yml` (ya cargado; `GOOGLE_OAUTH_CLIENT_IDS` lo pisa) | el client ID **Web** (más adelante, separado por coma, el de iOS) |
| App Android: `mobile/local.properties` | `google.webClientId=<client ID Web>` |

Para usar otro proyecto de Google sin tocar el archivo, en PowerShell antes de `bootRun`:

```powershell
$env:GOOGLE_OAUTH_CLIENT_IDS="123-abc.apps.googleusercontent.com"
```

`local.properties` está en `.gitignore`. Después de editarlo, sincronizá Gradle y volvé a correr `devDebug`.
Sin `google.webClientId`, la app oculta "Continuar con Google".

## 5. Probar

1. Docker y el backend corriendo con el perfil `local`.
2. En el emulador, **iniciá sesión con una cuenta de Google** en Ajustes del sistema (tiene que ser un usuario de
   prueba). El emulador tiene que tener **Google Play** (imagen "Google Play", no "Google APIs").
3. En la app: **Continuar con Google** → elegí la cuenta → entrás al home con el email ya verificado.

### En un celular

1. Activá la **depuración USB** (Opciones de desarrollador) y conectalo por cable.
2. `adb reverse tcp:8080 tcp:8080` (se pierde al desconectar el cable).
3. En `mobile/local.properties`: `api.baseUrl=http://localhost:8080`; sincronizá Gradle y corré `devDebug` en el celular.
4. El celular tiene que tener la cuenta de Google, que tiene que estar en los usuarios de prueba. El SHA-1 es el de la PC
   que compila, así que el client Android ya sirve.

## Problemas comunes

| Síntoma | Causa probable |
|---|---|
| "No encontramos cuentas de Google…" | El emulador no tiene una cuenta de Google o no tiene Google Play. |
| El selector se cierra solo o falla con `[28444] Developer console is not set up correctly` | El SHA-1 o el paquete del client Android no coinciden con la app (`mana.mobile.app.dev`). |
| "No pudimos validar tu cuenta de Google" | `GOOGLE_OAUTH_CLIENT_IDS` del backend no tiene el mismo client ID Web que `google.webClientId`. |
| La cuenta no aparece o da acceso denegado | La app está en Testing y esa cuenta no está en los usuarios de prueba. |

## iOS (SCRUM-49, pendiente)

Necesita un client ID **iOS** (bundle `mana.mobile.app.dev`), el SDK de Google Sign-In en Xcode y una Mac para
probar. Mientras tanto, la app iOS no muestra el botón de Google.
