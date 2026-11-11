package mana.mobile.app.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import mana.mobile.app.AppConfig

/** JSON de la API: camelCase, tolerante a campos nuevos (constitution P6, cambios aditivos). */
val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/**
 * Cliente HTTP base de la app. El motor (OkHttp en Android, Darwin en iOS) se toma del classpath
 * de cada plataforma. La autenticación con refresh se agrega en SCRUM-38.
 */
fun createHttpClient(config: AppConfig): HttpClient = HttpClient {
    expectSuccess = false
    install(ContentNegotiation) { json(ApiJson) }
    install(Logging) { level = LogLevel.INFO }
    defaultRequest {
        url(config.apiBaseUrl)
        header("X-App-Version", config.appVersion)
        header("X-Platform", config.platform.headerValue)
        header(HttpHeaders.AcceptLanguage, "es-AR")
    }
}
