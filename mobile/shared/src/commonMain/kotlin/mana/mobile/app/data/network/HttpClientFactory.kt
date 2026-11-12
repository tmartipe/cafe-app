package mana.mobile.app.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import mana.mobile.app.AppConfig

/**
 * JSON de la API: camelCase y tolerante a campos nuevos (constitution P6, cambios aditivos).
 * `encodeDefaults` va en `true` para que un campo obligatorio del contrato con valor por defecto
 * (por ejemplo un `false`) igual se envíe; los opcionales `null` se omiten (`explicitNulls = false`).
 */
val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/** Ruta base de la API mobile: las requests usan rutas relativas, por ejemplo `get("app-config")`. */
const val MOBILE_API_BASE_PATH = "api/mobile/v1/"

/**
 * Cliente HTTP base de la app. En producción el motor (OkHttp en Android, Darwin en iOS) se toma del
 * classpath de cada plataforma; los tests pasan un `MockEngine`. La autenticación con refresh se agrega
 * en SCRUM-38.
 */
fun createHttpClient(config: AppConfig, engine: HttpClientEngine? = null): HttpClient {
    val setup: HttpClientConfig<*>.() -> Unit = {
        expectSuccess = false
        install(ContentNegotiation) { json(ApiJson) }
        install(Logging) { level = LogLevel.INFO }
        defaultRequest {
            url(config.apiBaseUrl.trimEnd('/') + "/" + MOBILE_API_BASE_PATH)
            header("X-App-Version", config.appVersion)
            header("X-Platform", config.platform.headerValue)
            header(HttpHeaders.AcceptLanguage, "es-AR")
        }
    }
    return if (engine != null) HttpClient(engine, setup) else HttpClient(setup)
}
