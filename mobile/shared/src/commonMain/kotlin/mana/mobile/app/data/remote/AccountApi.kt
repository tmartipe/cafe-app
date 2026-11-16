package mana.mobile.app.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import mana.mobile.app.data.remote.dto.VerifyEmailRequestDto

/** Resultado de `POST /auth/verify-email`. */
sealed interface VerifyEmailResult {
    data object Verified : VerifyEmailResult

    data object AlreadyVerified : VerifyEmailResult

    /** `AUTH_CODE_INVALID`: puede reintentar. */
    data object WrongCode : VerifyEmailResult

    /** `AUTH_CODE_EXPIRED` o `AUTH_CODE_ATTEMPTS_EXCEEDED`: tiene que pedir un código nuevo. */
    data object NeedsNewCode : VerifyEmailResult

    data object Failed : VerifyEmailResult
}

/** Resultado de `POST /auth/verify-email/resend`. */
sealed interface ResendCodeResult {
    data object Sent : ResendCodeResult

    data object AlreadyVerified : ResendCodeResult

    /** `RATE_LIMITED`: un reenvío por minuto. */
    data class TooSoon(val retryAfterSeconds: Int) : ResendCodeResult

    data object Failed : ResendCodeResult
}

/** Endpoints del socio con sesión. Usa el cliente autenticado (bearer + refresh). */
class AccountApi(private val client: HttpClient) {

    /** `verifyEmail` (AUTH-R2). */
    suspend fun verifyEmail(code: String): VerifyEmailResult {
        val response = networkOrNull {
            client.post("auth/verify-email") {
                contentType(ContentType.Application.Json)
                setBody(VerifyEmailRequestDto(code))
            }
        } ?: return VerifyEmailResult.Failed
        if (response.status.isSuccess()) return VerifyEmailResult.Verified
        return when (response.problemOrNull()?.code) {
            "AUTH_EMAIL_ALREADY_VERIFIED" -> VerifyEmailResult.AlreadyVerified
            "AUTH_CODE_INVALID", "VALIDATION_FAILED" -> VerifyEmailResult.WrongCode
            "AUTH_CODE_EXPIRED", "AUTH_CODE_ATTEMPTS_EXCEEDED" -> VerifyEmailResult.NeedsNewCode
            else -> VerifyEmailResult.Failed
        }
    }

    /** `resendVerificationEmail` (AUTH-R2). */
    suspend fun resendVerificationCode(): ResendCodeResult {
        val response = networkOrNull { client.post("auth/verify-email/resend") } ?: return ResendCodeResult.Failed
        if (response.status.isSuccess()) return ResendCodeResult.Sent
        return when (response.problemOrNull()?.code) {
            "AUTH_EMAIL_ALREADY_VERIFIED" -> ResendCodeResult.AlreadyVerified
            "RATE_LIMITED" -> ResendCodeResult.TooSoon(response.headers[HttpHeaders.RetryAfter]?.toIntOrNull() ?: 60)
            else -> ResendCodeResult.Failed
        }
    }
}
