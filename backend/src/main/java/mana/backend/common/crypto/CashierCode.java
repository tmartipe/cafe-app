package mana.backend.common.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.LongStream;

/**
 * Código de caja de 8 dígitos que rota cada 3 minutos (architecture.md §4, PTS-R1b). La app lo muestra debajo del QR
 * para tipearlo a mano cuando no se puede escanear, y el backend busca al socio solo con el código.
 *
 * <p>Se calcula con una clave derivada del {@code member_secret}, así no tiene relación con el TOTP del QR:
 * {@code cashier_key = HMAC-SHA1(member_secret, "mana-cashier-code-v1")} y
 * {@code código = TOTP(cashier_key, paso = 180 s, 8 dígitos)}.
 */
public final class CashierCode {

    public static final long STEP_SECONDS = 180;
    public static final int DIGITS = 8;
    /** Tolerancia para un reloj de teléfono adelantado: el paso siguiente se acepta en los últimos 30 s. */
    public static final long CLOCK_SKEW_SECONDS = 30;
    static final byte[] DERIVATION_LABEL = "mana-cashier-code-v1".getBytes(StandardCharsets.US_ASCII);

    private static final Pattern EIGHT_DIGITS = Pattern.compile("^[0-9]{8}$");
    private static final Pattern SEPARATORS = Pattern.compile("[\\s-]");

    private CashierCode() {}

    /** Clave del código de caja a partir del {@code member_secret} del dispositivo. */
    public static byte[] deriveKey(byte[] memberSecret) {
        return Totp.hmacSha1(memberSecret, DERIVATION_LABEL);
    }

    /** Paso del código de caja de un instante (segundos desde epoch / 180). */
    public static long step(long epochSeconds) {
        return Math.floorDiv(epochSeconds, STEP_SECONDS);
    }

    /** Código de 8 dígitos para ese paso, con la clave ya derivada. */
    public static String code(byte[] cashierKey, long step) {
        return Totp.code(cashierKey, step, DIGITS);
    }

    /**
     * Pasos que acepta el backend en ese instante: el actual y el anterior (validez máxima de 6 minutos) y, en los
     * últimos 30 s del actual, también el siguiente.
     */
    public static long[] acceptedSteps(long epochSeconds) {
        long current = step(epochSeconds);
        boolean nearNext = epochSeconds >= (current + 1) * STEP_SECONDS - CLOCK_SKEW_SECONDS;
        return LongStream.rangeClosed(current - 1, nearNext ? current + 1 : current).toArray();
    }

    /** Los 8 dígitos sin espacios ni guiones ("4829 1307" → "48291307"); vacío si no es un código de caja. */
    public static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String digits = SEPARATORS.matcher(raw.strip()).replaceAll("");
        return EIGHT_DIGITS.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
    }
}
