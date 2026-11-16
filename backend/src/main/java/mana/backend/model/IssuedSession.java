package mana.backend.model;

import java.util.UUID;

/**
 * Resultado de iniciar sesión (AUTH-R5). {@code memberSecret} es el secreto del dispositivo en Base32;
 * solo existe para sesiones mobile de socios y se entrega una única vez.
 */
public record IssuedSession(UUID sessionId, IssuedTokens tokens, String memberSecret) {

    @Override
    public String toString() {
        return "IssuedSession[sessionId=" + sessionId + "]"; // AUTH-NF3
    }
}
