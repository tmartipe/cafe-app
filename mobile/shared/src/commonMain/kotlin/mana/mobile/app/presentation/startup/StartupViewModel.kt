package mana.mobile.app.presentation.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mana.mobile.app.AppConfig
import mana.mobile.app.data.remote.AppConfigApi
import mana.mobile.app.domain.StartupDecision

/** Estado inmutable de la pantalla de arranque (constitution §3). */
sealed interface StartupUiState {
    data object Loading : StartupUiState

    data class Ready(val decision: StartupDecision) : StartupUiState
}

/** Consulta `app-config` en el splash y decide si la app sigue o pide actualizar (SCRUM-27). */
class StartupViewModel(
    private val api: AppConfigApi,
    private val appConfig: AppConfig,
) : ViewModel() {

    private val _state = MutableStateFlow<StartupUiState>(StartupUiState.Loading)
    val state: StateFlow<StartupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val remote = api.fetch().getOrNull()
            _state.value = StartupUiState.Ready(StartupDecision.from(appConfig.appVersion, remote))
        }
    }
}
