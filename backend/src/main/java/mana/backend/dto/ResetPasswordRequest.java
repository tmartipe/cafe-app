package mana.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/ResetPasswordRequest} (AUTH-R9, R10). */
public record ResetPasswordRequest(
        @NotBlank @Size(max = 2048) String resetToken,
        @NotNull @Size(min = 8, max = 128) String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[]"; // AUTH-NF3
    }
}
