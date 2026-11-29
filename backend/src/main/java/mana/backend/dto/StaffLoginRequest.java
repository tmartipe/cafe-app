package mana.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-admin.yaml#/components/schemas/StaffLoginRequest} (AUTH-R21). */
public record StaffLoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 1, max = 128) String password) {

    @Override
    public String toString() {
        return "StaffLoginRequest[]"; // AUTH-NF3
    }
}
