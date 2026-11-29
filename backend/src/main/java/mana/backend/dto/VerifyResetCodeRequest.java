package mana.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/VerifyResetCodeRequest} (AUTH-R9). */
public record VerifyResetCodeRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Pattern(regexp = "[0-9]{6}") String code) {

    @Override
    public String toString() {
        return "VerifyResetCodeRequest[code=******]"; // AUTH-NF3
    }
}
