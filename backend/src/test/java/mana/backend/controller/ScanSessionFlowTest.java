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
import mana.backend.common.crypto.Totp;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.UserRole;
import mana.backend.service.TokenService;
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

/** SCRUM-71: identificar al socio en caja con el QR o el número de socio (PTS-R1, R3–R5). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, MutableClockConfig.class})
class ScanSessionFlowTest {

    private static final String BFF_KEY = "test-bff-key";
    private static final String PASSWORD = "una-contraseña-larga";

    @Value("${local.server.port}")
    int port;

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired TokenService tokens;
    @Autowired MutableClock clock;

    private final HttpClient http = HttpClient.newHttpClient();
    private String staffToken;
    private UUID member;
    private byte[] secret;

    @BeforeEach
    void setUp() throws Exception {
        clock.set(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        jdbc.update("DELETE FROM rate_limit_counter");
        UUID staff = TestUsers.insert(jdbc, UserRole.STAFF);
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE id = ?", passwords.encode(PASSWORD), staff);
        String staffEmail = jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, staff);
        staffToken = field(admin("POST", "/auth/login", "{\"email\":\"" + staffEmail + "\",\"password\":\"" + PASSWORD + "\"}", null),
                "accessToken");

        member = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        jdbc.update("INSERT INTO profile (user_id, first_name, last_name, updated_at) VALUES (?, 'Ana', 'Pérez', now())", member);
        IssuedSession phone = tokens.issueMobileSession(member, UserRole.CUSTOMER,
                new DeviceInfo(UUID.randomUUID(), ClientPlatform.ANDROID, "Pixel 8"));
        secret = base32(phone.memberSecret());
    }

    @Test
    @DisplayName("PTS-R3: el QR vigente abre una sesión de 5 minutos con la ficha del socio")
    void opensWithQr() throws Exception {
        HttpResponse<String> response = scan(code(0));

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body())
                .contains("\"method\":\"QR\"")
                .contains("\"firstName\":\"Ana\"")
                .contains("\"lastName\":\"Pérez\"")
                .contains("\"emailVerified\":false")
                .contains("\"points\":{\"balance\":0}")
                .contains("\"expiresAt\":\"" + clock.instant().plus(Duration.ofMinutes(5)) + "\"");
        HttpResponse<String> again = admin("GET", "/scan-sessions/" + field(response, "scanSessionId"), null, staffToken);
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(again.body()).contains("\"memberNumber\":");
    }

    @Test
    @DisplayName("PTS-R4: acepta ±1 paso de 30 s; fuera de la ventana el código venció")
    void window() throws Exception {
        assertThat(scan(code(-1)).statusCode()).isEqualTo(201);
        assertThat(scan(code(1)).statusCode()).isEqualTo(201);

        HttpResponse<String> old = scan(code(-2));
        assertThat(old.statusCode()).isEqualTo(422);
        assertThat(old.body()).contains("\"code\":\"MEMBER_CODE_EXPIRED\"");
    }

    @Test
    @DisplayName("PTS-R4: el mismo código (o un screenshot) abre una sola sesión")
    void antiReplay() throws Exception {
        String code = code(0);

        assertThat(scan(code).statusCode()).isEqualTo(201);
        HttpResponse<String> replay = scan(code);

        assertThat(replay.statusCode()).isEqualTo(409);
        assertThat(replay.body()).contains("\"code\":\"MEMBER_CODE_ALREADY_USED\"");
    }

    @Test
    @DisplayName("PTS-R4: código inválido, de otro socio o de un dispositivo que cerró sesión → rechazo claro")
    void rejections() throws Exception {
        HttpResponse<String> garbage = admin("POST", "/scan-sessions", "{\"code\":\"https://manacafe.com\"}", staffToken);
        HttpResponse<String> unknown = scan("CAFE1:" + UUID.randomUUID() + ":123456");
        String validCode = code(0);
        jdbc.update("UPDATE device_session SET revoked_at = now(), revoked_reason = 'LOGOUT' WHERE user_id = ?", member);
        HttpResponse<String> loggedOut = scan(validCode);

        assertThat(garbage.statusCode()).isEqualTo(422);
        assertThat(garbage.body()).contains("\"code\":\"MEMBER_CODE_INVALID\"");
        assertThat(unknown.statusCode()).isEqualTo(404);
        assertThat(unknown.body()).contains("\"code\":\"MEMBER_NOT_FOUND\"");
        assertThat(loggedOut.statusCode()).isEqualTo(422);
        assertThat(loggedOut.body()).contains("\"code\":\"MEMBER_CODE_EXPIRED\"");
    }

    @Test
    @DisplayName("PTS-R4: una cuenta desactivada no se puede identificar")
    void disabledMember() throws Exception {
        String code = code(0);
        TestUsers.setStatus(jdbc, member, "DISABLED");

        HttpResponse<String> response = scan(code);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains("\"code\":\"MEMBER_DISABLED\"");
    }

    @Test
    @DisplayName("PTS-R5: con el número de socio abre una sesión MANUAL; un número inexistente da 404")
    void manualEntry() throws Exception {
        long number = jdbc.queryForObject("SELECT member_number FROM app_user WHERE id = ?", Long.class, member);

        HttpResponse<String> manual = admin("POST", "/scan-sessions", "{\"memberNumber\":" + number + "}", staffToken);
        HttpResponse<String> missing = admin("POST", "/scan-sessions", "{\"memberNumber\":999999999}", staffToken);
        HttpResponse<String> both = admin("POST", "/scan-sessions", "{\"memberNumber\":" + number + ",\"code\":\"" + code(0) + "\"}", staffToken);

        assertThat(manual.statusCode()).isEqualTo(201);
        assertThat(manual.body()).contains("\"method\":\"MANUAL\"");
        assertThat(jdbc.queryForObject("SELECT method FROM member_scan_session WHERE id = ?::uuid", String.class,
                field(manual, "scanSessionId"))).isEqualTo("MANUAL");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(both.statusCode()).isEqualTo(400);
    }

    @Test
    @DisplayName("La sesión vence a los 5 minutos; un staff sin token no puede escanear")
    void expiryAndAuth() throws Exception {
        String id = field(scan(code(0)), "scanSessionId");
        clock.advance(Duration.ofMinutes(5));

        HttpResponse<String> expired = admin("GET", "/scan-sessions/" + id, null, staffToken);
        HttpResponse<String> anonymous = admin("POST", "/scan-sessions", "{\"memberNumber\":1}", null);

        assertThat(expired.statusCode()).isEqualTo(404);
        assertThat(expired.body()).contains("\"code\":\"SCAN_SESSION_NOT_FOUND\"");
        assertThat(anonymous.statusCode()).isEqualTo(401);
    }

    // ---------------------------------------------------------------- helpers

    private String code(int stepOffset) {
        long step = Totp.step(clock.instant().getEpochSecond()) + stepOffset;
        return "CAFE1:" + member + ":" + Totp.code(secret, step);
    }

    private HttpResponse<String> scan(String code) throws Exception {
        return admin("POST", "/scan-sessions", "{\"code\":\"" + code + "\"}", staffToken);
    }

    private HttpResponse<String> admin(String method, String path, String body, String bearer) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/admin/v1" + path))
                .header("X-BFF-Key", BFF_KEY)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String field(HttpResponse<String> response, String name) {
        assertThat(response.statusCode()).as(response.body()).isBetween(200, 201);
        Matcher matcher = Pattern.compile("\"" + name + "\":\"([^\"]+)\"").matcher(response.body());
        assertThat(matcher.find()).as(name).isTrue();
        return matcher.group(1);
    }

    /** Base32 (RFC 4648, sin padding), el formato en que la app recibe el member_secret. */
    static byte[] base32(String value) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int buffer = 0;
        int bits = 0;
        for (char c : value.toCharArray()) {
            buffer = (buffer << 5) | alphabet.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                out.write((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
