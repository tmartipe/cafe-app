package mana.mobile.app.data.local

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * `installationId` de AUTH-R25: un UUID aleatorio que se genera la primera vez y se guarda en el
 * [SecureStore]. **No es una credencial** ni deriva de identificadores de hardware o de publicidad;
 * si se desinstala la app (o se borran sus datos) se genera otro.
 */
class InstallationIdProvider(private val store: SecureStore) {

    private var cached: String? = null

    @OptIn(ExperimentalUuidApi::class)
    fun get(): String {
        cached?.let { return it }
        val id = store.get(KEY) ?: Uuid.random().toString().also { store.put(KEY, it) }
        cached = id
        return id
    }

    companion object {
        const val KEY = "installation_id"
    }
}
