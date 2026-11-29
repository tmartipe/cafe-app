package mana.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import mana.backend.exception.ErrorCodes;
import mana.backend.exception.ProblemBody;
import mana.backend.exception.ProblemMessages;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * Respuestas de Spring Security con el mismo formato Problem Details que el resto de la API:
 * {@code 401 AUTH_UNAUTHENTICATED} y {@code 403 FORBIDDEN}.
 */
@Component
class ProblemSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ProblemMessages messages;

    ProblemSecurityHandlers(ProblemMessages messages) {
        this.messages = messages;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException {
        write(request, response, 401, ErrorCodes.AUTH_UNAUTHENTICATED);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        write(request, response, 403, ErrorCodes.FORBIDDEN);
    }

    /** AUTH-R22: {@code 403 AUTH_PASSWORD_CHANGE_REQUIRED}. */
    void passwordChangeRequired(HttpServletRequest request, HttpServletResponse response) throws IOException {
        write(request, response, 403, ErrorCodes.AUTH_PASSWORD_CHANGE_REQUIRED);
    }

    private void write(HttpServletRequest request, HttpServletResponse response, int status, String code)
            throws IOException {
        String title = messages.title(code, RequestContextUtils.getLocale(request));
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(ProblemBody.toJson(status, code, title));
    }
}
