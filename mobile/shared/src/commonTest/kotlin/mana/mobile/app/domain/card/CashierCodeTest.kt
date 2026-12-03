package mana.mobile.app.domain.card

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * SCRUM-75: código de caja de 8 dígitos (PTS-R1b). Los vectores son los mismos que `CashierCodeTest.java` del backend:
 * si cambian acá, cambian allá.
 */
class CashierCodeTest {

    private val secret = "12345678901234567890".encodeToByteArray()

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test
    fun totpEightDigitsMatchesRfc6238() {
        val vectors = mapOf(
            59L to "94287082",
            1111111109L to "07081804",
            1111111111L to "14050471",
            1234567890L to "89005924",
            2000000000L to "69279037",
            20000000000L to "65353130",
        )
        vectors.forEach { (time, code) -> assertEquals(code, Totp.code(secret, Totp.step(time), 8), "t=$time") }
    }

    @Test
    fun derivesTheSameKeyAsTheBackend() {
        assertEquals("55af5d9d0d6f1d05458e1e0efb01335243806d90", hex(CashierCode.deriveKey(secret)))
    }

    @Test
    fun codesMatchTheBackendVectors() {
        val key = CashierCode.deriveKey(secret)
        val vectors = mapOf(
            0L to "43936560",
            179L to "43936560",
            180L to "91859489",
            1111111111L to "99607401",
            1765000000L to "05925691",
            20000000000L to "09583332",
        )
        vectors.forEach { (time, code) -> assertEquals(code, CashierCode.code(key, CashierCode.step(time)), "t=$time") }
    }

    @Test
    fun countsDownThreeMinutes() {
        assertEquals(180, CashierCode.secondsLeft(180))
        assertEquals(1, CashierCode.secondsLeft(359))
        assertEquals("3:00", CashierCode.formatSecondsLeft(180))
        assertEquals("2:05", CashierCode.formatSecondsLeft(125))
        assertEquals("0:09", CashierCode.formatSecondsLeft(9))
    }

    @Test
    fun formatsInGroupsOfFour() {
        assertEquals("4829 1307", CashierCode.format("48291307"))
    }

    @Test
    fun memberCardShowsTheCashierCode() {
        val card = MemberCard("0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b", 10234, "Ana", secret)

        assertEquals("99607401", card.cashierCode(1111111111))
        assertEquals(card.cashierCode(180), card.cashierCode(359))
    }
}
