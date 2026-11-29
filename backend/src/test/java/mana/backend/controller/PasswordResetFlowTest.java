package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mana.backend.TestcontainersConfiguration;
import mana.backend.model.AuthProvider;
import mana.backend.model.UserRole;
import mana.backend.repository.AuthIdentityRepository;
import mana.backend.support.CapturingMailSender;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** SCRUM-50: recuperación de contraseña (AUTH-R9, R9b, R10), de punta a punta por HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class PasswordResetFlowTest {

    private static final String OLD_PASSWORD = "la-contraseña-vieja";
    private static final String NEW_PASSWORD = "la-contraseña-nueva";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired CapturingMailSender mail;
    @Autowired AuthIdentityRepository identities;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void cleanCounters() {
        jdbc.update("DELETE FROM rate_limit_counter"); // todos los tests salen desde 127.0.0.1
    }

    @Test
    @DisplayName("AUTH-R9/R10: código por email → resetToken → contraseña nueva; se cierran todas las sesiones")
    void fullFlow() throws Exception {
        UUID user = customerWithPassword();
        String email = emailOf(user);
        HttpResponse<String> previous = login(email, OLD_PASSWORD);
        assertThat(previous.statusCode()).isEqualTo(200);
        String refreshToken = field(previous.body(), "refreshToken");

        assertThat(post("/auth/password/forgot", "{\"email\":\"" + email.toUpperCase() + "\"}").statusCode()).isEqualTo(202);
        String code = awaitCode(email);

        HttpResponse<String> wrong = post("/auth/password/reset/verify", verifyBody(email, otherCode(code)));
        HttpResponse<String> verified = post("/auth/password/reset/verify", verifyBody(email, code));
        assertThat(wrong.statusCode()).isEqualTo(422);
        assertThat(wrong.body()).contains("\"code\":\"AUTH_CODE_INVALID\"");
        assertThat(verified.statusCode()).isEqualTo(200);
        assertThat(verified.body()).contains("\"expiresIn\":600");
        String resetToken = field(verified.body(), "resetToken");

        HttpResponse<String> reset = post("/auth/password/reset", resetBody(resetToken, NEW_PASSWORD));
        HttpResponse<String> reused = post("/auth/password/reset", resetBody(resetToken, "otra-contraseña-más"));

        assertThat(reset.statusCode()).isEqualTo(204);
        assertThat(reused.statusCode()).isEqualTo(422);
        assertThat(reused.body()).contains("\"code\":\"AUTH_RESET_TOKEN_INVALID\"");
        assertThat(jdbc.queryForList("SELECT revoked_reason FROM device_session WHERE user_id = ?", String.class, user))
                .containsOnly("PASSWORD_RESET");
        assertThat(post("/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}").statusCode()).isEqualTo(401);
        assertThat(login(email, OLD_PASSWORD).statusCode()).isEqualTo(401);
        assertThat(login(email, NEW_PASSWORD).statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT email_verified FROM app_user WHERE id = ?", Boolean.class, user))
                .as("recibir el código demuestra ser dueño del email").isTrue();
    }

    @Test
    @DisplayName("AUTH-R9: un email inexistente o de staff recibe el mismo 202 y no se manda nada")
    void unknownEmailLooksTheSame() throws Exception {
        String unknown = "nadie-" + UUID.randomUUID() + "@example.com";
        UUID staff = TestUsers.insert(jdbc, UserRole.ADMIN);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(OLD_PASSWORD), staff);

        assertThat(post("/auth/password/forgot", "{\"email\":\"" + unknown + "\"}").statusCode()).isEqualTo(202);
        assertThat(post("/auth/password/forgot", "{\"email\":\"" + emailOf(staff) + "\"}").statusCode()).isEqualTo(202);
        HttpResponse<String> verify = post("/auth/password/reset/verify", verifyBody(unknown, "123456"));

        Thread.sleep(500);
        assertThat(mail.sentTo(unknown)).isEmpty();
        assertThat(mail.sentTo(emailOf(staff))).isEmpty();
        assertThat(verify.statusCode()).isEqualTo(422);
        assertThat(verify.body()).contains("\"code\":\"AUTH_CODE_INVALID\"");
    }

    @Test
    @DisplayName("AUTH-R9b: una cuenta solo de Google recibe un email que lo explica, no un código")
    void socialOnlyAccount() throws Exception {
        UUID user = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        identities.link(AuthProvider.GOOGLE, UUID.randomUUID().toString(), user);
        String email = emailOf(user);

        assertThat(post("/auth/password/forgot", "{\"email\":\"" + email + "\"}").statusCode()).isEqualTo(202);

        await().atMost(Duration.ofSeconds(10)).until(() -> !mail.sentTo(email).isEmpty());
        assertThat(mail.sentTo(email).getFirst().getSubject()).isEqualTo("Tu cuenta usa Google para iniciar sesión");
        assertThat(mail.lastCodeFor(email)).isEmpty();
        assertThat(post("/auth/password/reset/verify", verifyBody(email, "123456")).statusCode()).isEqualTo(422);
    }

    @Test
    @DisplayName("Un pedido por minuto por email: el segundo da 429 con Retry-After")
    void forgotIsRateLimited() throws Exception {
        String email = emailOf(customerWithPassword());

        assertThat(post("/auth/password/forgot", "{\"email\":\"" + email + "\"}").statusCode()).isEqualTo(202);
        HttpResponse<String> again = post("/auth/password/forgot", "{\"email\":\"" + email + "\"}");

        assertThat(again.statusCode()).isEqualTo(429);
        assertThat(again.headers().firstValue("Retry-After")).isPresent();
    }

    @Test
    @DisplayName("El resetToken tiene que ser uno emitido para la recuperación: un access token o basura dan 422")
    void rejectsForeignTokens() throws Exception {
        UUID user = customerWithPassword();
        String accessToken = accessToken(login(emailOf(user), OLD_PASSWORD));

        for (String token : new String[] {accessToken, "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxIn0.firma", "x"}) {
            HttpResponse<String> response = post("/auth/password/reset", resetBody(token, NEW_PASSWORD));
            assertThat(response.statusCode()).isEqualTo(422);
            assertThat(response.body()).contains("\"code\":\"AUTH_RESET_TOKEN_INVALID\"");
        }
        assertThat(login(emailOf(user), OLD_PASSWORD).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("La contraseña nueva respeta la política: menos de 8 caracteres → 400")
    void newPasswordPolicy() throws Exception {
        HttpResponse<String> response = post("/auth/password/reset", resetBody("cualquiera", "corta"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"field\":\"newPassword\"");
    }

    // ---------------------------------------------------------------- helpers

    private UUID customerWithPassword() {
        UUID id = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(OLD_PASSWORD), id);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, 'Ana', now())", id);
        return id;
    }

    private String emailOf(UUID userId) {
        return jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, userId);
    }

    private String awaitCode(String email) {
        return await().atMost(Duration.ofSeconds(10)).until(() -> mail.lastCodeFor(email), Optional::isPresent).orElseThrow();
    }

    private static String otherCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private static String verifyBody(String email, String code) {
        return "{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}";
    }

    private static String resetBody(String token, String password) {
        return "{\"resetToken\":\"" + token + "\",\"newPassword\":\"" + password + "\"}";
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        return post("/auth/login", """
                {"email":"%s","password":"%s","device":{"installationId":"%s","platform":"android"}}
                """.formatted(email, password, UUID.randomUUID()));
    }

    private static String accessToken(HttpResponse<String> login) {
        assertThat(login.statusCode()).isEqualTo(200);
        return field(login.body(), "accessToken");
    }

    private static String field(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(json);
        assertThat(matcher.find()).as(name).isTrue();
        return matcher.group(1);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return http.send(base(path).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder base(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1" + path))
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android");
    }
}
