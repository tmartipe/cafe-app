package mana.mobile.app.domain.card

/**
 * Código de caja de 8 dígitos que rota cada 3 minutos (architecture.md §4, PTS-R1b). Se muestra debajo del QR para
 * dictarlo cuando no se puede escanear; el backend encuentra al socio solo con el código.
 *
 * `cashierKey = HMAC-SHA1(memberSecret, "mana-cashier-code-v1")` y `código = TOTP(cashierKey, 180 s, 8 dígitos)`.
 * Los vectores de [CashierCodeTest] son los mismos que usa el backend.
 */
object CashierCode {
    const val STEP_SECONDS = 180L
    const val DIGITS = 8
    private val DERIVATION_LABEL = "mana-cashier-code-v1".encodeToByteArray()

    /** Clave del código de caja a partir del `memberSecret` del dispositivo. */
    fun deriveKey(memberSecret: ByteArray): ByteArray = Hmac.sha1(memberSecret, DERIVATION_LABEL)

    fun step(epochSeconds: Long): Long = epochSeconds.floorDiv(STEP_SECONDS)

    /** Segundos que le quedan al código actual (1..180). */
    fun secondsLeft(epochSeconds: Long): Int = (STEP_SECONDS - epochSeconds.mod(STEP_SECONDS)).toInt()

    fun code(cashierKey: ByteArray, step: Long): String = Totp.code(cashierKey, step, DIGITS)

    /** "48291307" → "4829 1307", como se lee y se dicta. */
    fun format(code: String): String = if (code.length == DIGITS) "${code.substring(0, 4)} ${code.substring(4)}" else code

    /** "2:05": tiempo restante para mostrar junto a la barra. */
    fun formatSecondsLeft(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
