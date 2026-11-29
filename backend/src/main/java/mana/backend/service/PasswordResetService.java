package mana.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.AuthProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.AuthProvider;
import mana.backend.model.LoginCandidate;
import mana.backend.model.MemberAccount;
import mana.backend.model.RateLimitKey;
import mana.backend.model.ResetToken;
import mana.backend.model.RevocationReason;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.model.VerificationPurpose;
import mana.backend.model.event.PasswordResetRequested;
import mana.backend.repository.AppUserRepository;
import mana.backend.repository.AuthIdentityRepository;
import mana.backend.repository.DeviceSessionRepository;
import mana.backend.repository.PasswordResetTokenRepository;
import mana.backend.security.ResetTokenCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recuperación de contraseña de socios (AUTH-R9, R9b, R10): código de 6 dígitos por email, {@code resetToken} de
 * 10 minutos y contraseña nueva. Ninguna respuesta revela si el email está registrado.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    /** Un pedido por minuto por email, y 20 por hora por IP para frenar barridos de emails. */
    static final Duration FORGOT_EMAIL_WINDOW = Duration.ofMinutes(1);
    static final int FORGOT_IP_LIMIT = 20;
    static final Duration FORGOT_IP_WINDOW = Duration.ofHours(1);

    private final AppUserRepository users;
    private final AuthIdentityRepository identities;
    private final DeviceSessionRepository sessions;
    private final PasswordResetTokenRepository resetTokens;
    private final VerificationCodeService codes;
    private final MailService mail;
    private final RateLimiter rateLimiter;
    private final ResetTokenCodec tokenCodec;
    private final PasswordEncoder passwords;
    private final ApplicationEventPublisher events;
    private final AuthProperties properties;
    private final Clock clock;

    public PasswordResetService(
            AppUserRepository users,
            AuthIdentityRepository identities,
            DeviceSessionRepository sessions,
            PasswordResetTokenRepository resetTokens,
            VerificationCodeService codes,
            MailService mail,
            RateLimiter rateLimiter,
            ResetTokenCodec tokenCodec,
            PasswordEncoder passwords,
            ApplicationEventPublisher events,
            AuthProperties properties,
            Clock clock) {
        this.users = users;
        this.identities = identities;
        this.sessions = sessions;
        this.resetTokens = resetTokens;
        this.codes = codes;
        this.mail = mail;
        this.rateLimiter = rateLimiter;
        this.tokenCodec = tokenCodec;
        this.passwords = passwords;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * {@code forgotPassword}: si el email es de un socio activo, publica {@link PasswordResetRequested} y el email
     * sale después, en otro hilo. Exista o no, responde lo mismo.
     *
     * @throws mana.backend.exception.RateLimitExceededException si se pidió hace menos de un minuto (por email) o
     *     hubo demasiados pedidos desde la IP
     */
    @Transactional(noRollbackFor = ApiException.class) // los intentos cuentan aunque se rechace el pedido
    public void forgot(String email, String clientIp) {
        String normalized = RegistrationService.normalizeEmail(email);
        rateLimiter.consume(RateLimitKey.of("password-forgot-ip", clientIp), FORGOT_IP_LIMIT, FORGOT_IP_WINDOW);
        rateLimiter.consume(RateLimitKey.of("password-forgot", normalized), 1, FORGOT_EMAIL_WINDOW);
        users.findForLogin(normalized)
                .map(LoginCandidate::account)
                .filter(PasswordResetService::isActiveCustomer)
                .ifPresent(account -> events.publishEvent(new PasswordResetRequested(account.id())));
    }

    /** Manda el código o, si la cuenta no tiene contraseña, el email que explica con qué entra (AUTH-R9b). */
    @ApplicationModuleListener
    public void on(PasswordResetRequested event) {
        users.findById(event.userId()).ifPresent(account -> users.findForLogin(account.email()).ifPresent(candidate -> {
            if (candidate.passwordHash() == null) {
                mail.sendSocialOnlyAccount(account, providerName(identities.providersOf(account.id())));
            } else {
                mail.sendPasswordResetCode(account, codes.issue(account.id(), VerificationPurpose.RESET_PASSWORD));
            }
        }));
    }

    /**
     * {@code verifyPasswordResetCode}: con el código correcto emite un {@code resetToken} de un solo uso. Un email
     * que no es de un socio activo con contraseña responde igual que un código incorrecto.
     *
     * @throws ApiException {@code 422} con {@code AUTH_CODE_INVALID}, {@code AUTH_CODE_EXPIRED} o
     *     {@code AUTH_CODE_ATTEMPTS_EXCEEDED}
     */
    @Transactional(noRollbackFor = ApiException.class)
    public ResetToken verify(String email, String code) {
        LoginCandidate candidate = users.findForLogin(RegistrationService.normalizeEmail(email))
                .filter(c -> c.passwordHash() != null && isActiveCustomer(c.account()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_CODE_INVALID));
        UUID userId = candidate.account().id();
        codes.verify(userId, VerificationPurpose.RESET_PASSWORD, code);

        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.resetTokenTtl());
        UUID jti = UuidV7.generate(now);
        resetTokens.insert(jti, userId, expiresAt, now);
        return new ResetToken(tokenCodec.issue(userId, jti, expiresAt), properties.resetTokenTtl().toSeconds());
    }

    /**
     * {@code resetPassword}: guarda la contraseña nueva y revoca todas las sesiones (AUTH-R10); el socio vuelve a
     * iniciar sesión.
     *
     * @throws ApiException {@code 422 AUTH_RESET_TOKEN_INVALID} si el token no es válido, venció o ya se usó
     */
    @Transactional
    public void reset(String resetToken, String newPassword) {
        Instant now = clock.instant();
        ResetTokenCodec.Decoded token = tokenCodec.decode(resetToken).orElseThrow(PasswordResetService::invalidToken);
        MemberAccount account = users.findById(token.userId())
                .filter(PasswordResetService::isActiveCustomer)
                .orElseThrow(PasswordResetService::invalidToken);
        if (!resetTokens.markUsed(token.jti(), account.id(), now)) {
            throw invalidToken();
        }
        users.resetPassword(account.id(), passwords.encode(newPassword));
        resetTokens.invalidateAllForUser(account.id(), now);
        int revoked = sessions.revokeAllForUser(account.id(), RevocationReason.PASSWORD_RESET, now);
        log.info("Contraseña de la cuenta {} cambiada con la recuperación; {} sesiones revocadas", account.id(), revoked);
    }

    private static boolean isActiveCustomer(MemberAccount account) {
        return account.role() == UserRole.CUSTOMER && account.status() == UserStatus.ACTIVE;
    }

    private static String providerName(List<AuthProvider> providers) {
        if (providers.isEmpty()) {
            return "Google";
        }
        return String.join(" o ", providers.stream().map(p -> p == AuthProvider.APPLE ? "Apple" : "Google").toList());
    }

    private static ApiException invalidToken() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_RESET_TOKEN_INVALID);
    }
}
