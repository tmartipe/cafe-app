package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mana.backend.TestcontainersConfiguration;
import mana.backend.model.UserRole;
import mana.backend.support.MutableClock;
import mana.backend.support.MutableClockConfig;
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

/** SCRUM-58: auth del staff en la API admin, X-BFF-Key, X-Forwarded-For y separación de las dos APIs. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, MutableClockConfig.class})
class AdminAuthFlowTest {

    private static final String BFF_KEY = "test-bff-key"; // src/test/resources/config/application.yml
    private static final String PASSWORD = "una-contraseña-larga";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired MutableClock clock;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() {
        clock.set(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        jdbc.update("DELETE FROM rate_limit_counter");
    }

    @Test
    @DisplayName("AUTH-R21: el staff inicia sesión y su access token sirve para GET /me")
    void staffLogin() throws Exception {
        UUID staff = user(UserRole.MANAGER, "Mara");
        jdbc.update("UPDATE app_user SET must_change_password = TRUE WHERE id = ?", staff);

        HttpResponse<String> login = adminLogin(emailOf(staff), PASSWORD, "190.0.2.10");

        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.body())
                .contains("\"role\":\"MANAGER\"")
                .contains("\"firstName\":\"Mara\"")
                .contains("\"mustChangePassword\":true")
                .contains("\"tokenType\":\"Bearer\"")
                .doesNotContain("memberSecret");
        HttpResponse<String> me = admin("GET", "/me", null, field(login, "accessToken"), BFF_KEY);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains("\"id\":\"" + staff + "\"").contains("\"email\":\"" + emailOf(staff) + "\"");
    }

    @Test
    @DisplayName("AUTH-R26: sin X-BFF-Key, o con una incorrecta, todo responde 401 sin dar el motivo")
    void requiresBffKey() throws Exception {
        UUID staff = user(UserRole.ADMIN, "Ana");
        String body = loginBody(emailOf(staff), PASSWORD);

        for (String key : new String[] {null, "otra-clave", ""}) {
            HttpResponse<String> response = admin("POST", "/auth/login", body, null, key);
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"AUTH_UNAUTHENTICATED\"").doesNotContain("BFF");
        }
        String accessToken = field(adminLogin(emailOf(staff), PASSWORD, null), "accessToken");
        assertThat(admin("GET", "/me", null, accessToken, null).statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("AUTH-R21: un socio recibe el mismo 401 que una contraseña incorrecta; una cuenta desactivada, 403")
    void rejectsCustomersAndDisabled() throws Exception {
        UUID customer = user(UserRole.CUSTOMER, "Cami");
        UUID disabled = user(UserRole.STAFF, "Dani");
        TestUsers.setStatus(jdbc, disabled, "DISABLED");

        HttpResponse<String> asCustomer = adminLogin(emailOf(customer), PASSWORD, null);
        HttpResponse<String> wrong = adminLogin(emailOf(disabled), "otra-contraseña", null);
        HttpResponse<String> blocked = adminLogin(emailOf(disabled), PASSWORD, null);

        assertThat(asCustomer.statusCode()).isEqualTo(401);
        assertThat(asCustomer.body()).contains("\"code\":\"AUTH_INVALID_CREDENTIALS\"");
        assertThat(wrong.statusCode()).isEqualTo(401);
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat(blocked.body()).contains("\"code\":\"AUTH_ACCOUNT_DISABLED\"");
    }

    @Test
    @DisplayName("P8: un token del admin no sirve en la API mobile, ni uno mobile en el admin, ni sus refresh tokens")
    void apisAreSeparated() throws Exception {
        UUID staff = user(UserRole.ADMIN, "Ana");
        UUID customer = user(UserRole.CUSTOMER, "Cami");
        HttpResponse<String> staffLogin = adminLogin(emailOf(staff), PASSWORD, null);
        HttpResponse<String> mobileLogin = mobile("/auth/login", """
                {"email":"%s","password":"%s","device":{"installationId":"%s","platform":"android"}}
                """.formatted(emailOf(customer), PASSWORD, UUID.randomUUID()), null);
        assertThat(mobileLogin.statusCode()).isEqualTo(200);

        assertThat(admin("GET", "/me", null, field(mobileLogin, "accessToken"), BFF_KEY).statusCode()).isEqualTo(401);
        assertThat(mobile("/auth/verify-email/resend", null, field(staffLogin, "accessToken")).statusCode()).isEqualTo(401);
        assertThat(mobile("/auth/refresh", refreshBody(field(staffLogin, "refreshToken")), null).statusCode()).isEqualTo(401);
        assertThat(admin("POST", "/auth/refresh", refreshBody(field(mobileLogin, "refreshToken")), null, BFF_KEY).statusCode())
                .isEqualTo(401);
    }

    @Test
    @DisplayName("AUTH-R23: el refresh rota los tokens; a las 12 h sin uso la sesión vence")
    void refreshAndIdleTimeout() throws Exception {
        UUID staff = user(UserRole.STAFF, "Sol");
        String refresh = field(adminLogin(emailOf(staff), PASSWORD, null), "refreshToken");

        clock.advance(Duration.ofHours(11));
        HttpResponse<String> rotated = admin("POST", "/auth/refresh", refreshBody(refresh), null, BFF_KEY);
        assertThat(rotated.statusCode()).isEqualTo(200);
        String next = field(rotated, "refreshToken");

        clock.advance(Duration.ofHours(12));
        HttpResponse<String> idle = admin("POST", "/auth/refresh", refreshBody(next), null, BFF_KEY);

        assertThat(idle.statusCode()).isEqualTo(401);
        assertThat(idle.body()).contains("\"code\":\"AUTH_REFRESH_INVALID\"");
        assertThat(jdbc.queryForList("SELECT revoked_reason FROM device_session WHERE user_id = ?", String.class, staff))
                .containsExactlyInAnyOrder("ROTATED", "IDLE_TIMEOUT");
    }

    @Test
    @DisplayName("AUTH-R23: a los 7 días del login vence aunque se haya usado")
    void maxLifetime() throws Exception {
        UUID staff = user(UserRole.STAFF, "Sol");
        String refresh = field(adminLogin(emailOf(staff), PASSWORD, null), "refreshToken");
        for (int i = 0; i < 20; i++) { // cada 11 h, nunca llega a 12 h sin uso
            clock.advance(Duration.ofHours(11));
            HttpResponse<String> response = admin("POST", "/auth/refresh", refreshBody(refresh), null, BFF_KEY);
            if (response.statusCode() != 200) {
                assertThat(Duration.ofHours(11L * (i + 1))).isGreaterThanOrEqualTo(Duration.ofDays(7));
                return;
            }
            refresh = field(response, "refreshToken");
        }
        throw new AssertionError("La sesión del staff no venció a los 7 días");
    }

    @Test
    @DisplayName("AUTH-R24: logout revoca el refresh token; es idempotente")
    void logout() throws Exception {
        UUID staff = user(UserRole.STAFF, "Sol");
        String refresh = field(adminLogin(emailOf(staff), PASSWORD, null), "refreshToken");

        assertThat(admin("POST", "/auth/logout", refreshBody(refresh), null, BFF_KEY).statusCode()).isEqualTo(204);
        assertThat(admin("POST", "/auth/logout", refreshBody(refresh), null, BFF_KEY).statusCode()).isEqualTo(204);
        assertThat(admin("POST", "/auth/refresh", refreshBody(refresh), null, BFF_KEY).statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("AUTH-R27: el límite de intentos usa la IP de X-Forwarded-For (con X-BFF-Key válida)")
    void rateLimitUsesForwardedIp() throws Exception {
        UUID staff = user(UserRole.STAFF, "Sol");
        String email = emailOf(staff);
        for (int i = 0; i < 5; i++) {
            assertThat(adminLogin(email, "otra-contraseña", "190.0.2.10").statusCode()).isEqualTo(401);
        }

        assertThat(adminLogin(email, PASSWORD, "190.0.2.10, 10.0.0.1").statusCode()).isEqualTo(429);
        assertThat(adminLogin(email, PASSWORD, "190.0.2.99").statusCode()).isEqualTo(200);
    }

    // ---------------------------------------------------------------- helpers

    private UUID user(UserRole role, String firstName) {
        UUID id = TestUsers.insert(jdbc, role);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(PASSWORD), id);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, ?, now())", id, firstName);
        return id;
    }

    private String emailOf(UUID id) {
        return jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, id);
    }

    private static String loginBody(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String refreshBody(String refreshToken) {
        return "{\"refreshToken\":\"" + refreshToken + "\"}";
    }

    private HttpResponse<String> adminLogin(String email, String password, String forwardedFor) throws Exception {
        HttpRequest.Builder request = builder("/api/admin/v1/auth/login")
                .header("Content-Type", "application/json")
                .header("X-BFF-Key", BFF_KEY)
                .POST(HttpRequest.BodyPublishers.ofString(loginBody(email, password)));
        if (forwardedFor != null) {
            request.header("X-Forwarded-For", forwardedFor);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> admin(String method, String path, String body, String bearer, String bffKey) throws Exception {
        HttpRequest.Builder request = builder("/api/admin/v1" + path)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        if (bffKey != null) request.header("X-BFF-Key", bffKey);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> mobile(String path, String body, String bearer) throws Exception {
        HttpRequest.Builder request = builder("/api/mobile/v1" + path)
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder builder(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static String field(HttpResponse<String> response, String name) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).as(name).isTrue();
        return matcher.group(1);
    }
}
