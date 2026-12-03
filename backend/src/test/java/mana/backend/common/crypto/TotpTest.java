package mana.backend.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Vectores de RFC 6238 (apéndice B, SHA-1), recortados a 6 dígitos. La app usa los mismos (SCRUM-72). */
class TotpTest {

    private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @ParameterizedTest(name = "t={0} → {1}")
    @DisplayName("RFC 6238: códigos de 6 dígitos con pasos de 30 s")
    @CsvSource({
        "59, 287082",
        "1111111109, 081804",
        "1111111111, 050471",
        "1234567890, 005924",
        "2000000000, 279037",
        "20000000000, 353130",
    })
    void rfc6238Vectors(long epochSeconds, String expected) {
        assertThat(Totp.code(SECRET, Totp.step(epochSeconds))).isEqualTo(expected);
    }

    @ParameterizedTest(name = "t={0} → {1}")
    @DisplayName("RFC 6238: códigos de 8 dígitos (los del apéndice B, sin recortar)")
    @CsvSource({
        "59, 94287082",
        "1111111109, 07081804",
        "1111111111, 14050471",
        "1234567890, 89005924",
        "2000000000, 69279037",
        "20000000000, 65353130",
    })
    void rfc6238EightDigits(long epochSeconds, String expected) {
        assertThat(Totp.code(SECRET, Totp.step(epochSeconds), 8)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"287082, 287082, true", "287082, 287083, false", "287082, 28708, false"})
    void matchesInConstantTime(String expected, String provided, boolean result) {
        assertThat(Totp.matches(expected, provided)).isEqualTo(result);
    }
}
