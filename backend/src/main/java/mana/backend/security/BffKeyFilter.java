package mana.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * AUTH-R26: toda request a {@code /api/admin/**} tiene que traer {@code X-BFF-Key} con el secreto compartido.
 * Si falta o no coincide, {@code 401 AUTH_UNAUTHENTICATED} sin decir por qué. Corre antes que la autenticación
 * JWT. No es un bean: solo lo usa la cadena de seguridad del admin, así no se registra como filtro global.
 */
class BffKeyFilter extends OncePerRequestFilter {

    static final String HEADER = "X-BFF-Key";

    private final byte[] expected;
    private final AuthenticationEntryPoint entryPoint;

    BffKeyFilter(String bffApiKey, AuthenticationEntryPoint entryPoint) {
        this.expected = bffApiKey == null ? null : bffApiKey.getBytes(StandardCharsets.UTF_8);
        this.entryPoint = entryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (expected == null || provided == null
                || !MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.UTF_8))) {
            entryPoint.commence(request, response, new InsufficientAuthenticationException("X-BFF-Key inválida"));
            return;
        }
        request.setAttribute(ClientIp.TRUSTED_BFF_ATTRIBUTE, Boolean.TRUE);
        chain.doFilter(request, response);
    }
}
