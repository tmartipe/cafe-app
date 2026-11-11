package mana.mobile.app

/**
 * Configuración que inyecta cada plataforma al iniciar (URL base por flavor, versión, plataforma).
 * Reemplaza a BuildConfig, que no existe en módulos KMP.
 */
data class AppConfig(
    val apiBaseUrl: String,
    val appVersion: String,
    val platform: Platform,
) {
    init {
        require(apiBaseUrl.startsWith("http://") || apiBaseUrl.startsWith("https://")) {
            "apiBaseUrl debe ser una URL http(s): $apiBaseUrl"
        }
        require(appVersion.isNotBlank()) { "appVersion no puede estar vacío" }
    }
}

/** Valor del header X-Platform (architecture.md §5). */
enum class Platform(val headerValue: String) {
    ANDROID("android"),
    IOS("ios"),
}
