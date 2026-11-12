package mana.mobile.app.data.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import mana.mobile.app.AppConfig
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.data.session.SessionTokens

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
 * Cliente HTTP público (sin token): `app-config`, refresh, login y registro. En producción el motor
 * (OkHttp en Android, Darwin en iOS) se toma del classpath de cada plataforma; los tests pasan un `MockEngine`.
 */
fun createHttpClient(
    config: AppConfig,
    engine: HttpClientEngine? = null,
    extra: HttpClientConfig<*>.() -> Unit = {},
): HttpClient {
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
        extra()
    }
    return if (engine != null) HttpClient(engine, setup) else HttpClient(setup)
}

/**
 * Cliente para los endpoints que exigen bearer. Envía el access token guardado y, ante un `401`, lo renueva
 * con [SessionRepository.refresh] y reintenta el request una vez (AUTH-R6). Si el backend rechaza el
 * refresh, la sesión se cierra y la navegación vuelve a la bienvenida.
 */
fun createAuthenticatedHttpClient(
    config: AppConfig,
    session: SessionRepository,
    engine: HttpClientEngine? = null,
): HttpClient = createHttpClient(config, engine) {
    install(Auth) {
        bearer {
            loadTokens { session.currentTokens()?.toBearer() }
            refreshTokens { session.refresh(oldTokens?.refreshToken)?.toBearer() }
            sendWithoutRequest { true }
        }
    }
}

private fun SessionTokens.toBearer() = BearerTokens(accessToken, refreshToken)
