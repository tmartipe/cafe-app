package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mana.backend.TestcontainersConfiguration;
import mana.backend.model.UserRole;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** SCRUM-52: cerrar sesión (AUTH-R8), de punta a punta por HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LogoutFlowTest {

    private static final String PASSWORD = "una-contraseña-larga";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("AUTH-R8: revoca la sesión de ese dispositivo y el refresh deja de servir; las otras siguen")
    void logoutRevokesOnlyThatDevice() throws Exception {
        UUID user = customer();
        String phone = refreshToken(login(user));
        String tablet = refreshToken(login(user));

        HttpResponse<String> response = post("/auth/logout", phone);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(post("/auth/refresh", phone).statusCode()).isEqualTo(401);
        assertThat(post("/auth/refresh", tablet).statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForList("SELECT revoked_reason FROM device_session WHERE user_id = ? AND revoked_reason IS NOT NULL",
                String.class, user)).contains("LOGOUT");
    }

    @Test
    @DisplayName("Idempotente: repetir el logout o mandar un token desconocido responde 204")
    void idempotent() throws Exception {
        String token = refreshToken(login(customer()));

        assertThat(post("/auth/logout", token).statusCode()).isEqualTo(204);
        assertThat(post("/auth/logout", token).statusCode()).isEqualTo(204);
        assertThat(post("/auth/logout", "rt_no-existe").statusCode()).isEqualTo(204);
    }

    @Test
    @DisplayName("Reintento de un logout sin conexión con un token ya rotado: también cierra la sesión que lo reemplazó")
    void logoutWithRotatedToken() throws Exception {
        UUID user = customer();
        String original = refreshToken(login(user));
        String rotated = refreshToken(post("/auth/refresh", original));

        assertThat(post("/auth/logout", original).statusCode()).isEqualTo(204);

        assertThat(post("/auth/refresh", rotated).statusCode()).isEqualTo(401);
        List<String> active = jdbc.queryForList(
                "SELECT id::text FROM device_session WHERE user_id = ? AND revoked_at IS NULL", String.class, user);
        assertThat(active).isEmpty();
    }

    @Test
    @DisplayName("Sin refresh token → 400")
    void requiresRefreshToken() throws Exception {
        assertThat(send("/auth/logout", "{}").statusCode()).isEqualTo(400);
    }

    // ---------------------------------------------------------------- helpers

    private UUID customer() {
        UUID id = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(PASSWORD), id);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, 'Ana', now())", id);
        return id;
    }

    private HttpResponse<String> login(UUID user) throws Exception {
        String email = jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, user);
        return send("/auth/login", """
                {"email":"%s","password":"%s","device":{"installationId":"%s","platform":"android"}}
                """.formatted(email, PASSWORD, UUID.randomUUID()));
    }

    private static String refreshToken(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"refreshToken\":\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private HttpResponse<String> post(String path, String refreshToken) throws Exception {
        return send(path, "{\"refreshToken\":\"" + refreshToken + "\"}");
    }

    private HttpResponse<String> send(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1" + path))
                .header("Content-Type", "application/json")
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
