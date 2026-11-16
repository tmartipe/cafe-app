package mana.backend.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Dispositivo que informa la app al iniciar sesión (AUTH-R25). {@code installationId} no es una
 * credencial: solo sirve para reemplazar la sesión anterior del mismo usuario en esa instalación.
 */
public record DeviceInfo(UUID installationId, ClientPlatform platform, String model) {

    public DeviceInfo {
        Objects.requireNonNull(installationId, "installationId");
        Objects.requireNonNull(platform, "platform");
    }
}
