package mana.mobile.app.data.auth

import mana.mobile.app.AppConfig
import mana.mobile.app.data.local.InstallationIdProvider
import mana.mobile.app.data.remote.AccountApi
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.remote.ForgotPasswordResult
import mana.mobile.app.data.remote.ResetCodeResult
import mana.mobile.app.data.remote.ResetPasswordResult
import mana.mobile.app.data.remote.LoginResult
import mana.mobile.app.data.remote.RegisterResult
import mana.mobile.app.data.remote.SocialLoginResult
import mana.mobile.app.data.remote.ResendCodeResult
import mana.mobile.app.data.remote.VerifyEmailResult
import mana.mobile.app.data.remote.dto.DeviceDto
import mana.mobile.app.data.remote.dto.GoogleLoginRequestDto
import mana.mobile.app.data.remote.dto.LoginRequestDto
import mana.mobile.app.data.remote.dto.RegisterRequestDto
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.deviceModel
import mana.mobile.app.domain.RegisterForm
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Cómo terminó "Continuar con Google". */
enum class GoogleLoginOutcome { SUCCESS, CANCELLED, NO_ACCOUNTS, TERMS_OUTDATED, REJECTED, ACCOUNT_DISABLED, FAILED }

/** Registro, login con email o Google y verificación del email. Guarda la sesión cuando corresponde. */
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

    /** AUTH-R5: login con email y contraseña. Si sale bien, deja la sesión iniciada. */
    suspend fun login(email: String, password: String): LoginResult {
        val result = authApi.login(LoginRequestDto(email.trim(), password, device()))
        if (result is LoginResult.Success) {
            session.start(result.session)
        }
        return result
    }

    /** AUTH-R9: pide el código de recuperación. */
    suspend fun forgotPassword(email: String): ForgotPasswordResult = authApi.forgotPassword(email.trim())

    /** AUTH-R9: canjea el código por el `resetToken`, que solo vive en memoria mientras dura el flujo. */
    suspend fun verifyResetCode(email: String, code: String): ResetCodeResult = authApi.verifyResetCode(email.trim(), code)

    /** AUTH-R9, R10: define la contraseña nueva. No inicia sesión: el socio entra con la contraseña nueva. */
    suspend fun resetPassword(resetToken: String, newPassword: String): ResetPasswordResult =
        authApi.resetPassword(resetToken, newPassword)

    /**
     * AUTH-R3: pide el idToken a la plataforma con un nonce nuevo y lo canjea en el backend por una sesión.
     * Si el usuario cancela, no se llama al backend.
     */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun signInWithGoogle(google: GoogleSignIn, termsVersion: String): GoogleLoginOutcome {
        val nonce = Uuid.random().toHexString() + Uuid.random().toHexString()
        val idToken = when (val credential = google.requestIdToken(nonce)) {
            is GoogleCredentialResult.Success -> credential.idToken
            GoogleCredentialResult.Cancelled -> return GoogleLoginOutcome.CANCELLED
            GoogleCredentialResult.NoAccounts -> return GoogleLoginOutcome.NO_ACCOUNTS
            GoogleCredentialResult.Failed -> return GoogleLoginOutcome.FAILED
        }
        return when (val result = authApi.loginWithGoogle(GoogleLoginRequestDto(idToken, nonce, termsVersion, device()))) {
            is SocialLoginResult.Success -> {
                session.start(result.session)
                GoogleLoginOutcome.SUCCESS
            }
            SocialLoginResult.TermsOutdated -> GoogleLoginOutcome.TERMS_OUTDATED
            SocialLoginResult.InvalidToken -> GoogleLoginOutcome.REJECTED
            SocialLoginResult.AccountDisabled -> GoogleLoginOutcome.ACCOUNT_DISABLED
            SocialLoginResult.Failed -> GoogleLoginOutcome.FAILED
        }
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
