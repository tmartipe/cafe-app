package mana.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceInfo;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/Device} (AUTH-R25). */
public record DeviceRequest(
        @NotNull UUID installationId,
        @NotNull @Pattern(regexp = "android|ios") String platform,
        @Size(max = 100) String model) {

    public DeviceInfo toModel() {
        return new DeviceInfo(installationId, ClientPlatform.fromHeader(platform).orElseThrow(), model);
    }
}
