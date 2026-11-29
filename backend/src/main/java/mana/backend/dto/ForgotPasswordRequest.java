package mana.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/ForgotPasswordRequest} (AUTH-R9). */
public record ForgotPasswordRequest(@NotBlank @Email @Size(max = 254) String email) {

    @Override
    public String toString() {
        return "ForgotPasswordRequest[]"; // AUTH-NF3
    }
}
