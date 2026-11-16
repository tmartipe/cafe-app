package mana.mobile.app

/** Ayuda para el módulo androidApp: arma la configuración con los valores del flavor. */
fun androidAppConfig(apiBaseUrl: String, appVersion: String, googleWebClientId: String = ""): AppConfig =
    AppConfig(
        apiBaseUrl = apiBaseUrl,
        appVersion = appVersion,
        platform = Platform.ANDROID,
        googleWebClientId = googleWebClientId.ifBlank { null },
    )
