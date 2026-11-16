package mana.mobile.app.presentation.verify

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
import mana.mobile.app.data.remote.ResendCodeResult
import mana.mobile.app.data.remote.VerifyEmailResult

enum class VerifyMessage { WRONG_CODE, NEEDS_NEW_CODE, CODE_SENT, NETWORK }

data class VerifyEmailUiState(
    val code: String = "",
    val submitting: Boolean = false,
    val message: VerifyMessage? = null,
    /** Segundos hasta poder pedir otro código (AUTH-R2: un reenvío por minuto). */
    val resendCooldown: Int = 0,
    val verified: Boolean = false,
) {
    val canSubmit get() = code.length == CODE_LENGTH && !submitting
    val canResend get() = resendCooldown == 0 && !submitting

    companion object {
        const val CODE_LENGTH = 6
    }
}

/**
 * "Ingresá el código" (SCRUM-43, AUTH-R2). Al verificar, la sesión local queda con el email verificado
 * y el banner del home desaparece. El backend limita los reenvíos (no el primer envío del registro), así
 * que el botón arranca habilitado y se bloquea un minuto después de cada reenvío.
 */
class VerifyEmailViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(VerifyEmailUiState())
    val state: StateFlow<VerifyEmailUiState> = _state.asStateFlow()
    private var countdown: Job? = null

    /** Solo dígitos, hasta 6. Al completar el sexto se envía solo. */
    fun onCodeChange(value: String) {
        val digits = value.filter(Char::isDigit).take(VerifyEmailUiState.CODE_LENGTH)
        _state.update { it.copy(code = digits, message = if (digits != it.code) null else it.message) }
        if (digits.length == VerifyEmailUiState.CODE_LENGTH) submit()
    }

    fun submit() {
        val current = _state.value
        if (!current.canSubmit) return
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = auth.verifyEmail(current.code)
            _state.update { state ->
                when (result) {
                    VerifyEmailResult.Verified, VerifyEmailResult.AlreadyVerified -> state.copy(submitting = false, verified = true)
                    VerifyEmailResult.WrongCode -> state.copy(submitting = false, code = "", message = VerifyMessage.WRONG_CODE)
                    VerifyEmailResult.NeedsNewCode -> state.copy(submitting = false, code = "", message = VerifyMessage.NEEDS_NEW_CODE)
                    VerifyEmailResult.Failed -> state.copy(submitting = false, message = VerifyMessage.NETWORK)
                }
            }
        }
    }

    fun resend() {
        if (!_state.value.canResend) return
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            when (val result = auth.resendVerificationCode()) {
                ResendCodeResult.Sent -> {
                    _state.update { it.copy(submitting = false, code = "", message = VerifyMessage.CODE_SENT) }
                    startCooldown(RESEND_SECONDS)
                }
                ResendCodeResult.AlreadyVerified -> _state.update { it.copy(submitting = false, verified = true) }
                is ResendCodeResult.TooSoon -> {
                    _state.update { it.copy(submitting = false) }
                    startCooldown(result.retryAfterSeconds)
                }
                ResendCodeResult.Failed -> _state.update { it.copy(submitting = false, message = VerifyMessage.NETWORK) }
            }
        }
    }

    private fun startCooldown(seconds: Int) {
        countdown?.cancel()
        _state.update { it.copy(resendCooldown = seconds) }
        countdown = viewModelScope.launch {
            while (_state.value.resendCooldown > 0) {
                delay(1_000)
                _state.update { it.copy(resendCooldown = (it.resendCooldown - 1).coerceAtLeast(0)) }
            }
        }
    }

    private companion object {
        const val RESEND_SECONDS = 60
    }
}
