package mana.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-admin.yaml#/components/schemas/ChangePasswordRequest} (AUTH-R10, R22). */
public record ChangePasswordRequest(
        @NotNull @Size(min = 1, max = 128) String currentPassword,
        @NotNull @Size(min = 8, max = 128) String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[]"; // AUTH-NF3
    }
}
