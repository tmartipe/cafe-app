package mana.backend.model;

/** Par de tokens recién emitido. El refresh token solo existe acá: en la base se guarda su hash. */
public record IssuedTokens(String accessToken, String refreshToken, long expiresInSeconds) {

    @Override
    public String toString() {
        return "IssuedTokens[expiresInSeconds=" + expiresInSeconds + "]"; // AUTH-NF3: sin tokens en logs
    }
}
