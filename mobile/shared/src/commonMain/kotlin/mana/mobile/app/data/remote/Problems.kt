package mana.mobile.app.data.remote

import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import kotlin.coroutines.cancellation.CancellationException
import mana.mobile.app.data.remote.dto.ProblemDto

/** Lee el Problem Details de una respuesta de error, o `null` si el cuerpo no lo es. */
internal suspend fun HttpResponse.problemOrNull(): ProblemDto? = try {
    body<ProblemDto>()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

/** Ejecuta un request y convierte cualquier falla de red en `null` (la cancelación se propaga). */
internal suspend fun <T> networkOrNull(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}
