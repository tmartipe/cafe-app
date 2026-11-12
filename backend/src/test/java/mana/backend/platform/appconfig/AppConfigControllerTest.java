package mana.backend.platform.appconfig;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import mana.backend.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "mana.app-config.android.min-supported-version=0.2.0",
            "mana.app-config.ios.store-url=https://apps.apple.com/app/id123",
            "mana.app-config.features.apple-sign-in=false"
        })
@Import(TestcontainersConfiguration.class)
class AppConfigControllerTest {

    @Value("${local.server.port}")
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("Devuelve la configuración de la plataforma del header X-Platform, sin token")
    void returnsConfigForPlatform() throws Exception {
        HttpResponse<String> android = get(Map.of("X-App-Version", "0.1.0-dev", "X-Platform", "android"));
        HttpResponse<String> ios = get(Map.of("X-App-Version", "0.1.0", "X-Platform", "ios"));

        assertThat(android.statusCode()).isEqualTo(200);
        assertThat(android.body())
                .contains("\"minSupportedVersion\":\"0.2.0\"")
                .contains("\"storeUrl\":\"https://play.google.com/store/apps/details?id=mana.mobile.app\"")
                .contains("\"terms\":{\"version\":")
                .contains("\"features\":{\"googleSignIn\":true,\"appleSignIn\":false}");
        assertThat(ios.statusCode()).isEqualTo(200);
        assertThat(ios.body()).contains("\"storeUrl\":\"https://apps.apple.com/app/id123\"");
        assertThat(android.headers().firstValue("Cache-Control")).hasValueSatisfying(
                v -> assertThat(v).contains("max-age=300"));
    }

    @Test
    @DisplayName("Sin X-App-Version ni X-Platform responde 400 VALIDATION_FAILED con el detalle por header")
    void missingHeaders() throws Exception {
        HttpResponse<String> response = get(Map.of());

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"code\":\"VALIDATION_FAILED\"")
                .contains("\"field\":\"X-App-Version\",\"code\":\"REQUIRED\"")
                .contains("\"field\":\"X-Platform\",\"code\":\"REQUIRED\"");
    }

    @Test
    @DisplayName("Una versión que no es semver o una plataforma desconocida son inválidas")
    void invalidHeaders() throws Exception {
        HttpResponse<String> response = get(Map.of("X-App-Version", "uno.dos", "X-Platform", "windows"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body())
                .contains("\"field\":\"X-App-Version\",\"code\":\"INVALID_FORMAT\"")
                .contains("\"field\":\"X-Platform\",\"code\":\"INVALID_VALUE\"");
    }

    private HttpResponse<String> get(Map<String, String> headers) throws Exception {
        HttpRequest.Builder request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/mobile/v1/app-config")).GET();
        headers.forEach(request::header);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
