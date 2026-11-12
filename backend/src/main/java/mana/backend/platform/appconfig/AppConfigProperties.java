package mana.backend.platform.appconfig;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración remota de la app ({@code mana.app-config.*} en application.yml). Se valida al
 * arrancar: si falta algo, el backend no levanta.
 */
@Validated
@ConfigurationProperties(prefix = "mana.app-config")
public record AppConfigProperties(
        @NotNull @Valid Release android,
        @NotNull @Valid Release ios,
        @NotNull @Valid Terms terms,
        @NotNull @Valid Features features) {

    static final String SEMVER = "^[0-9]+\\.[0-9]+\\.[0-9]+$";

    public record Release(
            @NotBlank @Pattern(regexp = SEMVER) String minSupportedVersion,
            @NotBlank @Pattern(regexp = SEMVER) String latestVersion,
            @NotBlank String storeUrl) {}

    public record Terms(@NotBlank String version, @NotBlank String termsUrl, @NotBlank String privacyUrl) {}

    public record Features(boolean googleSignIn, boolean appleSignIn) {}
}
