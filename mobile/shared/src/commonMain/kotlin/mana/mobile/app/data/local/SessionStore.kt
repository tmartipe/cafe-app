package mana.mobile.app.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Datos del socio que la app necesita sin conexión (subconjunto de `MemberSummary`). */
@Serializable
data class SessionUser(
    val id: String,
    val memberNumber: Long,
    val firstName: String,
    val emailVerified: Boolean,
)

/** Sesión persistida. El `memberSecret` se guarda una sola vez, al iniciar sesión, y no cambia al refrescar. */
@Serializable
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val memberSecret: String?,
    val user: SessionUser,
) {
    override fun toString() = "StoredSession(user=${user.id})" // AUTH-NF3
}

/** Guarda la sesión entera como un único valor del [SecureStore], así nunca queda a medio escribir. */
class SessionStore(private val secureStore: SecureStore) {

    private val json = Json { ignoreUnknownKeys = true }

    fun load(): StoredSession? {
        val raw = secureStore.get(KEY) ?: return null
        return try {
            json.decodeFromString(StoredSession.serializer(), raw)
        } catch (e: SerializationException) {
            secureStore.remove(KEY) // formato viejo o dañado: se pide iniciar sesión de nuevo
            null
        } catch (e: IllegalArgumentException) {
            secureStore.remove(KEY)
            null
        }
    }

    fun save(session: StoredSession) {
        secureStore.put(KEY, json.encodeToString(StoredSession.serializer(), session))
    }

    fun clear() {
        secureStore.remove(KEY)
    }

    companion object {
        const val KEY = "session.v1"
    }
}
