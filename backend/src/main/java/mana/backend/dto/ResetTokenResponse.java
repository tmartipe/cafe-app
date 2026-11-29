package mana.backend.dto;

import mana.backend.model.ResetToken;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/ResetTokenResponse} (AUTH-R9). */
public record ResetTokenResponse(String resetToken, long expiresIn) {

    public static ResetTokenResponse from(ResetToken token) {
        return new ResetTokenResponse(token.value(), token.expiresInSeconds());
    }

    @Override
    public String toString() {
        return "ResetTokenResponse[expiresIn=" + expiresIn + "]"; // AUTH-NF3
    }
}
