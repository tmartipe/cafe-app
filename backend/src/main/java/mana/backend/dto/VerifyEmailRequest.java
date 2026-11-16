package mana.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/VerifyEmailRequest} (AUTH-R2). */
public record VerifyEmailRequest(@NotNull @Pattern(regexp = "[0-9]{6}") String code) {

    @Override
    public String toString() {
        return "VerifyEmailRequest[code=******]"; // AUTH-NF3
    }
}
