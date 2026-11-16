package mana.backend.service;

import java.time.Duration;
import java.util.UUID;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.MemberAccount;
import mana.backend.model.RateLimitKey;
import mana.backend.model.VerificationPurpose;
import mana.backend.model.event.EmailVerified;
import mana.backend.model.event.UserRegistered;
import mana.backend.repository.AppUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verificación del email con el código de 6 dígitos (AUTH-R2). También es el guard para las operaciones de
 * valor: mientras el email no esté verificado, el socio suma puntos pero no canjea ni usa créditos.
 */
@Service
public class EmailVerificationService {

    private static final Duration RESEND_WINDOW = Duration.ofMinutes(1);

    private final AppUserRepository users;
    private final VerificationCodeService codes;
    private final MailService mail;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher events;

    public EmailVerificationService(
            AppUserRepository users,
            VerificationCodeService codes,
            MailService mail,
            RateLimiter rateLimiter,
            ApplicationEventPublisher events) {
        this.users = users;
        this.codes = codes;
        this.mail = mail;
        this.rateLimiter = rateLimiter;
        this.events = events;
    }

    /**
     * Envía el primer código al registrarse. Corre después del commit del registro, en otro hilo; si falla,
     * el registro de publicaciones de Spring Modulith conserva el evento para reintentarlo.
     */
    @ApplicationModuleListener
    public void on(UserRegistered event) {
        sendCode(member(event.userId()));
    }

    /** {@code POST /auth/verify-email/resend}: un reenvío por minuto; el código nuevo invalida el anterior. */
    public void resend(UUID userId) {
        MemberAccount member = member(userId);
        requireUnverified(member);
        rateLimiter.consume(RateLimitKey.of("verify-email-resend", userId.toString()), 1, RESEND_WINDOW);
        sendCode(member);
    }

    /** {@code POST /auth/verify-email}. */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(UUID userId, String code) {
        requireUnverified(member(userId));
        codes.verify(userId, VerificationPurpose.VERIFY_EMAIL, code);
        if (users.markEmailVerified(userId)) {
            events.publishEvent(new EmailVerified(userId));
        }
    }

    /**
     * Guard para canjes, cupones y créditos: {@code 403 AUTH_EMAIL_NOT_VERIFIED} si el email no está verificado.
     * Lo llaman los services de esas operaciones antes de tocar saldos.
     */
    public void requireVerified(UUID userId) {
        if (!member(userId).emailVerified()) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCodes.AUTH_EMAIL_NOT_VERIFIED);
        }
    }

    private void sendCode(MemberAccount member) {
        if (member.emailVerified()) {
            return;
        }
        String code = codes.issue(member.id(), VerificationPurpose.VERIFY_EMAIL);
        mail.sendVerificationCode(member, code);
    }

    private MemberAccount member(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_UNAUTHENTICATED));
    }

    private static void requireUnverified(MemberAccount member) {
        if (member.emailVerified()) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCodes.AUTH_EMAIL_ALREADY_VERIFIED);
        }
    }
}
