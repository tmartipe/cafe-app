package mana.mobile.app.presentation.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mana.mobile.app.AppConfig
import mana.mobile.app.data.remote.AppConfigApi
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.domain.StartupDecision

/**
 * Splash y navegación raíz (SCRUM-27 y SCRUM-39): consulta `app-config` y restaura la sesión en
 * paralelo, y después sigue a [SessionRepository.state] (por ejemplo, si un refresh falla vuelve a la bienvenida).
 */
class RootViewModel(
    private val api: AppConfigApi,
    private val appConfig: AppConfig,
    private val session: SessionRepository,
) : ViewModel() {

    private val decision = MutableStateFlow<StartupDecision?>(null)

    val state: StateFlow<RootUiState> =
        combine(decision, session.state) { decision, session -> RootUiState.from(decision, session, appConfig.platform) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, RootUiState.Loading)

    init {
        viewModelScope.launch {
            session.restore()
            session.retryPendingLogouts() // AUTH-R8: cierres de sesión que quedaron sin conexión
        }
        viewModelScope.launch { decision.value = fetchDecision() }
    }

    /** Vuelve a pedir `app-config`, por ejemplo si el backend dice que los términos cambiaron (AUTH-R1). */
    fun reloadConfig() {
        viewModelScope.launch { decision.value = fetchDecision() }
    }

    private suspend fun fetchDecision(): StartupDecision =
        StartupDecision.from(appConfig.appVersion, api.fetch().getOrNull())

    /** Botón "Cerrar sesión" del home provisorio (AUTH-R8). */
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}
