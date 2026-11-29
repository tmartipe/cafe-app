package mana.backend.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * API admin ({@code mana.admin.*}). {@code bffApiKey} es el secreto compartido con el BFF ({@code BFF_API_KEY},
 * AUTH-R26). Sin él, toda la API admin responde {@code 401}.
 */
@ConfigurationProperties(prefix = "mana.admin")
public record AdminApiProperties(String bffApiKey) {

    public AdminApiProperties {
        bffApiKey = bffApiKey == null || bffApiKey.isBlank() ? null : bffApiKey;
    }

    @Override
    public String toString() {
        return "AdminApiProperties[bffApiKey=" + (bffApiKey == null ? "(sin definir)" : "****") + "]"; // AUTH-NF3
    }
}
