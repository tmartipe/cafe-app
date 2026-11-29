package mana.mobile.app.presentation.reset

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mana.mobile.app.data.auth.AuthRepository
import mana.mobile.app.data.remote.ForgotPasswordResult
import mana.mobile.app.data.remote.ResetCodeResult
import mana.mobile.app.data.remote.ResetPasswordResult
import mana.mobile.app.domain.RegisterForm

/** Pasos de la recuperación: email → código → contraseña nueva. */
enum class ResetStep { EMAIL, CODE, NEW_PASSWORD }

enum class ResetMessage { INVALID_EMAIL, RATE_LIMITED, WRONG_CODE, NEEDS_NEW_CODE, CODE_SENT, INVALID_PASSWORD, TOKEN_EXPIRED, NETWORK }

data class PasswordResetUiState(
    val step: ResetStep = ResetStep.EMAIL,
    val email: String = "",
    val code: String = "",
    val newPassword: String = "",
    val submitting: Boolean = false,
    val message: ResetMessage? = null,
    /** Segundos hasta poder pedir otro código (un pedido por minuto). */
    val resendCooldown: Int = 0,
    /** La contraseña quedó cambiada: la pantalla vuelve al login. */
    val done: Boolean = false,
) {
    val canResend get() = resendCooldown == 0 && !submitting

    companion object {
        const val CODE_LENGTH = 6
        const val COOLDOWN_SECONDS = 60
    }
}

/**
 * "¿Olvidaste tu contraseña?" (SCRUM-51, AUTH-R9, R10). El `resetToken` queda solo en memoria. Al terminar no se
 * inicia sesión: el backend cerró todas las sesiones y el socio entra con la contraseña nueva.
 */
class PasswordResetViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(PasswordResetUiState())
    val state: StateFlow<PasswordResetUiState> = _state.asStateFlow()
    private var resetToken: String? = null
    private var countdown: Job? = null

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, message = null) }

    /** Solo dígitos, hasta 6. Al completar el sexto se envía solo. */
    fun onCodeChange(value: String) {
        val digits = value.filter(Char::isDigit).take(PasswordResetUiState.CODE_LENGTH)
        _state.update { it.copy(code = digits, message = if (digits != it.code) null else it.message) }
        if (digits.length == PasswordResetUiState.CODE_LENGTH) submitCode()
    }

    fun onNewPasswordChange(value: String) = _state.update { it.copy(newPassword = value, message = null) }

    /** Paso 1, y "Reenviar código" en el paso 2. */
    fun requestCode() {
        val current = _state.value
        if (current.submitting) return
        if (!RegisterForm.isValidEmail(current.email.trim())) {
            _state.update { it.copy(message = ResetMessage.INVALID_EMAIL) }
            return
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = auth.forgotPassword(current.email)
            _state.update { state ->
                when (result) {
                    ForgotPasswordResult.Sent -> state.copy(
                        submitting = false,
                        step = ResetStep.CODE,
                        code = "",
                        message = if (current.step == ResetStep.CODE) ResetMessage.CODE_SENT else null,
                    )
                    ForgotPasswordResult.RateLimited -> state.copy(submitting = false, message = ResetMessage.RATE_LIMITED)
                    ForgotPasswordResult.Failed -> state.copy(submitting = false, message = ResetMessage.NETWORK)
                }
            }
            if (result != ForgotPasswordResult.Failed) startCooldown()
        }
    }

    /** Paso 2. */
    fun submitCode() {
        val current = _state.value
        if (current.submitting || current.code.length != PasswordResetUiState.CODE_LENGTH) return
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = auth.verifyResetCode(current.email, current.code)
            if (result is ResetCodeResult.Success) resetToken = result.resetToken
            _state.update { state ->
                when (result) {
                    is ResetCodeResult.Success -> state.copy(submitting = false, step = ResetStep.NEW_PASSWORD)
                    ResetCodeResult.WrongCode -> state.copy(submitting = false, code = "", message = ResetMessage.WRONG_CODE)
                    ResetCodeResult.NeedsNewCode -> state.copy(submitting = false, code = "", message = ResetMessage.NEEDS_NEW_CODE)
                    ResetCodeResult.Failed -> state.copy(submitting = false, message = ResetMessage.NETWORK)
                }
            }
        }
    }

    /** Paso 3. */
    fun submitNewPassword() {
        val current = _state.value
        val token = resetToken
        if (current.submitting) return
        if (current.newPassword.length !in RegisterForm.MIN_PASSWORD..RegisterForm.MAX_PASSWORD) {
            _state.update { it.copy(message = ResetMessage.INVALID_PASSWORD) }
            return
        }
        if (token == null) {
            _state.update { it.copy(step = ResetStep.EMAIL, message = ResetMessage.TOKEN_EXPIRED) }
            return
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = auth.resetPassword(token, current.newPassword)
            if (result != ResetPasswordResult.Failed) resetToken = null
            _state.update { state ->
                when (result) {
                    ResetPasswordResult.Done -> state.copy(submitting = false, newPassword = "", done = true)
                    ResetPasswordResult.TokenExpired ->
                        state.copy(submitting = false, step = ResetStep.EMAIL, code = "", newPassword = "", message = ResetMessage.TOKEN_EXPIRED)
                    ResetPasswordResult.Failed -> state.copy(submitting = false, message = ResetMessage.NETWORK)
                }
            }
        }
    }

    /** "Volver": al paso anterior. Devuelve `false` en el primero, para que la pantalla salga del flujo. */
    fun back(): Boolean {
        val step = _state.value.step
        if (_state.value.submitting) return true
        return when (step) {
            ResetStep.EMAIL -> false
            ResetStep.CODE -> {
                _state.update { it.copy(step = ResetStep.EMAIL, code = "", message = null) }
                true
            }
            ResetStep.NEW_PASSWORD -> { // el código ya se usó: para volver a intentar hay que pedir otro
                resetToken = null
                _state.update { it.copy(step = ResetStep.EMAIL, code = "", newPassword = "", message = null) }
                true
            }
        }
    }

    private fun startCooldown() {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (left in PasswordResetUiState.COOLDOWN_SECONDS downTo 1) {
                _state.update { it.copy(resendCooldown = left) }
                delay(1_000)
            }
            _state.update { it.copy(resendCooldown = 0) }
        }
    }
}
