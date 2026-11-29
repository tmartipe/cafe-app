package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import mana.backend.TestcontainersConfiguration;
import mana.backend.model.UserRole;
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

/** SCRUM-44: login con email y contraseña (AUTH-R5, R7, R25), de punta a punta por HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LoginFlowTest {

    private static final String PASSWORD = "una-contraseña-larga";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void cleanCounters() {
        jdbc.update("DELETE FROM rate_limit_counter"); // todos los tests salen desde 127.0.0.1
    }

    @Test
    @DisplayName("AUTH-R5: con la contraseña correcta devuelve la sesión, sin importar mayúsculas en el email")
    void loginReturnsSession() throws Exception {
        UUID user = customer("Ana");

        HttpResponse<String> response = login(emailOf(user).toUpperCase(), PASSWORD, UUID.randomUUID());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("\"isNewAccount\":false")
                .contains("\"id\":\"" + user + "\"")
                .contains("\"firstName\":\"Ana\"")
                .contains("\"emailVerified\":false")
                .contains("\"tokenType\":\"Bearer\"")
                .containsPattern("\"memberSecret\":\"[A-Z2-7]{52}\"")
                .doesNotContain(PASSWORD);
    }

    @Test
    @DisplayName("Contraseña incorrecta, email inexistente, cuenta solo de Google o de staff: el mismo 401")
    void invalidCredentialsLookTheSame() throws Exception {
        UUID user = customer("Ana");
        UUID googleOnly = TestUsers.insert(jdbc, UserRole.CUSTOMER); // sin password_hash
        UUID staff = TestUsers.insert(jdbc, UserRole.ADMIN);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(PASSWORD), staff);

        List<HttpResponse<String>> responses = List.of(
                login(emailOf(user), "otra-contraseña", UUID.randomUUID()),
                login("nadie-" + UUID.randomUUID() + "@example.com", PASSWORD, UUID.randomUUID()),
                login(emailOf(googleOnly), PASSWORD, UUID.randomUUID()),
                login(emailOf(staff), PASSWORD, UUID.randomUUID()));

        for (HttpResponse<String> response : responses) {
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body())
                    .contains("\"code\":\"AUTH_INVALID_CREDENTIALS\"")
                    .contains("Email o contraseña incorrectos");
        }
    }

    @Test
    @DisplayName("AUTH-R7: 5 fallos en un minuto bloquean ese email (aun con la contraseña correcta); otro email sigue entrando")
    void rateLimitsFailedAttempts() throws Exception {
        UUID user = customer("Ana");
        UUID other = customer("Beto");

        for (int i = 0; i < 5; i++) {
            assertThat(login(emailOf(user), "otra-contraseña", UUID.randomUUID()).statusCode()).isEqualTo(401);
        }
        HttpResponse<String> blocked = login(emailOf(user), PASSWORD, UUID.randomUUID());

        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).contains("\"code\":\"RATE_LIMITED\"");
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();
        assertThat(login(emailOf(other), PASSWORD, UUID.randomUUID()).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("Los logins exitosos no cuentan para el límite")
    void successesDoNotCount() throws Exception {
        UUID user = customer("Ana");
        for (int i = 0; i < 7; i++) {
            assertThat(login(emailOf(user), PASSWORD, UUID.randomUUID()).statusCode()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("Cuenta desactivada: 403 con la contraseña correcta; con una incorrecta, el 401 de siempre")
    void disabledAccount() throws Exception {
        UUID user = customer("Ana");
        TestUsers.setStatus(jdbc, user, "DISABLED");

        HttpResponse<String> right = login(emailOf(user), PASSWORD, UUID.randomUUID());
        HttpResponse<String> wrong = login(emailOf(user), "otra-contraseña", UUID.randomUUID());

        assertThat(right.statusCode()).isEqualTo(403);
        assertThat(right.body()).contains("\"code\":\"AUTH_ACCOUNT_DISABLED\"");
        assertThat(wrong.statusCode()).isEqualTo(401);
    }

    @Test
    @DisplayName("AUTH-R25: un nuevo login desde la misma instalación reemplaza la sesión anterior")
    void sameInstallationReplacesSession() throws Exception {
        UUID user = customer("Ana");
        UUID installation = UUID.randomUUID();

        assertThat(login(emailOf(user), PASSWORD, installation).statusCode()).isEqualTo(200);
        assertThat(login(emailOf(user), PASSWORD, installation).statusCode()).isEqualTo(200);

        List<String> reasons = jdbc.queryForList(
                "SELECT coalesce(revoked_reason, 'ACTIVE') FROM device_session WHERE user_id = ? ORDER BY created_at, id",
                String.class, user);
        assertThat(reasons).containsExactly("REPLACED", "ACTIVE");
    }

    @Test
    @DisplayName("Datos inválidos → 400 por campo")
    void validation() throws Exception {
        HttpResponse<String> badEmail = post("""
                {"email":"no-es-un-email","password":"x","device":{"installationId":"%s","platform":"android"}}
                """.formatted(UUID.randomUUID()));

        assertThat(badEmail.statusCode()).isEqualTo(400);
        assertThat(badEmail.body()).contains("\"field\":\"email\"");
    }

    // ---------------------------------------------------------------- helpers

    private UUID customer(String firstName) {
        UUID id = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(PASSWORD), id);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, ?, now())", id, firstName);
        return id;
    }

    private String emailOf(UUID userId) {
        return jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, userId);
    }

    private HttpResponse<String> login(String email, String password, UUID installationId) throws Exception {
        return post("""
                {"email":"%s","password":"%s","device":{"installationId":"%s","platform":"android","model":"Pixel 8"}}
                """.formatted(email, password, installationId));
    }

    private HttpResponse<String> post(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
