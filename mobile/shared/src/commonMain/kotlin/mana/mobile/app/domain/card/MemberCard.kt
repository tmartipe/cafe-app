package mana.mobile.app.domain.card

/**
 * Datos de "Mi tarjeta" (PTS-R1): el código del QR se calcula en el teléfono con el `memberSecret` del dispositivo,
 * así funciona sin conexión.
 */
class MemberCard(val memberId: String, val memberNumber: Long, val firstName: String, private val secret: ByteArray) {

    /** Contenido del QR en ese instante: `CAFE1:<memberId>:<totp>` (architecture.md §4). */
    fun payload(epochSeconds: Long): String = "$PREFIX:$memberId:${Totp.code(secret, Totp.step(epochSeconds))}"

    override fun toString() = "MemberCard(memberNumber=$memberNumber)" // el secreto nunca va a los logs

    companion object {
        const val PREFIX = "CAFE1"
    }
}
