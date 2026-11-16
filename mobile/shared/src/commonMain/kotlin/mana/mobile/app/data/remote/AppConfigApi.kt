package mana.mobile.app.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import mana.mobile.app.data.remote.dto.AppConfigDto

/** `GET /app-config` (contrato: `getAppConfig`). Público: no lleva token. */
class AppConfigApi(private val client: HttpClient) {

    suspend fun fetch(): Result<AppConfigDto> = runCatching {
        val response = client.get("app-config")
        check(response.status.isSuccess()) { "app-config respondió ${response.status.value}" }
        response.body<AppConfigDto>()
    }
}
