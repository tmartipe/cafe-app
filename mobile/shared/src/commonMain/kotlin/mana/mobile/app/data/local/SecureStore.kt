package mana.mobile.app.data.local

/**
 * Almacenamiento cifrado de valores chicos (tokens, `member_secret`, `installationId`) — design.md, Mobile.
 * Android: clave AES de Android Keystore. iOS: Keychain con
 * `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`. Nada de esto sale del dispositivo ni entra en backups.
 *
 * Las operaciones son síncronas y rápidas; se llaman desde corrutinas, nunca en un loop de UI.
 */
interface SecureStore {
    /** Valor guardado, o `null` si no existe o ya no se puede descifrar (por ejemplo, tras restaurar un backup). */
    fun get(key: String): String?

    fun put(key: String, value: String)

    fun remove(key: String)
}
