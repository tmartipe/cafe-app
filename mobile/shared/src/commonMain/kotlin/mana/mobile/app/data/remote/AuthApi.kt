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
