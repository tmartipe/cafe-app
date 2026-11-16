package mana.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/GoogleLoginRequest} (AUTH-R3). */
public record GoogleLoginRequest(
        @NotBlank @Size(max = 4096) String idToken,
        @NotBlank @Size(min = 16, max = 128) String nonce,
        @NotBlank @Size(max = 32) String acceptedTermsVersion,
        @NotNull @Valid DeviceRequest device) {

    @Override
    public String toString() {
        return "GoogleLoginRequest[acceptedTermsVersion=" + acceptedTermsVersion + "]"; // AUTH-NF3
    }
}
