package mana.backend.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AUTH-NF3: los logs no contienen contraseñas, tokens, códigos ni member_secret")
class SensitiveDataMaskerTest {

    @Test
    void masksJsonFields() {
        String masked = SensitiveDataMasker.mask(
                "{\"email\":\"ana@example.com\",\"password\":\"s3creta!\",\"refreshToken\":\"rt_abc\","
                        + "\"memberSecret\":\"JBSWY3DP\",\"currentPassword\":\"vieja\",\"newPassword\":\"nueva\"}");

        assertThat(masked)
                .contains("\"email\":\"ana@example.com\"")
                .doesNotContain("s3creta!", "rt_abc", "JBSWY3DP", "vieja", "nueva")
                .contains("\"password\":\"***\"");
    }

    @Test
    void masksVerificationCodesButNotErrorCodes() {
        String masked = SensitiveDataMasker.mask("{\"code\":\"482913\"} → {\"code\":\"AUTH_CODE_INVALID\"}");

        assertThat(masked).doesNotContain("482913").contains("AUTH_CODE_INVALID");
    }

    @Test
    void masksKeyValuePairs() {
        assertThat(SensitiveDataMasker.mask("LoginRequest[email=ana@example.com, password=s3creta!]"))
                .isEqualTo("LoginRequest[email=ana@example.com, password=***]");
    }

    @Test
    void masksHeaders() {
        String masked = SensitiveDataMasker.mask(
                "Authorization: Bearer eyJhbGciOi.eyJzdWIiOi.firma X-BFF-Key: clave-del-bff");

        assertThat(masked).doesNotContain("eyJhbGciOi", "clave-del-bff")
                .contains("Authorization: Bearer ***")
                .contains("X-BFF-Key: ***");
    }

    @Test
    void masksLooseJwtsAndRefreshTokens() {
        String masked = SensitiveDataMasker.mask(
                "token emitido eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIwMTkzIn0.c2lnbmF0dXJl y rt_9f8e7d6c");

        assertThat(masked).doesNotContain("eyJhbGciOiJSUzI1NiJ9", "9f8e7d6c").contains("rt_***");
    }

    @Test
    void leavesNormalMessagesUntouched() {
        String message = "Socio 10234 sumó 12 puntos en la sucursal Centro";

        assertThat(SensitiveDataMasker.mask(message)).isEqualTo(message);
        assertThat(SensitiveDataMasker.mask(null)).isNull();
    }
}
