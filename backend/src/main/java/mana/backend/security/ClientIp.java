package mana.backend.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP del cliente para rate limiting y auditoría (AUTH-R27). Solo se confía en {@code X-Forwarded-For} (su primer
 * valor) si {@link BffKeyFilter} validó el {@code X-BFF-Key} de la request; si no, es la IP de la conexión.
 */
public final class ClientIp {

    static final String TRUSTED_BFF_ATTRIBUTE = ClientIp.class.getName() + ".trustedBff";
    private static final int MAX_LENGTH = 64;

    private ClientIp() {}

    public static String of(HttpServletRequest request) {
        if (Boolean.TRUE.equals(request.getAttribute(TRUSTED_BFF_ATTRIBUTE))) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null) {
                String first = forwarded.split(",", 2)[0].strip();
                if (!first.isEmpty() && first.length() <= MAX_LENGTH) {
                    return first;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
