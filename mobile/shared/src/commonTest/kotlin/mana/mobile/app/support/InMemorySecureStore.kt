package mana.mobile.app.support

import mana.mobile.app.data.local.SecureStore

/** [SecureStore] en memoria para tests: Keystore y Keychain no existen en los tests de host. */
class InMemorySecureStore : SecureStore {
    val values = mutableMapOf<String, String>()

    override fun get(key: String): String? = values[key]

    override fun put(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }
}
