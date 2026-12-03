package mana.backend.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Código de caja de 8 dígitos (PTS-R1b, architecture.md §4). Los vectores de derivación y de código son los mismos
 * que usa la app en {@code CashierCodeTest.kt}: si cambian acá, cambian allá.
 */
class CashierCodeTest {

    private static final byte[] SECRET = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    @DisplayName("cashier_key = HMAC-SHA1(member_secret, \"mana-cashier-code-v1\")")
    void derivesKey() {
        assertThat(HexFormat.of().formatHex(CashierCode.deriveKey(SECRET)))
                .isEqualTo("55af5d9d0d6f1d05458e1e0efb01335243806d90");
    }

    @ParameterizedTest(name = "t={0} → {1}")
    @DisplayName("TOTP de 8 dígitos y 180 s con la clave derivada")
    @CsvSource({
        "0, 43936560",
        "179, 43936560",
        "180, 91859489",
        "1111111111, 99607401",
        "1765000000, 05925691",
        "20000000000, 09583332",
    })
    void codes(long epochSeconds, String expected) {
        byte[] key = CashierCode.deriveKey(SECRET);
        assertThat(CashierCode.code(key, CashierCode.step(epochSeconds))).isEqualTo(expected);
    }

    @Test
    @DisplayName("Ventana: paso actual y anterior; el siguiente solo en los últimos 30 s")
    void acceptedSteps() {
        // paso 5 = [900, 1080)
        assertThat(CashierCode.acceptedSteps(900)).containsExactly(4, 5);
        assertThat(CashierCode.acceptedSteps(1049)).containsExactly(4, 5);
        assertThat(CashierCode.acceptedSteps(1050)).containsExactly(4, 5, 6);
        assertThat(CashierCode.acceptedSteps(1079)).containsExactly(4, 5, 6);
    }

    @ParameterizedTest(name = "\"{0}\" → {1}")
    @CsvSource(value = {
        "48291307, 48291307",
        "'4829 1307', 48291307",
        "' 4829-1307 ', 48291307",
        "4829130, ",
        "482913071, ",
        "10234, ",
        "CAFE1:abc:123456, ",
        "'4829 13O7', ",
    })
    void normalize(String raw, String expected) {
        assertThat(CashierCode.normalize(raw).orElse(null)).isEqualTo(expected);
    }
}
