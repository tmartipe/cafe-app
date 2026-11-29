package mana.backend.service;

import java.time.Duration;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.AuthResult;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.LoginCandidate;
import mana.backend.model.MemberAccount;
import mana.backend.model.MemberSummary;
import mana.backend.model.RateLimitKey;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Login de socios con email y contraseña (AUTH-R5, R7, R25).
 *
 * <p>Email inexistente, cuenta sin contraseña (solo Google/Apple), cuenta de staff (constitution P8) y contraseña
 * incorrecta dan el mismo {@code 401 AUTH_INVALID_CREDENTIALS}, y en todos se calcula un Argon2 para no revelar por
 * tiempo de respuesta si el email existe. La cuenta desactivada recién se informa con la contraseña correcta.
 *
 * <p>No es transaccional: cada fallo se cuenta en su propia sentencia y queda guardado aunque la request falle.
 */
@Service
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);

    /** AUTH-R7: 5 fallos en 1 minuto por email + IP bloquean el login durante el resto de la ventana. */
    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(1);

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final RateLimiter rateLimiter;
    private final String dummyHash;

    public LoginService(AppUserRepository users, PasswordEncoder passwords, TokenService tokens, RateLimiter rateLimiter) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.rateLimiter = rateLimiter;
        this.dummyHash = passwords.encode("mana-login-dummy-password");
    }

    /**
     * @param clientIp IP de la request, para el límite de AUTH-R7
     * @throws ApiException {@code 429 RATE_LIMITED}, {@code 401 AUTH_INVALID_CREDENTIALS} o
     *     {@code 403 AUTH_ACCOUNT_DISABLED}
     */
    public AuthResult login(String email, String password, String clientIp, DeviceInfo device) {
        String normalized = RegistrationService.normalizeEmail(email);
        RateLimitKey key = RateLimitKey.of("login", normalized, clientIp);
        rateLimiter.requireBelow(key, MAX_FAILURES, WINDOW);

        LoginCandidate candidate = users.findForLogin(normalized).orElse(null);
        boolean hasPassword = candidate != null && candidate.passwordHash() != null;
        boolean matches = passwords.matches(password, hasPassword ? candidate.passwordHash() : dummyHash) && hasPassword;

        if (!matches || candidate.account().role() != UserRole.CUSTOMER) {
            rateLimiter.consume(key, MAX_FAILURES, WINDOW); // solo cuenta: el bloqueo lo aplica requireBelow
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_INVALID_CREDENTIALS);
        }
        MemberAccount account = candidate.account();
        if (account.status() != UserStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCodes.AUTH_ACCOUNT_DISABLED);
        }

        IssuedSession session = tokens.issueMobileSession(account.id(), account.role(), device);
        log.info("Login con email de la cuenta {}", account.id());
        return new AuthResult(session,
                new MemberSummary(account.id(), account.memberNumber(), account.firstName(), account.emailVerified()), false);
    }
}
