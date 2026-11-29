package mana.mobile.app.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import mana.mobile.app.data.remote.dto.AuthSessionDto
import mana.mobile.app.data.remote.dto.ForgotPasswordRequestDto
import mana.mobile.app.data.remote.dto.ResetPasswordRequestDto
import mana.mobile.app.data.remote.dto.ResetTokenDto
import mana.mobile.app.data.remote.dto.VerifyResetCodeRequestDto
import mana.mobile.app.data.remote.dto.GoogleLoginRequestDto
import mana.mobile.app.data.remote.dto.LoginRequestDto
import mana.mobile.app.data.remote.dto.RefreshTokenRequestDto
import mana.mobile.app.data.remote.dto.RegisterRequestDto
import mana.mobile.app.data.remote.dto.TokenPairDto

/** Resultado de `POST /auth/refresh`. */
sealed interface RefreshResult {
    data class Success(val tokens: TokenPairDto) : RefreshResult

    /** El backend rechazó el refresh token (`AUTH_REFRESH_INVALID`): la sesión terminó. */
    data object Invalid : RefreshResult

    /** No se pudo consultar (sin conexión, 5xx…): la sesión sigue y se reintenta más tarde. */
    data object Failed : RefreshResult
}

/** Resultado de `POST /auth/register`. */
sealed interface RegisterResult {
    data class Success(val session: AuthSessionDto) : RegisterResult

    /** `AUTH_EMAIL_TAKEN`. */
    data object EmailTaken : RegisterResult

    /** `AUTH_TERMS_OUTDATED`: hay que mostrar los términos vigentes. */
    data object TermsOutdated : RegisterResult

    /** `VALIDATION_FAILED`, con el campo que falló (`email`, `password`, `firstName`…). */
    data class Invalid(val fields: Set<String>) : RegisterResult

    data object RateLimited : RegisterResult

    /** Sin conexión o error inesperado del servidor. */
    data object Failed : RegisterResult
}

/** Resultado de `POST /auth/login`. */
sealed interface LoginResult {
    data class Success(val session: AuthSessionDto) : LoginResult

    /** `AUTH_INVALID_CREDENTIALS`: email o contraseña incorrectos (no se distingue cuál). */
    data object InvalidCredentials : LoginResult

    /** `RATE_LIMITED` (AUTH-R7): 5 fallos seguidos; hay que esperar un minuto. */
    data object RateLimited : LoginResult

    /** `AUTH_ACCOUNT_DISABLED`. */
    data object AccountDisabled : LoginResult

    data object Failed : LoginResult
}

/** Resultado de `POST /auth/password/forgot`. El backend responde igual exista o no el email. */
sealed interface ForgotPasswordResult {
    data object Sent : ForgotPasswordResult

    /** `RATE_LIMITED`: un pedido por minuto. */
    data object RateLimited : ForgotPasswordResult

    data object Failed : ForgotPasswordResult
}

/** Resultado de `POST /auth/password/reset/verify`. */
sealed interface ResetCodeResult {
    data class Success(val resetToken: String) : ResetCodeResult

    /** `AUTH_CODE_INVALID`: también si el email no está registrado. */
    data object WrongCode : ResetCodeResult

    /** `AUTH_CODE_EXPIRED` o `AUTH_CODE_ATTEMPTS_EXCEEDED`: hay que pedir otro. */
    data object NeedsNewCode : ResetCodeResult

    data object Failed : ResetCodeResult
}

/** Resultado de `POST /auth/password/reset`. */
sealed interface ResetPasswordResult {
    data object Done : ResetPasswordResult

    /** `AUTH_RESET_TOKEN_INVALID`: pasaron más de 10 minutos desde el código, o ya se usó. */
    data object TokenExpired : ResetPasswordResult

    data object Failed : ResetPasswordResult
}

/** Resultado de `POST /auth/logout`. */
enum class LogoutResult {
    /** `204`, o un `4xx` que no se arregla reintentando: la sesión ya no existe en el backend. */
    DONE,

    /** Sin conexión o error del servidor: hay que reintentar más tarde. */
    FAILED,
}

/** Resultado de `POST /auth/oauth/google`. */
sealed interface SocialLoginResult {
    data class Success(val session: AuthSessionDto) : SocialLoginResult

    data object TermsOutdated : SocialLoginResult

    /** `AUTH_OAUTH_TOKEN_INVALID`. */
    data object InvalidToken : SocialLoginResult

    /** `AUTH_ACCOUNT_DISABLED`. */
    data object AccountDisabled : SocialLoginResult

    data object Failed : SocialLoginResult
}

/** Endpoints de auth sin bearer. Usa el cliente público, que no tiene el plugin de autenticación. */
class AuthApi(private val client: HttpClient) {

    /** `register` (AUTH-R1). */
    suspend fun register(request: RegisterRequestDto): RegisterResult {
        val response = networkOrNull {
            client.post("auth/register") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        } ?: return RegisterResult.Failed
        if (response.status.isSuccess()) {
            return networkOrNull { RegisterResult.Success(response.body<AuthSessionDto>()) } ?: RegisterResult.Failed
        }
        val problem = response.problemOrNull()
        return when (problem?.code) {
            "AUTH_EMAIL_TAKEN" -> RegisterResult.EmailTaken
            "AUTH_TERMS_OUTDATED" -> RegisterResult.TermsOutdated
            "VALIDATION_FAILED" -> RegisterResult.Invalid(problem.errors.map { it.field }.toSet())
            "RATE_LIMITED" -> RegisterResult.RateLimited
            else -> RegisterResult.Failed
        }
    }

    /** `login` (AUTH-R5, R7). */
    suspend fun login(request: LoginRequestDto): LoginResult {
        val response = networkOrNull {
            client.post("auth/login") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        } ?: return LoginResult.Failed
        if (response.status.isSuccess()) {
            return networkOrNull { LoginResult.Success(response.body<AuthSessionDto>()) } ?: LoginResult.Failed
        }
        return when (response.problemOrNull()?.code) {
            "AUTH_INVALID_CREDENTIALS" -> LoginResult.InvalidCredentials
            "RATE_LIMITED" -> LoginResult.RateLimited
            "AUTH_ACCOUNT_DISABLED" -> LoginResult.AccountDisabled
            else -> LoginResult.Failed
        }
    }

    /** `forgotPassword` (AUTH-R9, R9b). */
    suspend fun forgotPassword(email: String): ForgotPasswordResult {
        val response = networkOrNull {
            client.post("auth/password/forgot") {
                contentType(ContentType.Application.Json)
                setBody(ForgotPasswordRequestDto(email))
            }
        } ?: return ForgotPasswordResult.Failed
        return when {
            response.status.isSuccess() -> ForgotPasswordResult.Sent
            response.problemOrNull()?.code == "RATE_LIMITED" -> ForgotPasswordResult.RateLimited
            else -> ForgotPasswordResult.Failed
        }
    }

    /** `verifyPasswordResetCode` (AUTH-R9). */
    suspend fun verifyResetCode(email: String, code: String): ResetCodeResult {
        val response = networkOrNull {
            client.post("auth/password/reset/verify") {
                contentType(ContentType.Application.Json)
                setBody(VerifyResetCodeRequestDto(email, code))
            }
        } ?: return ResetCodeResult.Failed
        if (response.status.isSuccess()) {
            return networkOrNull { ResetCodeResult.Success(response.body<ResetTokenDto>().resetToken) } ?: ResetCodeResult.Failed
        }
        return when (response.problemOrNull()?.code) {
            "AUTH_CODE_INVALID" -> ResetCodeResult.WrongCode
            "AUTH_CODE_EXPIRED", "AUTH_CODE_ATTEMPTS_EXCEEDED" -> ResetCodeResult.NeedsNewCode
            else -> ResetCodeResult.Failed
        }
    }

    /** `resetPassword` (AUTH-R9, R10). */
    suspend fun resetPassword(resetToken: String, newPassword: String): ResetPasswordResult {
        val response = networkOrNull {
            client.post("auth/password/reset") {
                contentType(ContentType.Application.Json)
                setBody(ResetPasswordRequestDto(resetToken, newPassword))
            }
        } ?: return ResetPasswordResult.Failed
        return when {
            response.status.isSuccess() -> ResetPasswordResult.Done
            response.problemOrNull()?.code == "AUTH_RESET_TOKEN_INVALID" -> ResetPasswordResult.TokenExpired
            else -> ResetPasswordResult.Failed
        }
    }

    /** `loginWithGoogle` (AUTH-R3): login o registro. */
    suspend fun loginWithGoogle(request: GoogleLoginRequestDto): SocialLoginResult {
        val response = networkOrNull {
            client.post("auth/oauth/google") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        } ?: return SocialLoginResult.Failed
        if (response.status.isSuccess()) {
            return networkOrNull { SocialLoginResult.Success(response.body<AuthSessionDto>()) } ?: SocialLoginResult.Failed
        }
        return when (response.problemOrNull()?.code) {
            "AUTH_TERMS_OUTDATED" -> SocialLoginResult.TermsOutdated
            "AUTH_OAUTH_TOKEN_INVALID" -> SocialLoginResult.InvalidToken
            "AUTH_ACCOUNT_DISABLED" -> SocialLoginResult.AccountDisabled
            else -> SocialLoginResult.Failed
        }
    }

    /** `logout` (AUTH-R8): se identifica con el refresh token, así funciona aunque el access token haya vencido. */
    suspend fun logout(refreshToken: String): LogoutResult {
        val response = networkOrNull {
            client.post("auth/logout") {
                contentType(ContentType.Application.Json)
                setBody(RefreshTokenRequestDto(refreshToken))
            }
        } ?: return LogoutResult.FAILED
        return if (response.status.value < 500) LogoutResult.DONE else LogoutResult.FAILED
    }

    /** `refreshTokens` (AUTH-R6). */
    suspend fun refresh(refreshToken: String): RefreshResult = try {
        val response = client.post("auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequestDto(refreshToken))
        }
        when {
            response.status.isSuccess() -> RefreshResult.Success(response.body())
            response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.BadRequest ->
                RefreshResult.Invalid
            else -> RefreshResult.Failed
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        RefreshResult.Failed
    }
}
