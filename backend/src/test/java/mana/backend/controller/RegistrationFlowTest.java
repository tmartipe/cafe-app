package mana.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mana.backend.TestcontainersConfiguration;
import mana.backend.config.properties.AppConfigProperties;
import mana.backend.support.CapturingMailSender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** SCRUM-40/41: registro con email y verificación por código, de punta a punta por HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class RegistrationFlowTest {

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired CapturingMailSender mail;
    @Autowired AppConfigProperties appConfig;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("AUTH-R1/NF1: el registro crea la cuenta, devuelve la sesión y manda el código por email")
    void registerCreatesAccountAndSession() throws Exception {
        String email = uniqueEmail();

        HttpResponse<String> response = register(email.toUpperCase(), "una-contraseña-larga", " Ana ");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body())
                .contains("\"isNewAccount\":true")
                .contains("\"firstName\":\"Ana\"")
                .contains("\"emailVerified\":false")
                .contains("\"tokenType\":\"Bearer\"")
                .containsPattern("\"memberSecret\":\"[A-Z2-7]{52}\"")
                .containsPattern("\"memberNumber\":\\d{5,}")
                .doesNotContain("contraseña");

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT u.email::text AS email, u.password_hash, u.role, u.email_verified, u.terms_version, u.terms_accepted_at, p.first_name
                FROM app_user u JOIN profile p ON p.user_id = u.id WHERE u.email = ?""", email);
        assertThat(row.get("email")).isEqualTo(email); // normalizado a minúsculas
        assertThat((String) row.get("password_hash")).startsWith("$argon2id$"); // AUTH-NF2
        assertThat(row.get("role")).isEqualTo("CUSTOMER");
        assertThat(row.get("terms_version")).isEqualTo(appConfig.terms().version());
        assertThat(row.get("terms_accepted_at")).isNotNull();
        assertThat(row.get("first_name")).isEqualTo("Ana"); // sin espacios alrededor

        String code = awaitCode(email);
        assertThat(code).matches("\\d{6}");
        String stored = jdbc.queryForObject(
                "SELECT code_hash FROM verification_code c JOIN app_user u ON u.id = c.user_id WHERE u.email = ?",
                String.class, email);
        assertThat(stored).hasSize(64).doesNotContain(code); // AUTH-NF2: solo el HMAC
    }

    @Test
    @DisplayName("AUTH-R1: un email ya registrado (sin importar mayúsculas) responde 409 AUTH_EMAIL_TAKEN")
    void duplicateEmail() throws Exception {
        String email = uniqueEmail();
        assertThat(register(email, "una-contraseña-larga", "Ana").statusCode()).isEqualTo(201);

        HttpResponse<String> again = register(email.toUpperCase(), "otra-contraseña-larga", "Ana");

        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("\"code\":\"AUTH_EMAIL_TAKEN\"").contains("Ese email ya está registrado");
    }

    @Test
    @DisplayName("AUTH-R1: términos de otra versión → 422 AUTH_TERMS_OUTDATED; datos inválidos → 400 por campo")
    void rejectsOutdatedTermsAndInvalidData() throws Exception {
        HttpResponse<String> outdated = post("/auth/register", registerBody(uniqueEmail(), "una-contraseña-larga", "Ana", "2020-01"), null);
        HttpResponse<String> shortPassword = register(uniqueEmail(), "corta", "Ana");
        HttpResponse<String> badEmail = register("no-es-un-email", "una-contraseña-larga", "Ana");

        assertThat(outdated.statusCode()).isEqualTo(422);
        assertThat(outdated.body()).contains("\"code\":\"AUTH_TERMS_OUTDATED\"");
        assertThat(shortPassword.statusCode()).isEqualTo(400);
        assertThat(shortPassword.body()).contains("\"field\":\"password\"");
        assertThat(badEmail.statusCode()).isEqualTo(400);
        assertThat(badEmail.body()).contains("\"field\":\"email\"");
    }

    @Test
    @DisplayName("AUTH-R2: con el código correcto el email queda verificado; un código incorrecto da 422")
    void verifyEmail() throws Exception {
        String email = uniqueEmail();
        String accessToken = accessToken(register(email, "una-contraseña-larga", "Ana"));
        String code = awaitCode(email);

        HttpResponse<String> wrong = post("/auth/verify-email", "{\"code\":\"" + otherCode(code) + "\"}", accessToken);
        HttpResponse<String> ok = post("/auth/verify-email", "{\"code\":\"" + code + "\"}", accessToken);
        HttpResponse<String> again = post("/auth/verify-email", "{\"code\":\"" + code + "\"}", accessToken);

        assertThat(wrong.statusCode()).isEqualTo(422);
        assertThat(wrong.body()).contains("\"code\":\"AUTH_CODE_INVALID\"");
        assertThat(ok.statusCode()).isEqualTo(204);
        assertThat(again.statusCode()).isEqualTo(409);
        assertThat(again.body()).contains("\"code\":\"AUTH_EMAIL_ALREADY_VERIFIED\"");
        assertThat(jdbc.queryForObject("SELECT email_verified FROM app_user WHERE email = ?", Boolean.class, email)).isTrue();
    }

    @Test
    @DisplayName("AUTH-R2: reenviar invalida el código anterior y se permite uno por minuto")
    void resend() throws Exception {
        String email = uniqueEmail();
        String accessToken = accessToken(register(email, "una-contraseña-larga", "Ana"));
        String first = awaitCode(email);

        HttpResponse<String> resent = post("/auth/verify-email/resend", null, accessToken);
        HttpResponse<String> tooSoon = post("/auth/verify-email/resend", null, accessToken);

        assertThat(resent.statusCode()).isEqualTo(202);
        assertThat(tooSoon.statusCode()).isEqualTo(429);
        assertThat(tooSoon.headers().firstValue("Retry-After")).isPresent();
        assertThat(mail.sentTo(email)).hasSize(2);
        String second = mail.lastCodeFor(email).orElseThrow();

        if (!second.equals(first)) { // 1 en un millón de que coincidan
            HttpResponse<String> old = post("/auth/verify-email", "{\"code\":\"" + first + "\"}", accessToken);
            assertThat(old.statusCode()).isEqualTo(422);
        }
        assertThat(post("/auth/verify-email", "{\"code\":\"" + second + "\"}", accessToken).statusCode()).isEqualTo(204);
    }

    @Test
    @DisplayName("Verificar y reenviar exigen sesión")
    void verifyRequiresBearer() throws Exception {
        assertThat(post("/auth/verify-email", "{\"code\":\"123456\"}", null).statusCode()).isEqualTo(401);
        assertThat(post("/auth/verify-email/resend", null, null).statusCode()).isEqualTo(401);
    }

    // ---------------------------------------------------------------- helpers

    private HttpResponse<String> register(String email, String password, String firstName) throws Exception {
        return post("/auth/register", registerBody(email, password, firstName, appConfig.terms().version()), null);
    }

    private static String registerBody(String email, String password, String firstName, String terms) {
        return """
                {"email":"%s","password":"%s","firstName":"%s","acceptedTermsVersion":"%s",
                 "device":{"installationId":"%s","platform":"android","model":"Pixel 8"}}
                """.formatted(email, password, firstName, terms, UUID.randomUUID());
    }

    private HttpResponse<String> post(String path, String body, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1" + path))
                .header("X-App-Version", "0.1.0")
                .header("X-Platform", "android")
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String accessToken(HttpResponse<String> registration) {
        assertThat(registration.statusCode()).isEqualTo(201);
        Matcher matcher = Pattern.compile("\"accessToken\":\"([^\"]+)\"").matcher(registration.body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    /** El email sale después del commit, en otro hilo (listener de UserRegistered). */
    private String awaitCode(String email) {
        return await().atMost(Duration.ofSeconds(10)).until(() -> mail.lastCodeFor(email), java.util.Optional::isPresent).orElseThrow();
    }

    private static String otherCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    private static String uniqueEmail() {
        return "socio-" + UUID.randomUUID() + "@example.com";
    }
}
