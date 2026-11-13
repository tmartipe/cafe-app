package mana.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import mana.backend.TestcontainersConfiguration;
import mana.backend.common.crypto.Secrets;
import mana.backend.exception.ApiException;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.IssuedTokens;
import mana.backend.model.UserRole;
import mana.backend.security.MemberSecretCipher;
import mana.backend.support.MutableClock;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@SpringBootTest
@Import({TestcontainersConfiguration.class, TokenServiceTest.ClockConfig.class})
class TokenServiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    @Autowired TokenService tokens;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired MemberSecretCipher cipher;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    private UUID customer;
    private DeviceInfo phone;

    @BeforeEach
    void setUp() {
        // El decoder valida el vencimiento con la hora real: el reloj de test arranca en "ahora".
        clock.set(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        customer = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        phone = new DeviceInfo(UUID.randomUUID(), ClientPlatform.ANDROID, "Pixel 8");
    }

    @Test
    @DisplayName("AUTH-R5: emite un access token JWT de 15 min, un refresh opaco y el member_secret cifrado")
    void issuesSession() {
        IssuedSession session = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);

        Jwt jwt = jwtDecoder.decode(session.tokens().accessToken());
        assertThat(jwt.getSubject()).isEqualTo(customer.toString());
        assertThat(jwt.getAudience()).containsExactly("mana-mobile");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(jwt.getClaimAsString("sid")).isEqualTo(session.sessionId().toString());
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(session.tokens().expiresInSeconds()).isEqualTo(900);
        assertThat(session.tokens().refreshToken()).startsWith("rt_").hasSizeLessThanOrEqualTo(512);

        assertThat(session.memberSecret()).hasSize(52).matches("^[A-Z2-7]+$");
        byte[] stored = jdbc.queryForObject(
                "SELECT member_secret_enc FROM device_session WHERE id = ?", byte[].class, session.sessionId());
        assertThat(Secrets.base32(cipher.decrypt(stored))).isEqualTo(session.memberSecret());

        String hash = jdbc.queryForObject(
                "SELECT refresh_hash FROM device_session WHERE id = ?", String.class, session.sessionId());
        assertThat(hash).isEqualTo(Secrets.sha256Hex(session.tokens().refreshToken()));
    }

    @Test
    @DisplayName("El member_secret es solo para socios: el staff en mobile no lo recibe")
    void staffHasNoMemberSecret() {
        UUID staff = TestUsers.insert(jdbc, UserRole.STAFF);

        IssuedSession session = tokens.issueMobileSession(staff, UserRole.STAFF, phone);

        assertThat(session.memberSecret()).isNull();
        assertThat(jwtDecoder.decode(session.tokens().accessToken()).getClaimAsString("role")).isEqualTo("STAFF");
    }

    @Test
    @DisplayName("AUTH-R25: un login nuevo desde la misma instalación revoca la sesión anterior; otras instalaciones siguen")
    void newLoginReplacesSessionOfSameInstallation() {
        IssuedSession first = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);
        IssuedSession tablet = tokens.issueMobileSession(customer, UserRole.CUSTOMER,
                new DeviceInfo(UUID.randomUUID(), ClientPlatform.IOS, null));

        IssuedSession second = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);

        assertThat(second.memberSecret()).isNotEqualTo(first.memberSecret());
        assertThat(revokedReason(first.sessionId())).isEqualTo("REPLACED");
        assertInvalid(first.tokens().refreshToken());
        assertThat(tokens.refresh(tablet.tokens().refreshToken())).isNotNull();
        assertThat(tokens.refresh(second.tokens().refreshToken())).isNotNull();
    }

    @Test
    @DisplayName("AUTH-R6: el refresh entrega un par nuevo, conserva el member_secret y extiende el vencimiento")
    void refreshRotates() {
        IssuedSession session = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);
        clock.advance(Duration.ofDays(10));

        IssuedTokens rotated = tokens.refresh(session.tokens().refreshToken());

        assertThat(rotated.refreshToken()).isNotEqualTo(session.tokens().refreshToken());
        assertThat(rotated.accessToken()).isNotEqualTo(session.tokens().accessToken());
        assertThat(revokedReason(session.sessionId())).isEqualTo("ROTATED");

        UUID next = jdbc.queryForObject(
                "SELECT replaced_by FROM device_session WHERE id = ?", UUID.class, session.sessionId());
        assertThat(jdbc.queryForObject("SELECT member_secret_enc = (SELECT member_secret_enc FROM device_session WHERE id = ?)"
                + " FROM device_session WHERE id = ?", Boolean.class, session.sessionId(), next)).isTrue();
        assertThat(jdbc.queryForObject("SELECT expires_at FROM device_session WHERE id = ?", OffsetDateTime.class, next)
                .toInstant()).isEqualTo(clock.instant().plus(Duration.ofDays(30)));
    }

    @Test
    @DisplayName("AUTH-R6: reusar un refresh ya rotado revoca toda la familia")
    void reuseRevokesFamily() {
        IssuedSession session = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);
        IssuedTokens rotated = tokens.refresh(session.tokens().refreshToken());
        clock.advance(Duration.ofSeconds(11)); // fuera de la gracia

        assertInvalid(session.tokens().refreshToken());

        // El par legítimo también queda revocado: quien robó el token y el dueño deben volver a iniciar sesión.
        assertInvalid(rotated.refreshToken());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM device_session WHERE user_id = ? AND revoked_at IS NULL", Integer.class, customer))
                .isZero();
    }

    @Test
    @DisplayName("Dentro de los 10 s de gracia, repetir el refresh (respuesta perdida) entrega otro par válido")
    void retryWithinGraceRotatesSuccessor() {
        IssuedSession session = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);
        IssuedTokens lost = tokens.refresh(session.tokens().refreshToken());
        clock.advance(Duration.ofSeconds(5));

        IssuedTokens retried = tokens.refresh(session.tokens().refreshToken());
        clock.advance(Duration.ofSeconds(11));

        assertThat(retried.refreshToken()).isNotEqualTo(lost.refreshToken());
        assertThat(tokens.refresh(retried.refreshToken())).isNotNull();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM device_session WHERE user_id = ? AND revoked_at IS NULL", Integer.class, customer))
                .isOne();
    }

    @Test
    @DisplayName("Un refresh vencido, desconocido o de un usuario deshabilitado responde AUTH_REFRESH_INVALID")
    void invalidRefreshTokens() {
        IssuedSession expired = tokens.issueMobileSession(customer, UserRole.CUSTOMER, phone);
        UUID disabledUser = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        IssuedSession disabled = tokens.issueMobileSession(disabledUser, UserRole.CUSTOMER,
                new DeviceInfo(UUID.randomUUID(), ClientPlatform.IOS, null));
        TestUsers.setStatus(jdbc, disabledUser, "DISABLED");

        assertInvalid("rt_no-existe");
        assertInvalid(disabled.tokens().refreshToken());
        clock.advance(Duration.ofDays(30));
        assertInvalid(expired.tokens().refreshToken());
    }

    private void assertInvalid(String refreshToken) {
        assertThatThrownBy(() -> tokens.refresh(refreshToken))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status().value()).isEqualTo(401);
                    assertThat(e.code()).isEqualTo("AUTH_REFRESH_INVALID");
                });
    }

    private String revokedReason(UUID sessionId) {
        return jdbc.queryForObject("SELECT revoked_reason FROM device_session WHERE id = ?", String.class, sessionId);
    }
}
