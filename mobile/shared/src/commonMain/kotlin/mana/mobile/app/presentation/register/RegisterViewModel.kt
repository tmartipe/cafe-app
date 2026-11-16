package mana.mobile.app.presentation.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mana.mobile.app.data.auth.AuthRepository
import mana.mobile.app.data.remote.RegisterResult
import mana.mobile.app.domain.RegisterField
import mana.mobile.app.domain.RegisterForm

/** Mensaje general debajo del formulario. */
enum class RegisterMessage { EMAIL_TAKEN, TERMS_OUTDATED, RATE_LIMITED, NETWORK }

data class RegisterUiState(
    val form: RegisterForm = RegisterForm(),
    /** Errores visibles: se muestran recién después del primer intento de enviar. */
    val errors: Set<RegisterField> = emptySet(),
    val submitting: Boolean = false,
    val message: RegisterMessage? = null,
)

/**
 * Pantalla de registro (SCRUM-42, AUTH-R1). Si sale bien, [AuthRepository] guarda la sesión y la
 * navegación raíz pasa a "Ingresá el código" sin que esta pantalla haga nada más (AUTH-NF1).
 */
class RegisterViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(RegisterUiState())
    val state: StateFlow<RegisterUiState> = _state.asStateFlow()
    private var triedToSubmit = false

    fun onFirstNameChange(value: String) = edit { copy(firstName = value) }

    fun onEmailChange(value: String) = edit { copy(email = value) }

    fun onPasswordChange(value: String) = edit { copy(password = value) }

    fun onAcceptedTermsChange(value: Boolean) = edit { copy(acceptedTerms = value) }

    /**
     * @param termsVersion versión vigente de los términos (de `app-config`). `null` si no se pudo consultar:
     *     sin conexión no se puede registrar.
     * @param onTermsOutdated se llama si el backend avisa que los términos cambiaron, para volver a pedirlos.
     */
    fun submit(termsVersion: String?, onTermsOutdated: () -> Unit = {}) {
        val current = _state.value
        if (current.submitting) return
        triedToSubmit = true
        val errors = current.form.errors()
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors, message = null) }
            return
        }
        if (termsVersion == null) {
            _state.update { it.copy(message = RegisterMessage.NETWORK) }
            return
        }
        _state.update { it.copy(submitting = true, message = null, errors = emptySet()) }
        viewModelScope.launch {
            val result = auth.register(current.form, termsVersion)
            _state.update { state ->
                when (result) {
                    is RegisterResult.Success -> state.copy(submitting = false)
                    RegisterResult.EmailTaken ->
                        state.copy(submitting = false, message = RegisterMessage.EMAIL_TAKEN, errors = setOf(RegisterField.EMAIL))
                    RegisterResult.TermsOutdated -> {
                        onTermsOutdated()
                        state.copy(
                            submitting = false,
                            message = RegisterMessage.TERMS_OUTDATED,
                            form = state.form.copy(acceptedTerms = false),
                        )
                    }
                    is RegisterResult.Invalid ->
                        state.copy(submitting = false, errors = result.fields.mapNotNull(RegisterForm::fieldOf).toSet())
                    RegisterResult.RateLimited -> state.copy(submitting = false, message = RegisterMessage.RATE_LIMITED)
                    RegisterResult.Failed -> state.copy(submitting = false, message = RegisterMessage.NETWORK)
                }
            }
        }
    }

    private fun edit(change: RegisterForm.() -> RegisterForm) {
        _state.update { state ->
            val form = state.form.change()
            state.copy(
                form = form,
                errors = if (triedToSubmit) form.errors() else emptySet(),
                message = if (state.message == RegisterMessage.EMAIL_TAKEN && form.email != state.form.email) null else state.message,
            )
        }
    }
}
