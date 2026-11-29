package mana.backend.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.AppConfigProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.AuthResult;
import mana.backend.model.DeviceInfo;
import mana.backend.model.IssuedSession;
import mana.backend.model.MemberAccount;
import mana.backend.model.MemberSummary;
import mana.backend.model.RevocationReason;
import mana.backend.model.SocialIdentity;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.model.VerificationPurpose;
import mana.backend.model.event.UserRegistered;
import mana.backend.repository.AppUserRepository;
import mana.backend.repository.AuthIdentityRepository;
import mana.backend.repository.DeviceSessionRepository;
import mana.backend.repository.VerificationCodeRepository;
import mana.backend.security.GoogleIdTokenVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login o registro con Google (AUTH-R3, design.md "Login social"). Busca la identidad por el {@code sub} de
 * Google; si no existe, vincula por email o crea la cuenta.
 */
@Service
public class SocialLoginService {

    private static final Logger log = LoggerFactory.getLogger(SocialLoginService.class);

    private final GoogleIdTokenVerifier google;
    private final AuthIdentityRepository identities;
    private final AppUserRepository users;
    private final DeviceSessionRepository sessions;
    private final VerificationCodeRepository codes;
    private final TokenService tokens;
    private final AppConfigProperties appConfig;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SocialLoginService(
            GoogleIdTokenVerifier google,
            AuthIdentityRepository identities,
            AppUserRepository users,
            DeviceSessionRepository sessions,
            VerificationCodeRepository codes,
            TokenService tokens,
            AppConfigProperties appConfig,
            ApplicationEventPublisher events,
            Clock clock) {
        this.google = google;
        this.identities = identities;
        this.users = users;
        this.sessions = sessions;
        this.codes = codes;
        this.tokens = tokens;
        this.appConfig = appConfig;
        this.events = events;
        this.clock = clock;
    }

    /**
     * @throws ApiException {@code 422 AUTH_TERMS_OUTDATED}, {@code 401 AUTH_OAUTH_TOKEN_INVALID} o
     *     {@code 403 AUTH_ACCOUNT_DISABLED}
     */
    @Transactional
    public AuthResult loginWithGoogle(String idToken, String nonce, String termsVersion, DeviceInfo device) {
        // Como este paso puede crear la cuenta, exige los términos vigentes igual que el registro (AUTH-R3).
        if (!appConfig.terms().version().equals(termsVersion)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.AUTH_TERMS_OUTDATED);
        }
        SocialIdentity identity = google.verify(idToken, nonce);
        Instant now = clock.instant();

        boolean newAccount = false;
        MemberAccount account;
        Optional<UUID> linked = identities.findUserId(identity.provider(), identity.subject());
        if (linked.isPresent()) {
            account = users.findById(linked.get()).orElseThrow();
        } else {
            Optional<MemberAccount> byEmail = users.findByEmailForUpdate(identity.email());
            if (byEmail.isPresent()) {
                account = byEmail.get();
                requireCustomer(account); // antes de vincular o reclamar: una cuenta de staff no entra por la app
                if (!account.emailVerified()) {
                    account = claim(account, now);
                }
            } else {
                account = create(identity, termsVersion, now);
                newAccount = true;
            }
            identities.link(identity.provider(), identity.subject(), account.id());
        }

        requireCustomer(account);
        if (account.status() != UserStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCodes.AUTH_ACCOUNT_DISABLED);
        }
        users.acceptTerms(account.id(), termsVersion, now);
        IssuedSession session = tokens.issueMobileSession(account.id(), account.role(), device);
        MemberSummary member = new MemberSummary(account.id(), account.memberNumber(), account.firstName(), true);
        return new AuthResult(session, member, newAccount);
    }

    /**
     * AUTH-R3: había una cuenta con este email sin verificar. Quien la creó nunca demostró ser dueño del email,
     * así que se borra su contraseña, se revocan sus sesiones y se invalidan los códigos pendientes.
     */
    private MemberAccount claim(MemberAccount account, Instant now) {
        users.claimWithVerifiedEmail(account.id());
        int revoked = sessions.revokeAllForUser(account.id(), RevocationReason.ACCOUNT_CLAIMED, now);
        codes.consumeActive(account.id(), VerificationPurpose.VERIFY_EMAIL, now);
        codes.consumeActive(account.id(), VerificationPurpose.RESET_PASSWORD, now);
        log.info("Cuenta {} reclamada con Google: email verificado, contraseña borrada, {} sesiones revocadas",
                account.id(), revoked);
        return new MemberAccount(account.id(), account.memberNumber(), account.email(), true, account.role(),
                account.status(), account.firstName());
    }

    private MemberAccount create(SocialIdentity identity, String termsVersion, Instant now) {
        UUID id = UuidV7.generate(now);
        long memberNumber = users.insertSocialCustomer(id, identity.email(), identity.firstName(), termsVersion, now);
        events.publishEvent(new UserRegistered(id));
        return new MemberAccount(id, memberNumber, identity.email(), true, UserRole.CUSTOMER, UserStatus.ACTIVE,
                identity.firstName());
    }

    /** Constitution P8: la app mobile es solo para socios. Con una cuenta de staff, el mismo error que un token inválido. */
    private static void requireCustomer(MemberAccount account) {
        if (account.role() != UserRole.CUSTOMER) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_OAUTH_TOKEN_INVALID);
        }
    }
}
