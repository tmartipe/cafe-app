package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import mana.backend.TestcontainersConfiguration;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.UserRole;
import mana.backend.service.TokenService;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AuthControllerTest {

    @Value("${local.server.port}")
    int port;

    @Autowired TokenService tokens;
    @Autowired JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private IssuedSession session;

    @BeforeEach
    void setUp() {
        UUID user = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        session = tokens.issueMobileSession(user, UserRole.CUSTOMER,
                new DeviceInfo(UUID.randomUUID(), ClientPlatform.ANDROID, "Pixel 8"));
    }

    @Test
    @DisplayName("POST /auth/refresh sin bearer devuelve un TokenPair nuevo")
    void refreshReturnsTokenPair() throws Exception {
        HttpResponse<String> response = refresh("{\"refreshToken\":\"" + session.tokens().refreshToken() + "\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .contains("\"accessToken\":\"eyJ")
                .contains("\"refreshToken\":\"rt_")
                .contains("\"tokenType\":\"Bearer\"")
                .contains("\"expiresIn\":900")
                .doesNotContain(session.tokens().refreshToken())
                .doesNotContain("memberSecret");
    }

    @Test
    @DisplayName("Un refresh inválido responde 401 AUTH_REFRESH_INVALID como Problem Details")
    void invalidRefresh() throws Exception {
        HttpResponse<String> response = refresh("{\"refreshToken\":\"rt_no-existe\"}");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/problem+json"));
        assertThat(response.body())
                .contains("\"code\":\"AUTH_REFRESH_INVALID\"")
                .contains("\"title\":\"Tu sesión venció\"");
    }

    @Test
    @DisplayName("Un refreshToken vacío responde 400 VALIDATION_FAILED con el detalle del campo")
    void validation() throws Exception {
        HttpResponse<String> blank = refresh("{\"refreshToken\":\"\"}");

        assertThat(blank.statusCode()).isEqualTo(400);
        assertThat(blank.body()).contains("\"code\":\"VALIDATION_FAILED\"").contains("\"field\":\"refreshToken\"");
    }

    @Test
    @DisplayName("El resto de la API mobile exige un access token válido")
    void bearerProtectsMobileApi() throws Exception {
        HttpResponse<String> withToken = get("/api/mobile/v1/no-existe", session.tokens().accessToken());
        HttpResponse<String> garbage = get("/api/mobile/v1/no-existe", "eyJhbGciOiJSUzI1NiJ9.e30.firma");
        HttpResponse<String> none = get("/api/mobile/v1/no-existe", null);

        assertThat(withToken.statusCode()).isEqualTo(404); // autenticado: llega a MVC, que no tiene la ruta
        assertThat(garbage.statusCode()).isEqualTo(401);
        assertThat(garbage.body()).contains("\"code\":\"AUTH_UNAUTHENTICATED\"");
        assertThat(none.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> refresh(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/mobile/v1/auth/refresh"))
                .header("Content-Type", "application/json")
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .GET();
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
