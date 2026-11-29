package mana.mobile.app.domain.card

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** SCRUM-72: SHA-1, HMAC y TOTP propios contra los vectores de los RFC (los mismos que usa el backend). */
class TotpTest {

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test
    fun sha1MatchesRfc3174() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", hex(Sha1.digest(ByteArray(0))))
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", hex(Sha1.digest("abc".encodeToByteArray())))
        assertEquals(
            "84983e441c3bd26ebaae4aa1f95129e5e54670f1",
            hex(Sha1.digest("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray())),
        )
    }

    @Test
    fun hmacSha1MatchesRfc2202() {
        assertEquals("b617318655057264e28bc0b6fb378c8ef146be00", hex(Hmac.sha1(ByteArray(20) { 0x0b }, "Hi There".encodeToByteArray())))
        assertEquals(
            "effcdf6ae5eb2fa2d27416d5f184df9c259a7c79",
            hex(Hmac.sha1("Jefe".encodeToByteArray(), "what do ya want for nothing?".encodeToByteArray())),
        )
        assertEquals(
            "aa4ae5e15272d00e95705637ce8a3b55ed402112",
            hex(Hmac.sha1(ByteArray(80) { 0xaa.toByte() }, "Test Using Larger Than Block-Size Key - Hash Key First".encodeToByteArray())),
        )
    }

    @Test
    fun totpMatchesRfc6238() {
        val secret = "12345678901234567890".encodeToByteArray()
        val vectors = mapOf(
            59L to "287082",
            1111111109L to "081804",
            1111111111L to "050471",
            1234567890L to "005924",
            2000000000L to "279037",
            20000000000L to "353130",
        )
        vectors.forEach { (time, code) -> assertEquals(code, Totp.code(secret, Totp.step(time)), "t=$time") }
    }

    @Test
    fun secondsLeftCountsDownTheStep() {
        assertEquals(30, Totp.secondsLeft(60))
        assertEquals(1, Totp.secondsLeft(89))
        assertEquals(Totp.step(60), Totp.step(89))
    }

    @Test
    fun base32DecodesTheBackendFormat() {
        assertContentEquals("foobar".encodeToByteArray(), Base32.decode("MZXW6YTBOI======"))
        assertContentEquals("foobar".encodeToByteArray(), Base32.decode("MZXW6YTBOI"))
        assertFailsWith<IllegalArgumentException> { Base32.decode("no-es-base32") }
    }

    @Test
    fun memberCardPayloadHasTheContractFormat() {
        val card = MemberCard("0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b", 10234, "Ana", "12345678901234567890".encodeToByteArray())

        assertEquals("CAFE1:0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b:287082", card.payload(59))
        assertTrue(!card.toString().contains("1234567890"), "el secreto no va a los logs")
    }
}
