package mana.backend.service;

import java.time.Duration;
import java.util.UUID;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.IssuedTokens;
import mana.backend.model.RateLimitKey;
import mana.backend.model.SessionClient;
import mana.backend.model.StaffCandidate;
import mana.backend.model.StaffLoginResult;
import mana.backend.model.StaffUser;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login, tokens y datos del staff en la API admin (AUTH-R21, R23, R24). La sesión del navegador la maneja el BFF;
 * acá solo se emiten y rotan los tokens de esa sesión.
 *
 * <p>Igual que el login de socios: email inexistente, cuenta sin contraseña, cuenta de socio y contraseña
 * incorrecta dan el mismo {@code 401 AUTH_INVALID_CREDENTIALS}, y 5 fallos por minuto por email + IP del navegador
 * bloquean el login. No es transaccional para que cada fallo quede contado.
 */
@Service
public class StaffAuthService {

    private static final Logger log = LoggerFactory.getLogger(StaffAuthService.class);
    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(1);

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final RateLimiter rateLimiter;
    private final String dummyHash;

    public StaffAuthService(AppUserRepository users, PasswordEncoder passwords, TokenService tokens, RateLimiter rateLimiter) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.dummyHash = passwords.encode("mana-staff-login-dummy-password");
    }

    /**
     * {@code staffLogin}.
     *
     * @param clientIp IP del navegador (la que reenvía el BFF), para el límite de intentos
     * @throws ApiException {@code 429 RATE_LIMITED}, {@code 401 AUTH_INVALID_CREDENTIALS} o {@code 403 AUTH_ACCOUNT_DISABLED}
     */
    public StaffLoginResult login(String email, String password, String clientIp) {
        String normalized = RegistrationService.normalizeEmail(email);
        RateLimitKey key = RateLimitKey.of("staff-login", normalized, clientIp);
        rateLimiter.requireBelow(key, MAX_FAILURES, WINDOW);

        StaffCandidate candidate = users.findStaffForLogin(normalized).orElse(null);
        boolean hasPassword = candidate != null && candidate.passwordHash() != null;
        boolean matches = passwords.matches(password, hasPassword ? candidate.passwordHash() : dummyHash) && hasPassword;
        if (!matches || candidate.user().role() == UserRole.CUSTOMER) {
            rateLimiter.consume(key, MAX_FAILURES, WINDOW);
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_INVALID_CREDENTIALS);
        }
        if (candidate.status() != UserStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCodes.AUTH_ACCOUNT_DISABLED);
        }
        StaffUser user = candidate.user();
        IssuedTokens issued = tokens.issueStaffSession(user.id(), user.role(), user.mustChangePassword());
        log.info("Login de staff {} ({})", user.id(), user.role());
        return new StaffLoginResult(issued, user);
    }

    /** {@code staffRefreshTokens} (AUTH-R6, R23): falla a las 12 h sin uso o a los 7 días del login. */
    public IssuedTokens refresh(String refreshToken) {
        return tokens.refresh(refreshToken, SessionClient.ADMIN);
    }

    /** {@code staffLogout} (AUTH-R24). Idempotente. */
    public void logout(String refreshToken) {
        tokens.logout(refreshToken);
    }

    /**
     * {@code staffChangePassword} (AUTH-R10, R22): guarda la contraseña nueva, saca la marca de "debe cambiarla",
     * revoca las demás sesiones y devuelve tokens nuevos para la sesión actual, ya sin la restricción. Cinco intentos
     * con la contraseña actual incorrecta por minuto.
     *
     * @throws ApiException {@code 422 AUTH_CURRENT_PASSWORD_INVALID}, {@code 422 AUTH_PASSWORD_REUSED} o {@code 429}
     */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens changePassword(UUID userId, UUID sessionId, String currentPassword, String newPassword) {
        RateLimitKey key = RateLimitKey.of("staff-password-change", userId.toString());
        rateLimiter.requireBelow(key, MAX_FAILURES, WINDOW);
        String hash = users.findPasswordHash(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_UNAUTHENTICATED));
        if (!passwords.matches(currentPassword, hash)) {
            rateLimiter.consume(key, MAX_FAILURES, WINDOW);
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_CURRENT_PASSWORD_INVALID);
        }
        if (currentPassword.equals(newPassword)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_PASSWORD_REUSED);
        }
        users.changeStaffPassword(userId, passwords.encode(newPassword));
        return tokens.reissueAfterPasswordChange(userId, sessionId);
    }

    /** {@code getStaffMe}. */
    public StaffUser me(UUID userId) {
        return users.findActiveStaff(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_UNAUTHENTICATED));
    }
}
