package mana.mobile.app

/** Ayuda para el módulo androidApp: arma la configuración con los valores del flavor. */
fun androidAppConfig(apiBaseUrl: String, appVersion: String): AppConfig =
    AppConfig(apiBaseUrl = apiBaseUrl, appVersion = appVersion, platform = Platform.ANDROID)
