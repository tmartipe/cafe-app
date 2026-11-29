package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** SCRUM-61: cambio de contraseña del staff y bloqueo mientras sea obligatorio (AUTH-R10, R22). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AdminPasswordChangeFlowTest {

    private static final String BFF_KEY = "test-bff-key";
    private static final String INITIAL = "cambiar-en-el-primer-login";
    private static final String NEW = "una-contraseña-nueva-y-larga";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    private final HttpClient http = HttpClient.newHttpClient();
    private UUID admin;
    private String email;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM rate_limit_counter");
        admin = TestUsers.insert(jdbc, UserRole.ADMIN);
        jdbc.update("UPDATE app_user SET password_hash = ?, must_change_password = TRUE WHERE id = ?", passwords.encode(INITIAL), admin);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, 'Administrador', now())", admin);
        email = jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, admin);
    }

    @Test
    @DisplayName("AUTH-R22: con el cambio pendiente solo responden /me, el cambio y el logout; después, todo")
    void blockedUntilPasswordChanged() throws Exception {
        String access = field(login(INITIAL), "accessToken");

        HttpResponse<String> blocked = call("GET", "/members", null, access);
        assertThat(blocked.statusCode()).isEqualTo(403);
        assertThat(blocked.body()).contains("\"code\":\"AUTH_PASSWORD_CHANGE_REQUIRED\"");
        assertThat(call("GET", "/me", null, access).statusCode()).isEqualTo(200);

        HttpResponse<String> changed = call("POST", "/auth/password/change", changeBody(INITIAL, NEW), access);
        assertThat(changed.statusCode()).isEqualTo(200);
        String newAccess = field(changed, "accessToken");

        assertThat(call("GET", "/members", null, newAccess).statusCode()).isEqualTo(404); // ya no bloquea: la ruta no existe todavía
        assertThat(call("GET", "/me", null, newAccess).body()).contains("\"mustChangePassword\":false");
        assertThat(jdbc.queryForObject("SELECT must_change_password FROM app_user WHERE id = ?", Boolean.class, admin)).isFalse();
        assertThat(login(INITIAL).statusCode()).isEqualTo(401);
        assertThat(login(NEW).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("AUTH-R10: cambiar la contraseña revoca las otras sesiones y conserva la actual")
    void revokesOtherSessions() throws Exception {
        String otherRefresh = field(login(INITIAL), "refreshToken");
        String access = field(login(INITIAL), "accessToken");

        HttpResponse<String> changed = call("POST", "/auth/password/change", changeBody(INITIAL, NEW), access);

        assertThat(changed.statusCode()).isEqualTo(200);
        assertThat(post("/auth/refresh", "{\"refreshToken\":\"" + otherRefresh + "\"}").statusCode()).isEqualTo(401);
        assertThat(post("/auth/refresh", "{\"refreshToken\":\"" + field(changed, "refreshToken") + "\"}").statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForList("SELECT revoked_reason FROM device_session WHERE user_id = ? AND revoked_reason IS NOT NULL",
                String.class, admin)).contains("PASSWORD_CHANGED", "ROTATED");
    }

    @Test
    @DisplayName("Contraseña actual incorrecta → 422; la nueva igual a la actual → 422; corta → 400; 5 fallos → 429")
    void rejections() throws Exception {
        String access = field(login(INITIAL), "accessToken");

        HttpResponse<String> wrong = call("POST", "/auth/password/change", changeBody("otra-cosa", NEW), access);
        HttpResponse<String> reused = call("POST", "/auth/password/change", changeBody(INITIAL, INITIAL), access);
        HttpResponse<String> shortOne = call("POST", "/auth/password/change", changeBody(INITIAL, "corta"), access);

        assertThat(wrong.statusCode()).isEqualTo(422);
        assertThat(wrong.body()).contains("\"code\":\"AUTH_CURRENT_PASSWORD_INVALID\"");
        assertThat(reused.statusCode()).isEqualTo(422);
        assertThat(reused.body()).contains("\"code\":\"AUTH_PASSWORD_REUSED\"");
        assertThat(shortOne.statusCode()).isEqualTo(400);
        assertThat(shortOne.body()).contains("\"field\":\"newPassword\"");

        for (int i = 0; i < 4; i++) {
            assertThat(call("POST", "/auth/password/change", changeBody("otra-cosa", NEW), access).statusCode()).isEqualTo(422);
        }
        assertThat(call("POST", "/auth/password/change", changeBody(INITIAL, NEW), access).statusCode()).isEqualTo(429);
    }

    @Test
    @DisplayName("Sin bearer → 401")
    void requiresBearer() throws Exception {
        assertThat(post("/auth/password/change", changeBody(INITIAL, NEW)).statusCode()).isEqualTo(401);
    }

    // ---------------------------------------------------------------- helpers

    private static String changeBody(String current, String next) {
        return "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}";
    }

    private HttpResponse<String> login(String password) throws Exception {
        return post("/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return call("POST", path, body, null);
    }

    private HttpResponse<String> call(String method, String path, String body, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/admin/v1" + path))
                .header("X-BFF-Key", BFF_KEY)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String field(HttpResponse<String> response, String name) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).as(name).isTrue();
        return matcher.group(1);
    }
}
