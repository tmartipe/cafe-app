package mana.backend.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SecretsTest {

    @Test
    void base32MatchesRfc4648VectorsWithoutPadding() {
        assertThat(Secrets.base32(bytes(""))).isEmpty();
        assertThat(Secrets.base32(bytes("f"))).isEqualTo("MY");
        assertThat(Secrets.base32(bytes("fo"))).isEqualTo("MZXQ");
        assertThat(Secrets.base32(bytes("foo"))).isEqualTo("MZXW6");
        assertThat(Secrets.base32(bytes("foob"))).isEqualTo("MZXW6YQ");
        assertThat(Secrets.base32(bytes("fooba"))).isEqualTo("MZXW6YTB");
        assertThat(Secrets.base32(bytes("foobar"))).isEqualTo("MZXW6YTBOI");
    }

    @Test
    void memberSecretFitsTheContract() {
        // openapi-mobile.yaml AuthSession.memberSecret: ^[A-Z2-7]+=*$, 52..64 caracteres
        assertThat(Secrets.base32(Secrets.randomBytes(32))).hasSize(52).matches("^[A-Z2-7]+=*$");
    }

    @Test
    void sha256Hex() {
        assertThat(Secrets.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }
}
