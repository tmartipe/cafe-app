# Mobile · Maná App

Kotlin Multiplatform + Compose Multiplatform 1.12 · Kotlin 2.4 · AGP 9.3 · Gradle 9.5.

## Estructura

Con AGP 9 el plugin de aplicación Android ya no puede ir en un módulo multiplataforma, así que se usa la estructura por defecto actual de JetBrains:

```
mobile/
├── shared/       # KMP: domain, data, presentation y ui (Compose) compartidos
├── androidApp/   # Entrada Android: Application, MainActivity, flavors dev/prod
└── iosApp/       # Proyecto Xcode (generado con XcodeGen desde project.yml)
```

Paquete raíz: `mana.mobile.app` · applicationId / bundle ID `mana.mobile.app` (dev: `mana.mobile.app.dev`).

## Correr en Android

1. Abrir la carpeta `mobile/` en Android Studio (versión con soporte para AGP 9.3) y esperar el sync.
2. Elegir la variante **devDebug** y correr `androidApp` en un emulador con Google Play.
3. La app apunta a `http://10.0.2.2:8080` (el backend local). En un celular por USB:
   `adb reverse tcp:8080 tcp:8080` y cambiar `API_BASE_URL` del flavor `dev` a `http://localhost:8080`.

Desde la terminal:
```powershell
.\gradlew.bat :androidApp:assembleDevDebug
.\gradlew.bat :shared:allTests
```

## Correr en iOS (Mac)

```bash
brew install xcodegen
cd mobile/iosApp && xcodegen generate && open iosApp.xcodeproj
```
La configuración Debug usa el bundle ID `mana.mobile.app.dev` y `http://localhost:8080`.

## Pendiente (tickets siguientes)
- Room KMP: se agrega con KSP en la primera feature que persista datos.
- Plugin de Google Services y `google-services.json`: SCRUM-46 / SCRUM-48 (va en `androidApp/src/dev/`).
- Íconos de la app: hoy usa el ícono por defecto de Android.
