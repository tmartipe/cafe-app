package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import mana.backend.TestcontainersConfiguration;
import mana.backend.config.properties.AppConfigProperties;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.UserRole;
import mana.backend.security.GoogleIdTokenVerifier;
import mana.backend.service.TokenService;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** SCRUM-47 / AUTH-R3: login con Google, con idTokens firmados por una clave de prueba. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, GoogleLoginFlowTest.FakeGoogle.class})
class GoogleLoginFlowTest {

    static final String WEB_CLIENT_ID = "web-client.apps.googleusercontent.com";
    private static final String NONCE = "nonce-0123456789abcdef";

    /** "Google" de prueba: un par de claves propio en lugar de las JWKs reales. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FakeGoogle {
        static final RSAKey KEY;

        static {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                var pair = generator.generateKeyPair();
                KEY = new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey((RSAPrivateKey) pair.getPrivate())
                        .keyID("test-google").build();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Bean
        @Primary
        GoogleIdTokenVerifier testGoogleIdTokenVerifier() throws Exception {
            return GoogleIdTokenVerifier.withPublicKey(KEY.toRSAPublicKey(), List.of(WEB_CLIENT_ID, "ios-client"));
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired AppConfigProperties appConfig;
    @Autowired TokenService tokens;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("Primera vez con Google: crea la cuenta con el email verificado y sin contraseña; la segunda, entra a la misma")
    void createsAccountThenLogsIn() throws Exception {
        String sub = UUID.randomUUID().toString();
        String email = "nueva-" + sub + "@gmail.com";

        HttpResponse<String> first = login(token(sub, email, c -> {}));
        HttpResponse<String> second = login(token(sub, email.toUpperCase(), c -> {}));

        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(first.body())
                .contains("\"isNewAccount\":true")
                .contains("\"emailVerified\":true")
                .contains("\"firstName\":\"Ana\"")
                .containsPattern("\"memberSecret\":\"[A-Z2-7]{52}\"");
        Map<String, Object> user = userByEmail(email);
        assertThat(user.get("email_verified")).isEqualTo(true);
        assertThat(user.get("password_hash")).isNull();
        assertThat(user.get("terms_version")).isEqualTo(appConfig.terms().version());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_identity WHERE provider = 'GOOGLE' AND subject = ?",
                Integer.class, sub)).isOne();

        assertThat(second.statusCode()).isEqualTo(200);
        assertThat(second.body()).contains("\"isNewAccount\":false").contains("\"id\":\"" + user.get("id") + "\"");
    }

    @Test
    @DisplayName("AUTH-R3: con una cuenta verificada del mismo email, vincula Google y conserva la contraseña")
    void linksVerifiedAccount() throws Exception {
        UUID existing = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("UPDATE app_user SET email_verified = TRUE, password_hash = 'hash-existente' WHERE id = ?", existing);
        String email = emailOf(existing);
        String sub = UUID.randomUUID().toString();

        HttpResponse<String> response = login(token(sub, email, c -> {}));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"isNewAccount\":false").contains("\"id\":\"" + existing + "\"");
        assertThat(jdbc.queryForObject("SELECT user_id FROM auth_identity WHERE subject = ?", UUID.class, sub)).isEqualTo(existing);
        assertThat(userByEmail(email).get("password_hash")).isEqualTo("hash-existente");
    }

    @Test
    @DisplayName("AUTH-R3: con una cuenta SIN verificar, la reclama: verifica el email, borra la contraseña y revoca sus sesiones")
    void claimsUnverifiedAccount() throws Exception {
        UUID existing = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("UPDATE app_user SET password_hash = 'puesta-por-otro' WHERE id = ?", existing);
        IssuedSession previous = tokens.issueMobileSession(existing, UserRole.CUSTOMER,
                new DeviceInfo(UUID.randomUUID(), ClientPlatform.ANDROID, null));
        String email = emailOf(existing);

        HttpResponse<String> response = login(token(UUID.randomUUID().toString(), email, c -> {}));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"id\":\"" + existing + "\"").contains("\"emailVerified\":true");
        Map<String, Object> user = userByEmail(email);
        assertThat(user.get("email_verified")).isEqualTo(true);
        assertThat(user.get("password_hash")).isNull();
        assertThat(jdbc.queryForObject("SELECT revoked_reason FROM device_session WHERE id = ?", String.class, previous.sessionId()))
                .isEqualTo("ACCOUNT_CLAIMED");
    }

    @Test
    @DisplayName("Rechaza con 401 AUTH_OAUTH_TOKEN_INVALID: otro aud, otro nonce, email sin verificar, vencido, otro emisor o firma ajena")
    void rejectsInvalidTokens() throws Exception {
        String sub = UUID.randomUUID().toString();
        String email = "x-" + sub + "@gmail.com";
        List<String> invalid = List.of(
                token(sub, email, c -> c.audience(List.of("otra-app.apps.googleusercontent.com"))),
                token(sub, email, c -> c.claim("nonce", "otro-nonce-0123456789")),
                token(sub, email, c -> c.claim("email_verified", false)),
                token(sub, email, c -> c.issuedAt(Instant.now().minus(Duration.ofHours(2))).expiresAt(Instant.now().minus(Duration.ofHours(1)))),
                token(sub, email, c -> c.issuer("https://accounts.example.com")),
                "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxIn0.firma");

        for (String idToken : invalid) {
            HttpResponse<String> response = login(idToken);
            assertThat(response.statusCode()).as(idToken).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"AUTH_OAUTH_TOKEN_INVALID\"");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM auth_identity WHERE subject = ?", Integer.class, sub)).isZero();
    }

    @Test
    @DisplayName("Términos viejos → 422; cuenta desactivada → 403 AUTH_ACCOUNT_DISABLED")
    void termsAndDisabledAccount() throws Exception {
        String sub = UUID.randomUUID().toString();
        HttpResponse<String> outdated = post(body(token(sub, "t-" + sub + "@gmail.com", c -> {}), "2020-01"));

        UUID disabled = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        TestUsers.setStatus(jdbc, disabled, "DISABLED");
        HttpResponse<String> blocked = login(token(UUID.randomUUID().toString(), emailOf(disabled), c -> {}));

        assertThat(outdated.statusCode()).isEqualTo(422);
        assertThat(outdated.body()).contains("\"code\":\"AUTH_TERMS_OUTDATED\"");
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat(blocked.body()).contains("\"code\":\"AUTH_ACCOUNT_DISABLED\"");
    }

    // ---------------------------------------------------------------- helpers

    private static String token(String sub, String email, Consumer<JwtClaimsSet.Builder> customize) throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("https://accounts.google.com")
                .audience(List.of(WEB_CLIENT_ID))
                .subject(sub)
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .claim("email", email)
                .claim("email_verified", true)
                .claim("given_name", "Ana")
                .claim("nonce", NONCE);
        customize.accept(claims);
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(FakeGoogle.KEY)));
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims.build()))
                .getTokenValue();
    }

    private HttpResponse<String> login(String idToken) throws Exception {
        return post(body(idToken, appConfig.terms().version()));
    }

    private static String body(String idToken, String terms) {
        return """
                {"idToken":"%s","nonce":"%s","acceptedTermsVersion":"%s",
                 "device":{"installationId":"%s","platform":"android"}}
                """.formatted(idToken, NONCE, terms, UUID.randomUUID());
    }

    private HttpResponse<String> post(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1/auth/oauth/google"))
                .header("Content-Type", "application/json")
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private Map<String, Object> userByEmail(String email) {
        return jdbc.queryForMap(
                "SELECT id::text AS id, email_verified, password_hash, terms_version FROM app_user WHERE email = ?", email);
    }

    private String emailOf(UUID userId) {
        return jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, userId);
    }
}
