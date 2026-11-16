package mana.backend.config.properties;

import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Login con Google ({@code mana.auth.google.*}, AUTH-R3).
 *
 * @param clientIds client IDs aceptados como {@code aud} del idToken: el Web (el que usa Android como
 *     {@code serverClientId}) y el de iOS. Sin ninguno, todo idToken se rechaza.
 * @param jwkSetUri claves públicas de Google para validar la firma
 */
@Validated
@ConfigurationProperties(prefix = "mana.auth.google")
public record GoogleAuthProperties(List<String> clientIds, @NotBlank String jwkSetUri) {

    public GoogleAuthProperties {
        clientIds = clientIds == null ? List.of() : clientIds.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
