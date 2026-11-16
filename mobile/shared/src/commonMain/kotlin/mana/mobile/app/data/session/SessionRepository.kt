package mana.mobile.app.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mana.mobile.app.data.local.SessionStore
import mana.mobile.app.data.local.SessionUser
import mana.mobile.app.data.local.StoredSession
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.remote.RefreshResult
import mana.mobile.app.data.remote.dto.AuthSessionDto

/** Estado de sesión que observa la navegación raíz (design.md, Mobile). */
sealed interface SessionState {
    /** Todavía no se leyó el almacenamiento seguro. */
    data object Unknown : SessionState

    data object LoggedOut : SessionState

    data class LoggedIn(val user: SessionUser) : SessionState
}

/** Par de tokens vigente, en el formato que usa el cliente HTTP. */
data class SessionTokens(val accessToken: String, val refreshToken: String) {
    override fun toString() = "SessionTokens(****)"
}

/**
 * Dueño de la sesión del socio: la restaura al abrir la app, la guarda al iniciar sesión, la renueva
 * con el refresh token (AUTH-R6) y la borra al cerrar sesión o cuando el backend la rechaza.
 */
class SessionRepository(
    private val store: SessionStore,
    private val authApi: AuthApi,
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Un solo refresh en vuelo a la vez, aunque fallen varios requests juntos. */
    private val refreshMutex = Mutex()

    /** Lee la sesión guardada. Se llama una vez en el splash. */
    fun restore() {
        _state.value = store.load()?.let { SessionState.LoggedIn(it.user) } ?: SessionState.LoggedOut
    }

    /** Guarda la sesión que devolvió registro o login (AUTH-R5). */
    fun start(session: AuthSessionDto) {
        val user = session.user.let { SessionUser(it.id, it.memberNumber, it.firstName, it.emailVerified) }
        store.save(StoredSession(session.tokens.accessToken, session.tokens.refreshToken, session.memberSecret, user))
        _state.value = SessionState.LoggedIn(user)
    }

    fun currentTokens(): SessionTokens? = store.load()?.let { SessionTokens(it.accessToken, it.refreshToken) }

    /**
     * Renueva los tokens después de un `401`. [staleRefreshToken] es el que tenía el request que falló:
     * si mientras tanto otro request ya renovó, devuelve el par nuevo sin volver a llamar al backend.
     *
     * @return el par vigente, o `null` si no hay sesión, si el backend la rechazó (se cierra la sesión)
     *     o si no se pudo consultar (la sesión se conserva).
     */
    suspend fun refresh(staleRefreshToken: String?): SessionTokens? = refreshMutex.withLock {
        val current = store.load() ?: return@withLock null
        if (staleRefreshToken != null && staleRefreshToken != current.refreshToken) {
            return@withLock SessionTokens(current.accessToken, current.refreshToken)
        }
        when (val result = authApi.refresh(current.refreshToken)) {
            is RefreshResult.Success -> {
                val updated = current.copy(
                    accessToken = result.tokens.accessToken,
                    refreshToken = result.tokens.refreshToken,
                )
                store.save(updated)
                SessionTokens(updated.accessToken, updated.refreshToken)
            }
            RefreshResult.Invalid -> {
                clear()
                null
            }
            RefreshResult.Failed -> null
        }
    }

    /** Borra la sesión local. El logout en el backend (AUTH-R8) se suma en SCRUM-53. */
    fun clear() {
        store.clear()
        _state.value = SessionState.LoggedOut
    }
}
