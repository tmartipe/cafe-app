package mana.backend.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.AppConfigProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.AuthResult;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.MemberSummary;
import mana.backend.model.NewMember;
import mana.backend.model.UserRole;
import mana.backend.model.event.UserRegistered;
import mana.backend.repository.AppUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro de socios con email (AUTH-R1): crea la cuenta y el perfil, guarda qué versión de los términos
 * aceptó, publica {@link UserRegistered} (que dispara el email con el código) y abre la sesión (AUTH-NF1).
 */
@Service
public class RegistrationService {

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final AppConfigProperties appConfig;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public RegistrationService(
            AppUserRepository users,
            PasswordEncoder passwords,
            TokenService tokens,
            AppConfigProperties appConfig,
            ApplicationEventPublisher events,
            Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.appConfig = appConfig;
        this.events = events;
        this.clock = clock;
    }

    /**
     * @throws ApiException {@code 422 AUTH_TERMS_OUTDATED} si aceptó otra versión de los términos, o
     *     {@code 409 AUTH_EMAIL_TAKEN} si el email ya está registrado.
     */
    @Transactional
    public AuthResult register(NewMember member, DeviceInfo device) {
        if (!appConfig.terms().version().equals(member.termsVersion())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_TERMS_OUTDATED);
        }
        Instant now = clock.instant();
        UUID id = UuidV7.generate(now);
        String email = normalizeEmail(member.email());
        String firstName = member.firstName().strip();

        long memberNumber;
        try {
            memberNumber = users.insertCustomer(id, email, passwords.encode(member.password()), firstName, member.termsVersion(), now);
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCodes.AUTH_EMAIL_TAKEN);
        }
        events.publishEvent(new UserRegistered(id));

        IssuedSession session = tokens.issueMobileSession(id, UserRole.CUSTOMER, device);
        return new AuthResult(session, new MemberSummary(id, memberNumber, firstName, false), true);
    }

    /** AUTH-R1: el email se guarda sin espacios y en minúsculas. */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
