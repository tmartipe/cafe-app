package mana.backend.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Primer ADMIN ({@code mana.bootstrap-admin.*}, AUTH-R20), desde {@code BOOTSTRAP_ADMIN_EMAIL},
 * {@code BOOTSTRAP_ADMIN_PASSWORD} y {@code BOOTSTRAP_ADMIN_NAME}. Solo se usa si no existe ningún ADMIN.
 */
@ConfigurationProperties(prefix = "mana.bootstrap-admin")
public record BootstrapAdminProperties(String email, String password, String name) {

    public static final String DEFAULT_NAME = "Administrador";

    public BootstrapAdminProperties {
        email = blankToNull(email);
        password = password == null || password.isEmpty() ? null : password;
        name = blankToNull(name) == null ? DEFAULT_NAME : name.strip();
    }

    public boolean isComplete() {
        return email != null && password != null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    @Override
    public String toString() {
        return "BootstrapAdminProperties[email=" + email + ", name=" + name + "]"; // AUTH-NF3: nunca la contraseña
    }
}
