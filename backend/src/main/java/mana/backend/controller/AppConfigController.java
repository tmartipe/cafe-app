package mana.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import mana.backend.dto.AppConfigResponse;
import mana.backend.model.MobileClient;
import mana.backend.service.AppConfigService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/mobile/v1/app-config} (contrato: {@code getAppConfig}). Público. */
@RestController
@RequestMapping("/api/mobile/v1")
public class AppConfigController {

    private final AppConfigService appConfigService;

    public AppConfigController(AppConfigService appConfigService) {
        this.appConfigService = appConfigService;
    }

    @GetMapping("/app-config")
    public ResponseEntity<AppConfigResponse> appConfig(HttpServletRequest request) {
        AppConfigResponse body = appConfigService.forPlatform(MobileClient.from(request).platform());
        // Cambia poco: la app puede cachearlo unos minutos.
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(body);
    }
}
