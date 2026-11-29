package mana.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * AUTH-R22: mientras el access token del staff tenga {@code pwd_change}, toda la API admin responde
 * {@code 403 AUTH_PASSWORD_CHANGE_REQUIRED}, salvo cambiar la contraseña, cerrar sesión y {@code GET /me}.
 * Corre después de la autenticación JWT. No es un bean, igual que {@link BffKeyFilter}.
 */
class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    static final Set<String> ALLOWED = Set.of(
            "POST /api/admin/v1/auth/password/change",
            "POST /api/admin/v1/auth/logout",
            "GET /api/admin/v1/me");

    private final ProblemSecurityHandlers problems;

    PasswordChangeRequiredFilter(ProblemSecurityHandlers problems) {
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt
                && Boolean.TRUE.equals(jwt.getToken().getClaimAsBoolean(AccessTokenIssuer.PASSWORD_CHANGE_CLAIM))
                && !ALLOWED.contains(request.getMethod() + " " + request.getRequestURI())) {
            problems.passwordChangeRequired(request, response);
            return;
        }
        chain.doFilter(request, response);
    }
}
