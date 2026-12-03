package mana.mobile.app.domain.card

/**
 * Datos de "Mi tarjeta" (PTS-R1, R1b): el QR y el código de caja se calculan en el teléfono con el `memberSecret` del
 * dispositivo, así funcionan sin conexión.
 */
class MemberCard(val memberId: String, val memberNumber: Long, val firstName: String, private val secret: ByteArray) {

    /** Contenido del QR en ese instante: `CAFE1:<memberId>:<totp>` (architecture.md §4). */
    fun payload(epochSeconds: Long): String = "$PREFIX:$memberId:${Totp.code(secret, Totp.step(epochSeconds))}"

    private val cashierKey: ByteArray by lazy { CashierCode.deriveKey(secret) }

    /** Código de caja de 8 dígitos en ese instante, sin espacios (architecture.md §4). */
    fun cashierCode(epochSeconds: Long): String = CashierCode.code(cashierKey, CashierCode.step(epochSeconds))

    override fun toString() = "MemberCard(memberNumber=$memberNumber)" // el secreto nunca va a los logs

    companion object {
        const val PREFIX = "CAFE1"
    }
}
