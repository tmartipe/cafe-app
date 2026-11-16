package mana.mobile.app.presentation.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mana.mobile.app.data.auth.AuthRepository
import mana.mobile.app.data.auth.GoogleLoginOutcome
import mana.mobile.app.data.auth.GoogleSignIn

/** Mensaje para mostrar después de intentar con Google. Cancelar no muestra nada. */
enum class GoogleLoginMessage { NO_ACCOUNTS, TERMS_OUTDATED, REJECTED, ACCOUNT_DISABLED, FAILED }

data class GoogleLoginUiState(val inProgress: Boolean = false, val message: GoogleLoginMessage? = null)

/**
 * "Continuar con Google" (SCRUM-48, AUTH-R3). Si sale bien, la sesión queda guardada y la navegación raíz
 * pasa al home: la cuenta de Google ya trae el email verificado.
 */
class GoogleLoginViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(GoogleLoginUiState())
    val state: StateFlow<GoogleLoginUiState> = _state.asStateFlow()

    /**
     * @param termsVersion versión vigente de `app-config`; sin ella (sin conexión) no se puede continuar.
     * @param onTermsOutdated se llama si los términos cambiaron, para volver a pedir `app-config`.
     */
    fun signIn(google: GoogleSignIn, termsVersion: String?, onTermsOutdated: () -> Unit = {}) {
        if (_state.value.inProgress) return
        if (termsVersion == null) {
            _state.update { it.copy(message = GoogleLoginMessage.FAILED) }
            return
        }
        _state.update { it.copy(inProgress = true, message = null) }
        viewModelScope.launch {
            val outcome = auth.signInWithGoogle(google, termsVersion)
            if (outcome == GoogleLoginOutcome.TERMS_OUTDATED) onTermsOutdated()
            _state.update {
                it.copy(
                    inProgress = false,
                    message = when (outcome) {
                        GoogleLoginOutcome.SUCCESS, GoogleLoginOutcome.CANCELLED -> null
                        GoogleLoginOutcome.NO_ACCOUNTS -> GoogleLoginMessage.NO_ACCOUNTS
                        GoogleLoginOutcome.TERMS_OUTDATED -> GoogleLoginMessage.TERMS_OUTDATED
                        GoogleLoginOutcome.REJECTED -> GoogleLoginMessage.REJECTED
                        GoogleLoginOutcome.ACCOUNT_DISABLED -> GoogleLoginMessage.ACCOUNT_DISABLED
                        GoogleLoginOutcome.FAILED -> GoogleLoginMessage.FAILED
                    },
                )
            }
        }
    }

    /** La UI ya mostró el mensaje. */
    fun messageShown() {
        _state.update { it.copy(message = null) }
    }
}
