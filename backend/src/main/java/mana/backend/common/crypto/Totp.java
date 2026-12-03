package mana.backend.common.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * TOTP (RFC 6238 sobre HOTP de RFC 4226, HMAC-SHA1). Por defecto, 6 dígitos con pasos de 30 segundos: el código del
 * QR de socio (architecture.md §4). El código de caja usa la variante de 8 dígitos ({@link CashierCode}). La app tiene
 * su propia implementación con los mismos vectores.
 */
public final class Totp {

    public static final long STEP_SECONDS = 30;
    public static final int DIGITS = 6;

    private Totp() {}

    /** Paso TOTP de un instante (segundos desde epoch / 30). */
    public static long step(long epochSeconds) {
        return Math.floorDiv(epochSeconds, STEP_SECONDS);
    }

    /** Código de 6 dígitos (con ceros a la izquierda) para ese paso. */
    public static String code(byte[] secret, long step) {
        return code(secret, step, DIGITS);
    }

    /** Código de {@code digits} dígitos (6 a 8, con ceros a la izquierda) para ese paso. */
    public static String code(byte[] secret, long step, int digits) {
        if (digits < 6 || digits > 8) {
            throw new IllegalArgumentException("digits fuera de rango: " + digits);
        }
        byte[] hash = hmacSha1(secret, ByteBuffer.allocate(Long.BYTES).putLong(step).array());
        int offset = hash[hash.length - 1] & 0x0f;
        int binary = ((hash[offset] & 0x7f) << 24)
                | ((hash[offset + 1] & 0xff) << 16)
                | ((hash[offset + 2] & 0xff) << 8)
                | (hash[offset + 3] & 0xff);
        int modulus = (int) Math.pow(10, digits);
        return String.format("%0" + digits + "d", binary % modulus);
    }

    /** HMAC-SHA1 de {@code message} con {@code key}. */
    static byte[] hmacSha1(byte[] key, byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            return mac.doFinal(message);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 no disponible", e);
        }
    }

    /** Comparación en tiempo constante de dos códigos. */
    public static boolean matches(String expected, String provided) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), provided.getBytes(StandardCharsets.US_ASCII));
    }
}
