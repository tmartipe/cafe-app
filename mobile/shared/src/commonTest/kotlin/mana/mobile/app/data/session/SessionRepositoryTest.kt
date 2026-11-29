package mana.mobile.app.data.session

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import mana.mobile.app.AppConfig
import mana.mobile.app.Platform
import mana.mobile.app.data.local.SessionStore
import mana.mobile.app.data.local.SessionUser
import mana.mobile.app.data.local.StoredSession
import mana.mobile.app.data.network.createAuthenticatedHttpClient
import mana.mobile.app.data.network.createHttpClient
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.remote.dto.AuthSessionDto
import mana.mobile.app.data.remote.dto.MemberSummaryDto
import mana.mobile.app.data.remote.dto.TokenPairDto
import mana.mobile.app.support.InMemorySecureStore

/** SCRUM-38: sesión persistente y refresh automático con el plugin `Auth` de Ktor. */
class SessionRepositoryTest {

    private val config = AppConfig("http://10.0.2.2:8080", "0.1.0", Platform.ANDROID)
    private val user = SessionUser("0193", 10234, "Ana", emailVerified = false)
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    /** Backend falso: `/auth/refresh` responde [refreshStatus]; `/me` exige el access token vigente. */
    private inner class FakeBackend(var refreshStatus: HttpStatusCode = HttpStatusCode.OK) {
        var refreshCalls = 0
        var validAccessToken = "access-2"
        val requests = mutableListOf<String>()
        var logoutStatus = HttpStatusCode.NoContent
        val logoutBodies = mutableListOf<String>()

        suspend fun handle(scope: MockRequestHandleScope, request: HttpRequestData): HttpResponseData = with(scope) {
            requests += request.url.encodedPath
            if (request.url.encodedPath.endsWith("/auth/logout")) {
                logoutBodies += request.body.toByteArray().decodeToString()
                return respond("", logoutStatus)
            }
            if (request.url.encodedPath.endsWith("/auth/refresh")) {
                refreshCalls++
                if (refreshStatus != HttpStatusCode.OK) {
                    return respond("""{"title":"Tu sesión venció","status":401,"code":"AUTH_REFRESH_INVALID"}""", refreshStatus, json)
                }
                return respond(
                    """{"accessToken":"access-2","refreshToken":"rt_2","tokenType":"Bearer","expiresIn":900}""",
                    HttpStatusCode.OK,
                    json,
                )
            }
            val auth = request.headers[HttpHeaders.Authorization]
            if (auth == "Bearer $validAccessToken") respond("{}", HttpStatusCode.OK, json)
            else respond("", HttpStatusCode.Unauthorized)
        }
    }

    private fun setUp(backend: FakeBackend, stored: StoredSession? = StoredSession("access-1", "rt_1", "SECRET", user)):
        Triple<SessionRepository, SessionStore, io.ktor.client.HttpClient> {
        val store = SessionStore(InMemorySecureStore())
        stored?.let(store::save)
        val publicClient = createHttpClient(config, MockEngine { backend.handle(this, it) })
        val repository = SessionRepository(store, AuthApi(publicClient))
        val authed = createAuthenticatedHttpClient(config, repository, MockEngine { backend.handle(this, it) })
        return Triple(repository, store, authed)
    }

    @Test
    fun restoreGoesToHomeWithASavedSessionAndToWelcomeWithout() {
        val (withSession, _, _) = setUp(FakeBackend())
        val (withoutSession, _, _) = setUp(FakeBackend(), stored = null)

        assertIs<SessionState.Unknown>(withSession.state.value)
        withSession.restore()
        withoutSession.restore()

        assertEquals(SessionState.LoggedIn(user), withSession.state.value)
        assertEquals(SessionState.LoggedOut, withoutSession.state.value)
    }

    @Test
    fun startSavesTheSessionFromLogin() {
        val (repository, store, _) = setUp(FakeBackend(), stored = null)

        repository.start(
            AuthSessionDto(
                tokens = TokenPairDto("access-1", "rt_1", "Bearer", 900),
                memberSecret = "SECRET",
                isNewAccount = true,
                user = MemberSummaryDto("0193", 10234, "Ana", emailVerified = false),
            ),
        )

        assertEquals(SessionState.LoggedIn(user, promptEmailVerification = true), repository.state.value, "registro nuevo sin verificar: pide el código")
        assertEquals(StoredSession("access-1", "rt_1", "SECRET", user), store.load())
    }

    @Test
    fun expiredAccessTokenIsRefreshedAndTheRequestRetried() = runTest {
        val backend = FakeBackend()
        val (repository, store, client) = setUp(backend)
        repository.restore()

        val response = client.get("me")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(1, backend.refreshCalls)
        assertEquals("rt_2", store.load()?.refreshToken)
        assertEquals("SECRET", store.load()?.memberSecret, "el refresh no cambia el member_secret")
        assertEquals(SessionState.LoggedIn(user), repository.state.value)
    }

    @Test
    fun concurrentRequestsShareASingleRefresh() = runTest {
        val backend = FakeBackend()
        val (_, _, client) = setUp(backend)

        val statuses = List(3) { async { client.get("me").status } }.awaitAll()

        assertEquals(List(3) { HttpStatusCode.OK }, statuses)
        assertEquals(1, backend.refreshCalls)
    }

    @Test
    fun rejectedRefreshClosesTheSession() = runTest {
        val backend = FakeBackend(refreshStatus = HttpStatusCode.Unauthorized)
        val (repository, store, client) = setUp(backend)
        repository.restore()

        val response = client.get("me")

        assertEquals(HttpStatusCode.Unauthorized, response.status)
        assertEquals(SessionState.LoggedOut, repository.state.value)
        assertNull(store.load())
    }

    @Test
    fun serverErrorOnRefreshKeepsTheSession() = runTest {
        val backend = FakeBackend(refreshStatus = HttpStatusCode.ServiceUnavailable)
        val (repository, store, client) = setUp(backend)
        repository.restore()

        client.get("me")

        assertEquals(SessionState.LoggedIn(user), repository.state.value)
        assertEquals("rt_1", store.load()?.refreshToken)
    }

    @Test
    fun refreshWithAStaleTokenReusesTheOneAlreadyRenewed() = runTest {
        val backend = FakeBackend()
        val (repository, _, _) = setUp(backend)

        val first = repository.refresh("rt_1")
        val second = repository.refresh("rt_1") // otro request que había fallado con el token viejo

        assertEquals(SessionTokens("access-2", "rt_2"), first)
        assertEquals(first, second)
        assertEquals(1, backend.refreshCalls)
    }

    @Test
    fun signOutClearsTheSessionAndRevokesItInTheBackend() = runTest {
        val backend = FakeBackend()
        val (repository, store, _) = setUp(backend)
        repository.restore()

        repository.signOut()

        assertEquals(SessionState.LoggedOut, repository.state.value)
        assertNull(store.load())
        assertEquals(1, backend.logoutBodies.size)
        assertTrue(backend.logoutBodies.single().contains("\"refreshToken\":\"rt_1\""))
        assertEquals(emptyList(), store.pendingLogouts())
    }

    @Test
    fun signOutWithoutConnectionIsRetriedLater() = runTest {
        val backend = FakeBackend().apply { logoutStatus = HttpStatusCode.ServiceUnavailable }
        val (repository, store, _) = setUp(backend)
        repository.restore()

        repository.signOut()

        assertEquals(SessionState.LoggedOut, repository.state.value, "la app sale aunque el backend no responda")
        assertEquals(listOf("rt_1"), store.pendingLogouts())

        backend.logoutStatus = HttpStatusCode.NoContent
        repository.retryPendingLogouts()

        assertEquals(2, backend.logoutBodies.size)
        assertEquals(emptyList(), store.pendingLogouts())
    }
}
