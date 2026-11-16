package mana.backend.model;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Versión y plataforma de la app que hace la request, ya validadas por {@code MobileClientHeadersInterceptor}.
 * Disponible en todo endpoint de {@code /api/mobile/**} con {@link #from(HttpServletRequest)}.
 */
public record MobileClient(String appVersion, ClientPlatform platform) {

    public static final String REQUEST_ATTRIBUTE = MobileClient.class.getName();

    public static MobileClient from(HttpServletRequest request) {
        Object value = request.getAttribute(REQUEST_ATTRIBUTE);
        if (value instanceof MobileClient client) {
            return client;
        }
        throw new IllegalStateException("MobileClient solo existe en rutas /api/mobile/**");
    }
}
