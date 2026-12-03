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
import mana.mobile.app.data.remote.LogoutResult
import mana.mobile.app.data.remote.RefreshResult
import mana.mobile.app.data.remote.dto.AuthSessionDto
import mana.mobile.app.domain.card.Base32
import mana.mobile.app.domain.card.MemberCard

/** Estado de sesión que observa la navegación raíz (design.md, Mobile). */
sealed interface SessionState {
    /** Todavía no se leyó el almacenamiento seguro. */
    data object Unknown : SessionState

    data object LoggedOut : SessionState

    /**
     * @property promptEmailVerification `true` justo después de registrarse: la app abre "Ingresá el código"
     *     antes del home (AUTH-R2). Al restaurar la sesión es `false`; el home muestra el banner.
     */
    data class LoggedIn(val user: SessionUser, val promptEmailVerification: Boolean = false) : SessionState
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
    private val logoutMutex = Mutex()

    /** Lee la sesión guardada. Se llama una vez en el splash. */
    fun restore() {
        _state.value = store.load()?.let { SessionState.LoggedIn(it.user) } ?: SessionState.LoggedOut
    }

    /** Guarda la sesión que devolvió registro o login (AUTH-R5). */
    fun start(session: AuthSessionDto) {
        val user = session.user.let { SessionUser(it.id, it.memberNumber, it.firstName, it.emailVerified) }
        store.save(StoredSession(session.tokens.accessToken, session.tokens.refreshToken, session.memberSecret, user))
        _state.value = SessionState.LoggedIn(user, promptEmailVerification = session.isNewAccount && !user.emailVerified)
    }

    /** El backend confirmó el email (AUTH-R2): se guarda para que el banner no vuelva a aparecer. */
    fun markEmailVerified() {
        val current = store.load() ?: return
        if (current.user.emailVerified) return
        val updated = current.copy(user = current.user.copy(emailVerified = true))
        store.save(updated)
        _state.value = SessionState.LoggedIn(updated.user)
    }

    /**
     * "Mi tarjeta" (PTS-R1): el socio y el secreto de este dispositivo, guardados al iniciar sesión. Se lee del
     * almacenamiento seguro, así funciona sin conexión. `null` sin sesión o si el secreto no es válido.
     */
    fun memberCard(): MemberCard? {
        val stored = store.load() ?: return null
        val secret = stored.memberSecret?.let { runCatching { Base32.decode(it) }.getOrNull() } ?: return null
        if (secret.isEmpty()) return null
        return MemberCard(stored.user.id, stored.user.memberNumber, stored.user.firstName, secret)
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

    /**
     * "Cerrar sesión" (AUTH-R8): borra los tokens y los datos locales del socio enseguida (la app vuelve a la
     * bienvenida aunque no haya conexión) y después avisa al backend. Si no se pudo, el refresh token queda
     * guardado para reintentar con [retryPendingLogouts].
     */
    suspend fun signOut() {
        val refreshToken = store.load()?.refreshToken
        clear()
        if (refreshToken != null) {
            logoutMutex.withLock { store.savePendingLogouts(store.pendingLogouts() + refreshToken) }
        }
        retryPendingLogouts()
    }

    /** Reintenta los cierres de sesión que quedaron sin confirmar. Se llama al abrir la app y al cerrar sesión. */
    suspend fun retryPendingLogouts() = logoutMutex.withLock {
        val pending = store.pendingLogouts()
        if (pending.isEmpty()) return@withLock
        val stillPending = pending.filter { authApi.logout(it) == LogoutResult.FAILED }
        store.savePendingLogouts(stillPending)
    }

    /** Borra la sesión local sin avisar al backend (por ejemplo, cuando el backend ya la rechazó). */
    fun clear() {
        store.clear()
        _state.value = SessionState.LoggedOut
    }
}
