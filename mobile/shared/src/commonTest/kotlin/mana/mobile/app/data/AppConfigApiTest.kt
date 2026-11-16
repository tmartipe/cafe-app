package mana.mobile.app.data

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import mana.mobile.app.AppConfig
import mana.mobile.app.Platform
import mana.mobile.app.data.network.createHttpClient
import mana.mobile.app.data.remote.AppConfigApi

class AppConfigApiTest {

    private val config = AppConfig("http://10.0.2.2:8080", "0.1.0-dev", Platform.ANDROID)

    // Ejemplo del contrato (openapi-mobile.yaml → getAppConfig) más un flag que la app no conoce.
    private val body = """
        {"minSupportedVersion":"0.1.0","latestVersion":"0.3.0",
         "storeUrl":"https://play.google.com/store/apps/details?id=mana.mobile.app",
         "terms":{"version":"2026-11","termsUrl":"https://mana.example/terminos","privacyUrl":"https://mana.example/privacidad"},
         "features":{"googleSignIn":true,"appleSignIn":false,"flagNuevo":true}}
    """.trimIndent()

    @Test
    fun callsAppConfigWithClientHeadersAndParsesTheContract() = runTest {
        var requestedUrl = ""
        var headers = mapOf<String, String?>()
        val engine = MockEngine { request ->
            requestedUrl = request.url.toString()
            headers = mapOf(
                "X-App-Version" to request.headers["X-App-Version"],
                "X-Platform" to request.headers["X-Platform"],
            )
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }

        val result = AppConfigApi(createHttpClient(config, engine)).fetch()

        assertEquals("http://10.0.2.2:8080/api/mobile/v1/app-config", requestedUrl)
        assertEquals("0.1.0-dev", headers["X-App-Version"])
        assertEquals("android", headers["X-Platform"])
        val dto = result.getOrThrow()
        assertEquals("0.1.0", dto.minSupportedVersion)
        assertEquals(true, dto.features.googleSignIn)
        assertEquals("2026-11", dto.terms.version)
    }

    @Test
    fun errorResponsesBecomeFailures() = runTest {
        val engine = MockEngine {
            respond(
                """{"type":"about:blank","title":"Hay datos inválidos","status":400,"code":"VALIDATION_FAILED"}""",
                HttpStatusCode.BadRequest,
                headersOf(HttpHeaders.ContentType, "application/problem+json"),
            )
        }

        val result = AppConfigApi(createHttpClient(config, engine)).fetch()

        assertTrue(result.isFailure)
    }
}
