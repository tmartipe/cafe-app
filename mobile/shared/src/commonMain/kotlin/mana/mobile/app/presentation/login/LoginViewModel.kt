package mana.mobile.app.presentation.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mana.mobile.app.data.auth.AuthRepository
import mana.mobile.app.data.remote.LoginResult
import mana.mobile.app.domain.RegisterForm

enum class LoginField { EMAIL, PASSWORD }

/** Mensaje general debajo del formulario. */
enum class LoginMessage { INVALID_CREDENTIALS, RATE_LIMITED, ACCOUNT_DISABLED, NETWORK }

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    /** Errores visibles: se muestran recién después del primer intento de enviar. */
    val errors: Set<LoginField> = emptySet(),
    val submitting: Boolean = false,
    val message: LoginMessage? = null,
)

/**
 * "Ya tengo cuenta" (SCRUM-45, AUTH-R5, R7). Si sale bien, [AuthRepository] guarda la sesión y la navegación
 * raíz pasa al home sin que esta pantalla haga nada más.
 */
class LoginViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()
    private var triedToSubmit = false

    fun onEmailChange(value: String) = edit { copy(email = value) }

    fun onPasswordChange(value: String) = edit { copy(password = value) }

    fun submit() {
        val current = _state.value
        if (current.submitting) return
        triedToSubmit = true
        val errors = errorsOf(current)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = auth.login(current.email, current.password)
            _state.update { state ->
                when (result) {
                    is LoginResult.Success -> state.copy(submitting = false)
                    LoginResult.InvalidCredentials ->
                        state.copy(submitting = false, message = LoginMessage.INVALID_CREDENTIALS, password = "")
                    LoginResult.RateLimited -> state.copy(submitting = false, message = LoginMessage.RATE_LIMITED)
                    LoginResult.AccountDisabled -> state.copy(submitting = false, message = LoginMessage.ACCOUNT_DISABLED)
                    LoginResult.Failed -> state.copy(submitting = false, message = LoginMessage.NETWORK)
                }
            }
        }
    }

    private fun edit(change: LoginUiState.() -> LoginUiState) {
        _state.update { state ->
            val next = state.change()
            next.copy(errors = if (triedToSubmit) errorsOf(next) else emptySet())
        }
    }

    private fun errorsOf(state: LoginUiState): Set<LoginField> = buildSet {
        if (!RegisterForm.isValidEmail(state.email.trim())) add(LoginField.EMAIL)
        if (state.password.isEmpty()) add(LoginField.PASSWORD)
    }
}
