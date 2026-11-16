package mana.mobile.app.data.auth

import mana.mobile.app.AppConfig
import mana.mobile.app.data.local.InstallationIdProvider
import mana.mobile.app.data.remote.AccountApi
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.remote.RegisterResult
import mana.mobile.app.data.remote.ResendCodeResult
import mana.mobile.app.data.remote.VerifyEmailResult
import mana.mobile.app.data.remote.dto.DeviceDto
import mana.mobile.app.data.remote.dto.RegisterRequestDto
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.deviceModel
import mana.mobile.app.domain.RegisterForm

/** Registro y verificación del email (SCRUM-42, SCRUM-43). Guarda la sesión cuando corresponde. */
class AuthRepository(
    private val authApi: AuthApi,
    private val accountApi: AccountApi,
    private val session: SessionRepository,
    private val installationId: InstallationIdProvider,
    private val appConfig: AppConfig,
    private val model: () -> String? = ::deviceModel,
) {

    /** AUTH-R1: crea la cuenta y, si sale bien, deja la sesión iniciada. */
    suspend fun register(form: RegisterForm, termsVersion: String): RegisterResult {
        val result = authApi.register(
            RegisterRequestDto(
                email = form.email.trim(),
                password = form.password,
                firstName = form.firstName.trim(),
                acceptedTermsVersion = termsVersion,
                device = device(),
            ),
        )
        if (result is RegisterResult.Success) {
            session.start(result.session)
        }
        return result
    }

    /** AUTH-R2. Si el backend dice que ya estaba verificado, también se actualiza la sesión local. */
    suspend fun verifyEmail(code: String): VerifyEmailResult {
        val result = accountApi.verifyEmail(code)
        if (result == VerifyEmailResult.Verified || result == VerifyEmailResult.AlreadyVerified) {
            session.markEmailVerified()
        }
        return result
    }

    suspend fun resendVerificationCode(): ResendCodeResult {
        val result = accountApi.resendVerificationCode()
        if (result == ResendCodeResult.AlreadyVerified) {
            session.markEmailVerified()
        }
        return result
    }

    private fun device() = DeviceDto(installationId.get(), appConfig.platform.headerValue, model())
}
