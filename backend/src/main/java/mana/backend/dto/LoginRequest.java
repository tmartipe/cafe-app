package mana.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Contrato: {@code openapi-mobile.yaml#/components/schemas/LoginRequest} (AUTH-R5). La contraseña solo se valida
 * por largo: una que no cumple la política actual simplemente no coincide.
 */
public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 1, max = 128) String password,
        @NotNull @Valid DeviceRequest device) {

    @Override
    public String toString() {
        return "LoginRequest[]"; // AUTH-NF3
    }
}
