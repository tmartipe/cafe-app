package mana.mobile.app.data.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mana.mobile.app.AppConfig
import mana.mobile.app.Platform
import mana.mobile.app.data.local.InstallationIdProvider
import mana.mobile.app.data.local.SessionStore
import mana.mobile.app.data.network.createAuthenticatedHttpClient
import mana.mobile.app.data.network.createHttpClient
import mana.mobile.app.data.remote.AccountApi
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.remote.ForgotPasswordResult
import mana.mobile.app.data.remote.ResetCodeResult
import mana.mobile.app.data.remote.ResetPasswordResult
import mana.mobile.app.data.remote.LoginResult
import mana.mobile.app.data.remote.RegisterResult
import mana.mobile.app.data.remote.ResendCodeResult
import mana.mobile.app.data.remote.VerifyEmailResult
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.data.session.SessionState
import mana.mobile.app.domain.RegisterForm
import mana.mobile.app.support.InMemorySecureStore

/** SCRUM-42/43: registro y verificación del email contra un backend falso. */
class AuthRepositoryTest {

    private val config = AppConfig("http://10.0.2.2:8080", "0.1.0", Platform.ANDROID)
    private val form = RegisterForm(" Ana ", " ana@example.com ", "una-contraseña", acceptedTerms = true)
    private val sessionJson = """
        {"tokens":{"accessToken":"access-1","refreshToken":"rt_1","tokenType":"Bearer","expiresIn":900},
         "memberSecret":"SECRET","isNewAccount":true,
         "user":{"id":"0193","memberNumber":10234,"firstName":"Ana","emailVerified":false}}
    """.trimIndent()

    private class Setup(
        val repository: AuthRepository,
        val session: SessionRepository,
        val store: SessionStore,
        val requests: MutableList<HttpRequestData>,
    )

    private fun setUp(handler: (HttpRequestData) -> Triple<String, HttpStatusCode, Map<String, String>>): Setup {
        val requests = mutableListOf<HttpRequestData>()
        fun engine() = MockEngine { request ->
            requests += request
            val (body, status, headers) = handler(request)
            respond(body, status, headersOf(*headers.map { it.key to listOf(it.value) }.toTypedArray()))
        }
        val secure = InMemorySecureStore()
        val store = SessionStore(secure)
        val session = SessionRepository(store, AuthApi(createHttpClient(config, engine())))
        val repository = AuthRepository(
            authApi = AuthApi(createHttpClient(config, engine())),
            accountApi = AccountApi(createAuthenticatedHttpClient(config, session, engine())),
            session = session,
            installationId = InstallationIdProvider(secure),
            appConfig = config,
            model = { "Pixel 8" },
        )
        return Setup(repository, session, store, requests)
    }

    private fun ok(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        Triple(body, status, mapOf(HttpHeaders.ContentType to "application/json"))

    private fun problem(code: String, status: HttpStatusCode, extra: Map<String, String> = emptyMap(), errors: String = "[]") =
        Triple(
            """{"title":"x","status":${status.value},"code":"$code","errors":$errors}""",
            status,
            mapOf(HttpHeaders.ContentType to "application/problem+json") + extra,
        )

    @Test
    fun registerSendsTheContractBodyAndStartsTheSession() = runTest {
        val setup = setUp { ok(sessionJson, HttpStatusCode.Created) }

        val result = setup.repository.register(form, termsVersion = "2026-11")

        assertIs<RegisterResult.Success>(result)
        val body = Json.parseToJsonElement(setup.requests.single().body.toByteArray().decodeToString()).jsonObject
        assertEquals("ana@example.com", body["email"]?.jsonPrimitive?.content, "sin espacios")
        assertEquals("Ana", body["firstName"]?.jsonPrimitive?.content)
        assertEquals("2026-11", body["acceptedTermsVersion"]?.jsonPrimitive?.content)
        val device = body["device"]!!.jsonObject
        assertEquals("android", device["platform"]?.jsonPrimitive?.content)
        assertEquals("Pixel 8", device["model"]?.jsonPrimitive?.content)
        assertTrue(device["installationId"]!!.jsonPrimitive.content.length == 36)

        val state = setup.session.state.value
        assertIs<SessionState.LoggedIn>(state)
        assertTrue(state.promptEmailVerification, "recién registrado: primero el código")
        assertEquals("SECRET", setup.store.load()?.memberSecret)
    }

    @Test
    fun registerErrorsAreMapped() = runTest {
        suspend fun registerWith(response: Triple<String, HttpStatusCode, Map<String, String>>) =
            setUp { response }.repository.register(form, "2026-11")

        assertEquals(RegisterResult.EmailTaken, registerWith(problem("AUTH_EMAIL_TAKEN", HttpStatusCode.Conflict)))
        assertEquals(RegisterResult.TermsOutdated, registerWith(problem("AUTH_TERMS_OUTDATED", HttpStatusCode.UnprocessableEntity)))
        assertEquals(
            RegisterResult.Invalid(setOf("email")),
            registerWith(
                problem("VALIDATION_FAILED", HttpStatusCode.BadRequest, errors = """[{"field":"email","code":"Email","message":"x"}]"""),
            ),
        )
        assertEquals(RegisterResult.Failed, registerWith(Triple("", HttpStatusCode.InternalServerError, emptyMap())))
    }

    @Test
    fun registerWithoutConnectionFails() = runTest {
        val setup = setUp { throw IllegalStateException("sin red") }

        assertEquals(RegisterResult.Failed, setup.repository.register(form, "2026-11"))
        assertEquals(SessionState.Unknown, setup.session.state.value)
    }

    @Test
    fun verifyingTheEmailUpdatesTheLocalSession() = runTest {
        val setup = setUp { request ->
            if (request.url.encodedPath.endsWith("/auth/register")) ok(sessionJson, HttpStatusCode.Created)
            else Triple("", HttpStatusCode.NoContent, emptyMap())
        }
        setup.repository.register(form, "2026-11")

        val result = setup.repository.verifyEmail("482913")

        assertEquals(VerifyEmailResult.Verified, result)
        assertEquals("Bearer access-1", setup.requests.last().headers[HttpHeaders.Authorization])
        assertEquals(true, setup.store.load()?.user?.emailVerified)
        val state = setup.session.state.value
        assertIs<SessionState.LoggedIn>(state)
        assertEquals(false, state.promptEmailVerification)
    }

    @Test
    fun verifyAndResendErrorsAreMapped() = runTest {
        suspend fun verifyWith(response: Triple<String, HttpStatusCode, Map<String, String>>): VerifyEmailResult {
            val setup = setUp { request ->
                if (request.url.encodedPath.endsWith("/auth/register")) ok(sessionJson, HttpStatusCode.Created) else response
            }
            setup.repository.register(form, "2026-11")
            return setup.repository.verifyEmail("000000")
        }

        assertEquals(VerifyEmailResult.WrongCode, verifyWith(problem("AUTH_CODE_INVALID", HttpStatusCode.UnprocessableEntity)))
        assertEquals(VerifyEmailResult.NeedsNewCode, verifyWith(problem("AUTH_CODE_EXPIRED", HttpStatusCode.UnprocessableEntity)))
        assertEquals(
            VerifyEmailResult.NeedsNewCode,
            verifyWith(problem("AUTH_CODE_ATTEMPTS_EXCEEDED", HttpStatusCode.UnprocessableEntity)),
        )
        assertEquals(VerifyEmailResult.AlreadyVerified, verifyWith(problem("AUTH_EMAIL_ALREADY_VERIFIED", HttpStatusCode.Conflict)))

        val tooSoon = setUp { request ->
            if (request.url.encodedPath.endsWith("/auth/register")) {
                ok(sessionJson, HttpStatusCode.Created)
            } else {
                problem("RATE_LIMITED", HttpStatusCode.TooManyRequests, mapOf(HttpHeaders.RetryAfter to "42"))
            }
        }
        tooSoon.repository.register(form, "2026-11")
        assertEquals(ResendCodeResult.TooSoon(42), tooSoon.repository.resendVerificationCode())
    }

    // ---------------------------------------------------------------- Google (SCRUM-48)

    private class FakeGoogle(private val result: GoogleCredentialResult) : GoogleSignIn {
        var nonce: String? = null
        override val isAvailable = true

        override suspend fun requestIdToken(nonce: String): GoogleCredentialResult {
            this.nonce = nonce
            return result
        }
    }

    @Test
    fun googleSendsTheIdTokenWithTheSameNonceAndStartsTheSession() = runTest {
        val google = FakeGoogle(GoogleCredentialResult.Success("google-id-token"))
        val verifiedSession = sessionJson.replace("\"emailVerified\":false", "\"emailVerified\":true")
        val setup = setUp { ok(verifiedSession) }

        val outcome = setup.repository.signInWithGoogle(google, "2026-11")

        assertEquals(GoogleLoginOutcome.SUCCESS, outcome)
        val request = setup.requests.single()
        assertTrue(request.url.encodedPath.endsWith("/auth/oauth/google"))
        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
        assertEquals("google-id-token", body["idToken"]?.jsonPrimitive?.content)
        assertEquals(google.nonce, body["nonce"]?.jsonPrimitive?.content)
        assertTrue(google.nonce!!.length in 16..128, "el contrato pide entre 16 y 128 caracteres")
        assertEquals("2026-11", body["acceptedTermsVersion"]?.jsonPrimitive?.content)
        val state = setup.session.state.value
        assertIs<SessionState.LoggedIn>(state)
        assertEquals(false, state.promptEmailVerification, "Google ya trae el email verificado")
    }

    @Test
    fun cancellingGoogleDoesNotCallTheBackend() = runTest {
        val setup = setUp { ok(sessionJson) }

        assertEquals(GoogleLoginOutcome.CANCELLED, setup.repository.signInWithGoogle(FakeGoogle(GoogleCredentialResult.Cancelled), "2026-11"))
        assertEquals(GoogleLoginOutcome.NO_ACCOUNTS, setup.repository.signInWithGoogle(FakeGoogle(GoogleCredentialResult.NoAccounts), "2026-11"))
        assertTrue(setup.requests.isEmpty())
    }

    @Test
    fun googleBackendErrorsAreMapped() = runTest {
        suspend fun loginWith(response: Triple<String, HttpStatusCode, Map<String, String>>) =
            setUp { response }.repository.signInWithGoogle(FakeGoogle(GoogleCredentialResult.Success("t")), "2026-11")

        assertEquals(GoogleLoginOutcome.REJECTED, loginWith(problem("AUTH_OAUTH_TOKEN_INVALID", HttpStatusCode.Unauthorized)))
        assertEquals(GoogleLoginOutcome.TERMS_OUTDATED, loginWith(problem("AUTH_TERMS_OUTDATED", HttpStatusCode.UnprocessableEntity)))
        assertEquals(GoogleLoginOutcome.ACCOUNT_DISABLED, loginWith(problem("AUTH_ACCOUNT_DISABLED", HttpStatusCode.Forbidden)))
        assertEquals(GoogleLoginOutcome.FAILED, loginWith(Triple("", HttpStatusCode.BadGateway, emptyMap())))
    }

    @Test
    fun loginSendsTheContractBodyAndStartsTheSessionWithoutPromptingForTheCode() = runTest {
        val setup = setUp { ok(sessionJson.replace("\"isNewAccount\":true", "\"isNewAccount\":false")) }

        val result = setup.repository.login(" ana@example.com ", "una-contraseña")

        assertIs<LoginResult.Success>(result)
        val request = setup.requests.single()
        assertTrue(request.url.encodedPath.endsWith("/auth/login"))
        val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
        assertEquals("ana@example.com", body["email"]?.jsonPrimitive?.content, "sin espacios")
        assertEquals("una-contraseña", body["password"]?.jsonPrimitive?.content)
        assertEquals("android", body["device"]!!.jsonObject["platform"]?.jsonPrimitive?.content)

        val state = setup.session.state.value
        assertIs<SessionState.LoggedIn>(state)
        assertTrue(!state.promptEmailVerification, "cuenta existente: va al home (con el banner si falta verificar)")
        assertEquals("SECRET", setup.store.load()?.memberSecret)
    }

    @Test
    fun loginErrorsAreMappedAndDoNotStartASession() = runTest {
        suspend fun loginWith(response: Triple<String, HttpStatusCode, Map<String, String>>): Pair<LoginResult, SessionState> {
            val setup = setUp { response }
            return setup.repository.login("ana@example.com", "x") to setup.session.state.value
        }

        val cases = listOf(
            problem("AUTH_INVALID_CREDENTIALS", HttpStatusCode.Unauthorized) to LoginResult.InvalidCredentials,
            problem("RATE_LIMITED", HttpStatusCode.TooManyRequests, mapOf(HttpHeaders.RetryAfter to "60")) to LoginResult.RateLimited,
            problem("AUTH_ACCOUNT_DISABLED", HttpStatusCode.Forbidden) to LoginResult.AccountDisabled,
            Triple("", HttpStatusCode.InternalServerError, emptyMap<String, String>()) to LoginResult.Failed,
        )
        for ((response, expected) in cases) {
            val (result, state) = loginWith(response)
            assertEquals(expected, result)
            assertEquals(SessionState.Unknown, state)
        }
    }

    @Test
    fun passwordResetHappyPathDoesNotStartASession() = runTest {
        val setup = setUp { request ->
            when {
                request.url.encodedPath.endsWith("/password/forgot") -> Triple("", HttpStatusCode.Accepted, emptyMap())
                request.url.encodedPath.endsWith("/password/reset/verify") -> ok("""{"resetToken":"rt-reset","expiresIn":600}""")
                else -> Triple("", HttpStatusCode.NoContent, emptyMap())
            }
        }

        assertEquals(ForgotPasswordResult.Sent, setup.repository.forgotPassword(" ana@example.com "))
        assertEquals(ResetCodeResult.Success("rt-reset"), setup.repository.verifyResetCode("ana@example.com", "123456"))
        assertEquals(ResetPasswordResult.Done, setup.repository.resetPassword("rt-reset", "una-contraseña-nueva"))

        val forgot = Json.parseToJsonElement(setup.requests[0].body.toByteArray().decodeToString()).jsonObject
        assertEquals("ana@example.com", forgot["email"]?.jsonPrimitive?.content, "sin espacios")
        val reset = Json.parseToJsonElement(setup.requests[2].body.toByteArray().decodeToString()).jsonObject
        assertEquals("rt-reset", reset["resetToken"]?.jsonPrimitive?.content)
        assertEquals(SessionState.Unknown, setup.session.state.value, "después del cambio hay que iniciar sesión")
    }

    @Test
    fun passwordResetErrorsAreMapped() = runTest {
        fun api(response: Triple<String, HttpStatusCode, Map<String, String>>) = setUp { response }.repository

        assertEquals(ForgotPasswordResult.RateLimited, api(problem("RATE_LIMITED", HttpStatusCode.TooManyRequests)).forgotPassword("a@b.co"))
        assertEquals(ForgotPasswordResult.Failed, api(Triple("", HttpStatusCode.BadGateway, emptyMap())).forgotPassword("a@b.co"))
        assertEquals(
            ResetCodeResult.WrongCode,
            api(problem("AUTH_CODE_INVALID", HttpStatusCode.UnprocessableEntity)).verifyResetCode("a@b.co", "000000"),
        )
        assertEquals(
            ResetCodeResult.NeedsNewCode,
            api(problem("AUTH_CODE_EXPIRED", HttpStatusCode.UnprocessableEntity)).verifyResetCode("a@b.co", "000000"),
        )
        assertEquals(
            ResetCodeResult.NeedsNewCode,
            api(problem("AUTH_CODE_ATTEMPTS_EXCEEDED", HttpStatusCode.UnprocessableEntity)).verifyResetCode("a@b.co", "000000"),
        )
        assertEquals(
            ResetPasswordResult.TokenExpired,
            api(problem("AUTH_RESET_TOKEN_INVALID", HttpStatusCode.UnprocessableEntity)).resetPassword("x", "una-contraseña"),
        )
    }
}
