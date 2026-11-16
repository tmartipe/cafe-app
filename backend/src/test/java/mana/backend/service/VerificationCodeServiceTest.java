package mana.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import mana.backend.TestcontainersConfiguration;
import mana.backend.exception.ApiException;
import mana.backend.model.UserRole;
import mana.backend.model.VerificationPurpose;
import mana.backend.support.MutableClock;
import mana.backend.support.MutableClockConfig;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** AUTH-R2: vencimiento, intentos e invalidación de los códigos de 6 dígitos. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, MutableClockConfig.class})
class VerificationCodeServiceTest {

    @Autowired VerificationCodeService codes;
    @Autowired EmailVerificationService emailVerification;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    private UUID user;

    @BeforeEach
    void setUp() {
        clock.set(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        user = TestUsers.insert(jdbc, UserRole.CUSTOMER);
    }

    @Test
    @DisplayName("Un código vale una sola vez")
    void codeIsSingleUse() {
        String code = codes.issue(user, VerificationPurpose.VERIFY_EMAIL);

        codes.verify(user, VerificationPurpose.VERIFY_EMAIL, code);

        assertRejected(code, "AUTH_CODE_EXPIRED"); // ya no hay código vigente
    }

    @Test
    @DisplayName("Vence a los 30 minutos")
    void expiresAfter30Minutes() {
        String code = codes.issue(user, VerificationPurpose.VERIFY_EMAIL);
        clock.advance(Duration.ofMinutes(30));

        assertRejected(code, "AUTH_CODE_EXPIRED");
    }

    @Test
    @DisplayName("Admite 5 intentos: el quinto fallo y cualquier intento posterior dan ATTEMPTS_EXCEEDED")
    void fiveAttempts() {
        String code = codes.issue(user, VerificationPurpose.VERIFY_EMAIL);
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 4; i++) {
            assertRejected(wrong, "AUTH_CODE_INVALID");
        }
        assertRejected(wrong, "AUTH_CODE_ATTEMPTS_EXCEEDED");
        assertRejected(code, "AUTH_CODE_ATTEMPTS_EXCEEDED"); // ni el correcto: hay que pedir otro
    }

    @Test
    @DisplayName("Emitir un código nuevo invalida el anterior")
    void newCodeInvalidatesPrevious() {
        String first = codes.issue(user, VerificationPurpose.VERIFY_EMAIL);
        String second = codes.issue(user, VerificationPurpose.VERIFY_EMAIL);

        if (!first.equals(second)) {
            assertRejected(first, "AUTH_CODE_INVALID");
        }
        assertThatCode(() -> codes.verify(user, VerificationPurpose.VERIFY_EMAIL, second)).doesNotThrowAnyException();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM verification_code WHERE user_id = ? AND consumed_at IS NULL", Integer.class, user)).isZero();
    }

    @Test
    @DisplayName("Los propósitos no se mezclan: un código de recuperación no verifica el email")
    void purposesAreIndependent() {
        String reset = codes.issue(user, VerificationPurpose.RESET_PASSWORD);

        assertRejected(reset, "AUTH_CODE_EXPIRED");
        assertThatCode(() -> codes.verify(user, VerificationPurpose.RESET_PASSWORD, reset)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("AUTH-R2: sin email verificado, las operaciones de valor responden 403 AUTH_EMAIL_NOT_VERIFIED")
    void guardRequiresVerifiedEmail() {
        assertThatThrownBy(() -> emailVerification.requireVerified(user))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status().value()).isEqualTo(403);
                    assertThat(e.code()).isEqualTo("AUTH_EMAIL_NOT_VERIFIED");
                });

        emailVerification.verify(user, codes.issue(user, VerificationPurpose.VERIFY_EMAIL));

        assertThatCode(() -> emailVerification.requireVerified(user)).doesNotThrowAnyException();
    }

    private void assertRejected(String code, String expected) {
        assertThatThrownBy(() -> codes.verify(user, VerificationPurpose.VERIFY_EMAIL, code))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status().value()).isEqualTo(422);
                    assertThat(e.code()).isEqualTo(expected);
                });
    }
}
