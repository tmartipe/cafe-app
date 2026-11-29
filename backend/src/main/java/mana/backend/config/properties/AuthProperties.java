package mana.backend.config.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Tokens y claves de autenticación ({@code mana.auth.*}). Las claves llegan por variables de entorno
 * (design.md, Configuración). Con {@code dev-keys: true} (perfil local y tests) las que falten se
 * generan al arrancar; en cualquier otro entorno el backend no levanta sin ellas.
 */
@Validated
@ConfigurationProperties(prefix = "mana.auth")
public record AuthProperties(
        @NotBlank String issuer,
        @NotNull Duration accessTokenTtl,
        @NotNull Duration mobileRefreshTtl,
        @NotNull Duration refreshReuseGrace,
        @NotNull Duration staffIdleTtl,
        @NotNull Duration staffMaxTtl,
        String jwtSigningKey,
        String memberSecretKey,
        String codePepper,
        @NotNull Duration verificationCodeTtl,
        @NotNull Duration resetCodeTtl,
        @NotNull Duration resetTokenTtl,
        boolean devKeys) {}
