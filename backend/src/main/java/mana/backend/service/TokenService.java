package mana.backend.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import mana.backend.common.crypto.Secrets;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.AuthProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.DeviceInfo;
import mana.backend.model.DeviceSession;
import mana.backend.model.IssuedSession;
import mana.backend.model.IssuedTokens;
import mana.backend.model.RevocationReason;
import mana.backend.model.SessionClient;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.repository.DeviceSessionRepository;
import mana.backend.repository.DeviceSessionRepository.SessionWithUser;
import mana.backend.security.AccessTokenIssuer;
import mana.backend.security.MemberSecretCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Emisión y rotación de tokens de la app mobile y del admin (AUTH-R5, R6, R23, R25).
 *
 * <p>Cada refresh token corresponde a una fila de {@code device_session}; rotar revoca la fila y crea
 * otra de la misma familia. Presentar un token ya rotado revoca toda la familia, salvo que llegue
 * dentro de {@code mana.auth.refresh-reuse-grace} (10 s): eso es un reintento del cliente que no
 * recibió la respuesta, y se rota la sesión que lo había reemplazado.
 */
@Service
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    static final String REFRESH_PREFIX = "rt_";
    private static final int REFRESH_BYTES = 32;
    private static final int MEMBER_SECRET_BYTES = 32;

    private final DeviceSessionRepository sessions;
    private final AccessTokenIssuer accessTokens;
    private final MemberSecretCipher memberSecrets;
    private final CashierCodeIndex cashierCodes;
    private final AuthProperties properties;
    private final Clock clock;

    public TokenService(
            DeviceSessionRepository sessions,
            AccessTokenIssuer accessTokens,
            MemberSecretCipher memberSecrets,
            CashierCodeIndex cashierCodes,
            AuthProperties properties,
            Clock clock) {
        this.sessions = sessions;
        this.accessTokens = accessTokens;
        this.memberSecrets = memberSecrets;
        this.cashierCodes = cashierCodes;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Abre una sesión mobile después de un login o registro exitoso. Si el usuario ya tenía una sesión
     * activa en esa instalación, la revoca junto con su {@code member_secret} (AUTH-R25).
     */
    @Transactional
    public IssuedSession issueMobileSession(UUID userId, UserRole role, DeviceInfo device) {
        Instant now = clock.instant();
        sessions.revokeActiveForInstallation(userId, device.installationId(), now);

        byte[] memberSecret = role == UserRole.CUSTOMER ? Secrets.randomBytes(MEMBER_SECRET_BYTES) : null;
        DeviceSession session = new DeviceSession(
                UuidV7.generate(now), userId, SessionClient.MOBILE, device.platform(), device.installationId(),
                device.model(), UuidV7.generate(now),
                memberSecret == null ? null : memberSecrets.encrypt(memberSecret),
                now, now, now.plus(properties.mobileRefreshTtl()), null, null, null);

        IssuedTokens tokens = store(session, role);
        if (memberSecret != null) {
            cashierCodes.invalidate(); // el código de caja del dispositivo nuevo sirve de inmediato (PTS-R5)
        }
        return new IssuedSession(session.id(), tokens, memberSecret == null ? null : Secrets.base32(memberSecret));
    }

    /**
     * Abre una sesión de staff para el BFF (AUTH-R21, R23): sin instalación ni {@code member_secret}, vence a los
     * 7 días del login sin importar cuánto se use, y a las 12 h sin uso (se controla al refrescar).
     */
    @Transactional
    public IssuedTokens issueStaffSession(UUID userId, UserRole role, boolean mustChangePassword) {
        if (role == UserRole.CUSTOMER) {
            throw new IllegalArgumentException("Las sesiones del admin son solo para staff (constitution P8)");
        }
        Instant now = clock.instant();
        DeviceSession session = new DeviceSession(
                UuidV7.generate(now), userId, SessionClient.ADMIN, null, null, null, UuidV7.generate(now), null,
                now, now, now.plus(properties.staffMaxTtl()), null, null, null);
        return store(session, role, mustChangePassword);
    }

    /** Rota un refresh token de la app mobile (AUTH-R6). Un token de staff no sirve acá, ni al revés. */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens refresh(String refreshToken) {
        return refresh(refreshToken, SessionClient.MOBILE);
    }

    /**
     * Rota un refresh token (AUTH-R6).
     *
     * @throws ApiException {@code 401 AUTH_REFRESH_INVALID} si el token no existe, venció, fue revocado o
     *     su usuario ya no está activo. La revocación de la familia se confirma igual (no hay rollback).
     */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedTokens refresh(String refreshToken, SessionClient client) {
        Instant now = clock.instant();
        SessionWithUser current = sessions.findByRefreshHashForUpdate(Secrets.sha256Hex(refreshToken))
                .filter(found -> found.session().client() == client)
                .orElseThrow(TokenService::invalid);
        DeviceSession session = current.session();

        if (session.revokedAt() != null) {
            Optional<SessionWithUser> retried = graceSuccessor(session, now);
            if (retried.isPresent()) {
                return rotate(retried.get(), now);
            }
            int revoked = sessions.revokeFamily(session.tokenFamily(), RevocationReason.REUSE_DETECTED, now);
            if (session.revokedReason() == RevocationReason.ROTATED) {
                log.warn("Refresh token reutilizado: se revocó la familia {} ({} sesiones activas)",
                        session.tokenFamily(), revoked);
            }
            throw invalid();
        }
        if (!now.isBefore(session.expiresAt()) || current.status() != UserStatus.ACTIVE) {
            throw invalid();
        }
        if (session.client() == SessionClient.ADMIN && !now.isBefore(session.lastUsedAt().plus(properties.staffIdleTtl()))) {
            sessions.revokeFamily(session.tokenFamily(), RevocationReason.IDLE_TIMEOUT, now);
            throw invalid(); // AUTH-R23: 12 h sin uso
        }
        return rotate(current, now);
    }

    /**
     * Cierra la sesión del dispositivo (AUTH-R8): revoca la familia del refresh token, y con ella el
     * {@code member_secret} de ese dispositivo. Revocar la familia (no solo la sesión) cubre el reintento de un
     * cierre sin conexión con un token que mientras tanto se rotó. Idempotente: un token desconocido o ya revocado
     * no hace nada. El token de push se da de baja acá cuando exista el módulo de notificaciones (07).
     */
    @Transactional
    public void logout(String refreshToken) {
        sessions.findByRefreshHashForUpdate(Secrets.sha256Hex(refreshToken)).ifPresent(found -> {
            int revoked = sessions.revokeFamily(found.session().tokenFamily(), RevocationReason.LOGOUT, clock.instant());
            if (revoked > 0) {
                log.info("Logout de la cuenta {}: {} sesión(es) revocada(s)", found.session().userId(), revoked);
            }
        });
    }

    /**
     * AUTH-R10, R22: después de cambiar la contraseña, rota la sesión actual del staff (tokens nuevos, ya sin la
     * restricción) y revoca todas las demás sesiones del usuario.
     *
     * @throws ApiException {@code 401 AUTH_UNAUTHENTICATED} si la sesión del access token ya no está activa
     */
    @Transactional
    public IssuedTokens reissueAfterPasswordChange(UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        SessionWithUser current = sessions.findByIdForUpdate(sessionId)
                .filter(found -> found.session().userId().equals(userId) && found.session().isActive(now))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_UNAUTHENTICATED));
        int revoked = sessions.revokeAllForUserExceptFamily(
                userId, current.session().tokenFamily(), RevocationReason.PASSWORD_CHANGED, now);
        log.info("Contraseña cambiada por la cuenta {}: {} otras sesiones revocadas", userId, revoked);
        return rotate(current, now);
    }

    /** Si el token fue rotado hace menos de la gracia, la sesión que lo reemplazó (si sigue activa). */
    private Optional<SessionWithUser> graceSuccessor(DeviceSession session, Instant now) {
        if (session.revokedReason() != RevocationReason.ROTATED
                || session.replacedBy() == null
                || !now.isBefore(session.revokedAt().plus(properties.refreshReuseGrace()))) {
            return Optional.empty();
        }
        return sessions.findByIdForUpdate(session.replacedBy())
                .filter(s -> s.session().isActive(now) && s.status() == UserStatus.ACTIVE);
    }

    private IssuedTokens rotate(SessionWithUser current, Instant now) {
        DeviceSession old = current.session();
        // Mobile: la sesión se extiende con el uso (30 días desde el último refresh). Admin: vence fija.
        Instant expiresAt = old.client() == SessionClient.MOBILE ? now.plus(properties.mobileRefreshTtl()) : old.expiresAt();
        DeviceSession next = new DeviceSession(
                UuidV7.generate(now), old.userId(), old.client(), old.platform(), old.installationId(),
                old.deviceModel(), old.tokenFamily(), old.memberSecretEnc(),
                now, now, expiresAt, null, null, null);

        sessions.markRotated(old.id(), next.id(), now); // antes del insert: índice único por instalación
        return store(next, current.role(), current.mustChangePassword());
    }

    private IssuedTokens store(DeviceSession session, UserRole role) {
        return store(session, role, false);
    }

    private IssuedTokens store(DeviceSession session, UserRole role, boolean mustChangePassword) {
        String refreshToken = REFRESH_PREFIX + Secrets.base64Url(Secrets.randomBytes(REFRESH_BYTES));
        sessions.insert(session, Secrets.sha256Hex(refreshToken));
        String audience = session.client() == SessionClient.ADMIN ? AccessTokenIssuer.ADMIN_AUDIENCE : AccessTokenIssuer.MOBILE_AUDIENCE;
        boolean passwordChange = session.client() == SessionClient.ADMIN && mustChangePassword;
        String accessToken = accessTokens.issue(session.userId(), role, session.id(), audience, passwordChange);
        return new IssuedTokens(accessToken, refreshToken, accessTokens.ttlSeconds());
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_REFRESH_INVALID);
    }
}
