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
import mana.backend.common.crypto.CashierCode;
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

/** SCRUM-71, SCRUM-74: identificar al socio en caja con el QR o el código de caja de 8 dígitos (PTS-R1, R3–R5c, NF4). */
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
    @DisplayName("PTS-R5: el código de caja vigente abre una sesión CODE con la ficha del socio")
    void opensWithCashierCode() throws Exception {
        String code = cashierCode(0);
        HttpResponse<String> response = scan(code.substring(0, 4) + " " + code.substring(4)); // como lo dicta el socio

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"method\":\"CODE\"").contains("\"firstName\":\"Ana\"");
        assertThat(jdbc.queryForObject("SELECT method FROM member_scan_session WHERE id = ?::uuid", String.class,
                field(response, "scanSessionId"))).isEqualTo("CODE");
    }

    @Test
    @DisplayName("PTS-R4: el código de caja vale en el paso actual y el anterior; el mismo código abre una sola sesión")
    void cashierCodeWindowAndReplay() throws Exception {
        String previous = cashierCode(-1);
        String stale = cashierCode(-2);

        assertThat(scan(previous).statusCode()).isEqualTo(201);
        HttpResponse<String> replay = scan(previous);
        HttpResponse<String> old = scan(stale);

        assertThat(replay.statusCode()).isEqualTo(409);
        assertThat(replay.body()).contains("\"code\":\"MEMBER_CODE_ALREADY_USED\"");
        assertThat(old.statusCode()).isEqualTo(422);
        assertThat(old.body()).contains("\"code\":\"MEMBER_CODE_EXPIRED\"");
    }

    @Test
    @DisplayName("PTS-R4: un dispositivo que cerró sesión deja de servir; una cuenta desactivada se avisa")
    void cashierCodeRevokedOrDisabled() throws Exception {
        String code = cashierCode(0);
        TestUsers.setStatus(jdbc, member, "DISABLED");
        HttpResponse<String> disabled = scan(code);
        TestUsers.setStatus(jdbc, member, "ACTIVE");
        jdbc.update("UPDATE device_session SET revoked_at = now(), revoked_reason = 'LOGOUT' WHERE user_id = ?", member);
        HttpResponse<String> loggedOut = scan(code);

        assertThat(disabled.statusCode()).isEqualTo(422);
        assertThat(disabled.body()).contains("\"code\":\"MEMBER_DISABLED\"");
        assertThat(loggedOut.statusCode()).isEqualTo(422);
        assertThat(loggedOut.body()).contains("\"code\":\"MEMBER_CODE_EXPIRED\"");
    }

    @Test
    @DisplayName("PTS-R5b: si el código coincide con dos socios no abre sesión")
    void ambiguousCashierCode() throws Exception {
        UUID other = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        tokens.issueMobileSession(other, UserRole.CUSTOMER, new DeviceInfo(UUID.randomUUID(), ClientPlatform.IOS, "iPhone"));
        // Fuerza la colisión: el otro socio queda con el mismo member_secret que Ana.
        jdbc.update("""
                UPDATE device_session SET member_secret_enc =
                  (SELECT member_secret_enc FROM device_session WHERE user_id = ? AND revoked_at IS NULL LIMIT 1)
                WHERE user_id = ?""", member, other);

        HttpResponse<String> response = scan(cashierCode(0));

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("\"code\":\"MEMBER_CODE_AMBIGUOUS\"");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM member_scan_session WHERE member_id IN (?, ?)", Integer.class,
                member, other)).isZero();
    }

    @Test
    @DisplayName("PTS-R5c: el número de socio no abre una sesión de escaneo")
    void memberNumberDoesNotOpen() throws Exception {
        long number = jdbc.queryForObject("SELECT member_number FROM app_user WHERE id = ?", Long.class, member);

        HttpResponse<String> asCode = scan(Long.toString(number));
        HttpResponse<String> legacy = admin("POST", "/scan-sessions", "{\"memberNumber\":" + number + "}", staffToken);

        assertThat(asCode.statusCode()).isEqualTo(422);
        assertThat(asCode.body()).contains("\"code\":\"MEMBER_CODE_INVALID\"");
        assertThat(legacy.statusCode()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM member_scan_session WHERE member_id = ?", Integer.class, member))
                .isZero();
    }

    @Test
    @DisplayName("PTS-NF4: 5 códigos rechazados bloquean el ingreso por código 10 min; el QR sigue funcionando")
    void shortLockout() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(scan(wrongCashierCode()).statusCode()).isEqualTo(422);
        }

        HttpResponse<String> blocked = scan(cashierCode(0));
        HttpResponse<String> qr = scan(code(0));
        clock.advance(Duration.ofMinutes(10));
        HttpResponse<String> afterWindow = scan(cashierCode(0));

        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();
        assertThat(qr.statusCode()).isEqualTo(201);
        assertThat(afterWindow.statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("PTS-NF4: 20 códigos rechazados en 24 h bloquean el ingreso por código hasta que vence la ventana")
    void dailyLockout() throws Exception {
        for (int batch = 0; batch < 4; batch++) {
            for (int i = 0; i < 5; i++) {
                assertThat(scan(wrongCashierCode()).statusCode()).isEqualTo(422);
            }
            clock.advance(Duration.ofMinutes(10));
        }

        HttpResponse<String> blocked = scan(cashierCode(0));
        clock.advance(Duration.ofHours(24)); // la ventana de 24 h arranca con el primer rechazo
        HttpResponse<String> nextDay = scan(cashierCode(0));

        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(nextDay.statusCode()).isEqualTo(201);
    }

    @Test
    @DisplayName("La sesión vence a los 5 minutos; un staff sin token no puede escanear")
    void expiryAndAuth() throws Exception {
        String id = field(scan(code(0)), "scanSessionId");
        clock.advance(Duration.ofMinutes(5));

        HttpResponse<String> expired = admin("GET", "/scan-sessions/" + id, null, staffToken);
        HttpResponse<String> anonymous = admin("POST", "/scan-sessions", "{\"code\":\"" + cashierCode(0) + "\"}", null);

        assertThat(expired.statusCode()).isEqualTo(404);
        assertThat(expired.body()).contains("\"code\":\"SCAN_SESSION_NOT_FOUND\"");
        assertThat(anonymous.statusCode()).isEqualTo(401);
    }

    // ---------------------------------------------------------------- helpers

    private String code(int stepOffset) {
        long step = Totp.step(clock.instant().getEpochSecond()) + stepOffset;
        return "CAFE1:" + member + ":" + Totp.code(secret, step);
    }

    /** Código de caja del teléfono de Ana, desplazado {@code stepOffset} pasos de 180 s. */
    private String cashierCode(int stepOffset) {
        long step = CashierCode.step(clock.instant().getEpochSecond()) + stepOffset;
        return CashierCode.code(CashierCode.deriveKey(secret), step);
    }

    /** Un código de 8 dígitos que no es el de Ana en ningún paso aceptado. */
    private String wrongCashierCode() {
        for (int n = 0; ; n++) {
            String candidate = "%08d".formatted(n);
            boolean anas = false;
            for (int offset = -1; offset <= 1; offset++) {
                anas |= candidate.equals(cashierCode(offset));
            }
            if (!anas) {
                return candidate;
            }
        }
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
