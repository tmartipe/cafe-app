package mana.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Contrato: {@code common.yaml#/components/schemas/RefreshTokenRequest}. */
public record RefreshTokenRequest(@NotBlank @Size(max = 512) String refreshToken) {

    @Override
    public String toString() {
        return "RefreshTokenRequest[refreshToken=****]"; // AUTH-NF3
    }
}
