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
import mana.mobile.app.data.remote.dto.RefreshTokenRequestDto
import mana.mobile.app.data.remote.dto.TokenPairDto

/** Resultado de `POST /auth/refresh`. */
sealed interface RefreshResult {
    data class Success(val tokens: TokenPairDto) : RefreshResult

    /** El backend rechazó el refresh token (`AUTH_REFRESH_INVALID`): la sesión terminó. */
    data object Invalid : RefreshResult

    /** No se pudo consultar (sin conexión, 5xx…): la sesión sigue y se reintenta más tarde. */
    data object Failed : RefreshResult
}

/** Endpoints de auth sin bearer. Usa el cliente público, que no tiene el plugin de autenticación. */
class AuthApi(private val client: HttpClient) {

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
