package mana.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mana.backend.model.NewMember;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/RegisterRequest} (AUTH-R1). */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(min = 8, max = 128) String password,
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 32) String acceptedTermsVersion,
        @NotNull @Valid DeviceRequest device) {

    public NewMember toModel() {
        return new NewMember(email, password, firstName, acceptedTermsVersion);
    }

    @Override
    public String toString() {
        return "RegisterRequest[acceptedTermsVersion=" + acceptedTermsVersion + "]"; // AUTH-NF3
    }
}
