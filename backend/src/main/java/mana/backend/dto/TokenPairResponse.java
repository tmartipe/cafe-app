package mana.backend.dto;

import mana.backend.model.IssuedTokens;

/** Contrato: {@code common.yaml#/components/schemas/TokenPair}. */
public record TokenPairResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {

    public static TokenPairResponse from(IssuedTokens tokens) {
        return new TokenPairResponse(tokens.accessToken(), tokens.refreshToken(), "Bearer", tokens.expiresInSeconds());
    }

    @Override
    public String toString() {
        return "TokenPairResponse[expiresIn=" + expiresIn + "]"; // AUTH-NF3
    }
}
