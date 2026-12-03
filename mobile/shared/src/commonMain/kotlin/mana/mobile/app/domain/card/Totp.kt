package mana.mobile.app.domain.card

/**
 * TOTP del código de socio (architecture.md §4): RFC 6238 sobre HOTP (RFC 4226) con HMAC-SHA1. Por defecto, 6 dígitos
 * y pasos de 30 segundos (el QR); el código de caja usa la variante de 8 dígitos ([CashierCode]). Sin dependencias: SHA-1 y HMAC están acá y se prueban con los vectores de RFC 3174, 2202 y 6238,
 * los mismos que usa el backend.
 */
object Totp {
    const val STEP_SECONDS = 30L
    const val DIGITS = 6

    fun step(epochSeconds: Long): Long = epochSeconds.floorDiv(STEP_SECONDS)

    /** Segundos que le quedan al código actual (1..30). */
    fun secondsLeft(epochSeconds: Long): Int = (STEP_SECONDS - epochSeconds.mod(STEP_SECONDS)).toInt()

    /** Código de [digits] dígitos (6 a 8, con ceros a la izquierda) para ese paso. */
    fun code(secret: ByteArray, step: Long, digits: Int = DIGITS): String {
        require(digits in 6..8) { "digits fuera de rango: $digits" }
        val counter = ByteArray(8) { i -> (step ushr (56 - 8 * i)).toByte() }
        val hash = Hmac.sha1(secret, counter)
        val offset = hash[hash.size - 1].toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        var modulus = 1
        repeat(digits) { modulus *= 10 }
        return (binary % modulus).toString().padStart(digits, '0')
    }
}

/** HMAC (RFC 2104) con SHA-1. */
object Hmac {
    private const val BLOCK = 64

    fun sha1(key: ByteArray, message: ByteArray): ByteArray {
        val k = (if (key.size > BLOCK) Sha1.digest(key) else key).copyOf(BLOCK)
        val inner = ByteArray(BLOCK) { (k[it].toInt() xor 0x36).toByte() } + message
        val outer = ByteArray(BLOCK) { (k[it].toInt() xor 0x5c).toByte() } + Sha1.digest(inner)
        return Sha1.digest(outer)
    }
}

/** SHA-1 (RFC 3174). Solo para HMAC-SHA1 del TOTP, donde sigue siendo seguro. */
object Sha1 {
    fun digest(message: ByteArray): ByteArray {
        var h0 = 0x67452301
        var h1 = 0xEFCDAB89.toInt()
        var h2 = 0x98BADCFE.toInt()
        var h3 = 0x10325476
        var h4 = 0xC3D2E1F0.toInt()

        val bitLength = message.size.toLong() * 8
        val paddedSize = ((message.size + 8) / 64 + 1) * 64
        val padded = message.copyOf(paddedSize)
        padded[message.size] = 0x80.toByte()
        for (i in 0 until 8) padded[paddedSize - 1 - i] = (bitLength ushr (8 * i)).toByte()

        val w = IntArray(80)
        for (chunk in 0 until paddedSize / 64) {
            for (i in 0 until 16) {
                val j = chunk * 64 + i * 4
                w[i] = ((padded[j].toInt() and 0xff) shl 24) or ((padded[j + 1].toInt() and 0xff) shl 16) or
                    ((padded[j + 2].toInt() and 0xff) shl 8) or (padded[j + 3].toInt() and 0xff)
            }
            for (i in 16 until 80) w[i] = (w[i - 3] xor w[i - 8] xor w[i - 14] xor w[i - 16]).rotateLeft(1)

            var a = h0
            var b = h1
            var c = h2
            var d = h3
            var e = h4
            for (i in 0 until 80) {
                val (f, k) = when {
                    i < 20 -> ((b and c) or (b.inv() and d)) to 0x5A827999
                    i < 40 -> (b xor c xor d) to 0x6ED9EBA1
                    i < 60 -> ((b and c) or (b and d) or (c and d)) to 0x8F1BBCDC.toInt()
                    else -> (b xor c xor d) to 0xCA62C1D6.toInt()
                }
                val temp = a.rotateLeft(5) + f + e + k + w[i]
                e = d
                d = c
                c = b.rotateLeft(30)
                b = a
                a = temp
            }
            h0 += a
            h1 += b
            h2 += c
            h3 += d
            h4 += e
        }
        val out = ByteArray(20)
        intArrayOf(h0, h1, h2, h3, h4).forEachIndexed { i, h ->
            for (j in 0 until 4) out[i * 4 + j] = (h ushr (24 - 8 * j)).toByte()
        }
        return out
    }
}

/** Base32 (RFC 4648), el formato en que el backend entrega el `memberSecret`. */
object Base32 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** @throws IllegalArgumentException si tiene caracteres fuera del alfabeto */
    fun decode(value: String): ByteArray {
        val clean = value.trimEnd('=').uppercase()
        val out = ArrayList<Byte>(clean.length * 5 / 8)
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            val v = ALPHABET.indexOf(ch)
            require(v >= 0) { "Carácter inválido en Base32" }
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                out.add((buffer ushr (bits - 8)).toByte())
                bits -= 8
            }
        }
        return out.toByteArray()
    }
}
