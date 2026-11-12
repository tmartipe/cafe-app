package mana.backend.platform.appconfig;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import mana.backend.platform.web.ClientPlatform;
import mana.backend.platform.web.MobileClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/mobile/v1/app-config} (contrato: {@code getAppConfig}). Público. */
@RestController
@RequestMapping("/api/mobile/v1")
@EnableConfigurationProperties(AppConfigProperties.class)
class AppConfigController {

    private final AppConfigProperties properties;

    AppConfigController(AppConfigProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/app-config")
    ResponseEntity<AppConfigResponse> appConfig(HttpServletRequest request) {
        ClientPlatform platform = MobileClient.from(request).platform();
        AppConfigProperties.Release release = platform == ClientPlatform.IOS ? properties.ios() : properties.android();
        AppConfigResponse body = new AppConfigResponse(
                release.minSupportedVersion(),
                release.latestVersion(),
                release.storeUrl(),
                new AppConfigResponse.Terms(
                        properties.terms().version(), properties.terms().termsUrl(), properties.terms().privacyUrl()),
                new AppConfigResponse.Features(properties.features().googleSignIn(), properties.features().appleSignIn()));
        // Cambia poco: la app puede cachearlo unos minutos.
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(body);
    }

    /** Forma exacta de {@code AppConfig} en {@code openapi-mobile.yaml}. */
    public record AppConfigResponse(
            String minSupportedVersion, String latestVersion, String storeUrl, Terms terms, Features features) {

        public record Terms(String version, String termsUrl, String privacyUrl) {}

        public record Features(boolean googleSignIn, boolean appleSignIn) {}
    }
}
