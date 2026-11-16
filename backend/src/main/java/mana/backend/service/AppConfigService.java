package mana.backend.service;

import mana.backend.config.properties.AppConfigProperties;
import mana.backend.dto.AppConfigResponse;
import mana.backend.model.ClientPlatform;
import org.springframework.stereotype.Service;

/** Configuración remota de la app por plataforma (SCRUM-27). */
@Service
public class AppConfigService {

    private final AppConfigProperties properties;

    public AppConfigService(AppConfigProperties properties) {
        this.properties = properties;
    }

    public AppConfigResponse forPlatform(ClientPlatform platform) {
        AppConfigProperties.Release release = platform == ClientPlatform.IOS ? properties.ios() : properties.android();
        AppConfigProperties.Terms terms = properties.terms();
        AppConfigProperties.Features features = properties.features();
        return new AppConfigResponse(
                release.minSupportedVersion(),
                release.latestVersion(),
                release.storeUrl(),
                new AppConfigResponse.Terms(terms.version(), terms.termsUrl(), terms.privacyUrl()),
                new AppConfigResponse.Features(features.googleSignIn(), features.appleSignIn()));
    }
}
