package mana.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import mana.backend.common.crypto.Totp;
import mana.backend.common.id.UuidV7;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.MemberCode;
import mana.backend.model.RateLimitKey;
import mana.backend.model.ScanMethod;
import mana.backend.model.ScanSessionView;
import mana.backend.model.ScannedMember;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import mana.backend.repository.AppUserRepository;
import mana.backend.repository.DeviceSessionRepository;
import mana.backend.repository.PointsBalanceRepository;
import mana.backend.repository.ScanSessionRepository;
import mana.backend.repository.ScanSessionRepository.ActiveScanSession;
import mana.backend.security.MemberSecretCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Identificar al socio en caja (PTS-R3–R5, architecture.md §4).
 *
 * <p>El QR trae {@code CAFE1:<memberId>:<totp>}. Se prueban los secretos de todos los dispositivos con sesión activa
 * del socio, en los pasos {@code ahora-1}, {@code ahora} y {@code ahora+1}; el primero que coincide abre la sesión.
 * El par {@code (socio, paso)} es único en la base, así un mismo código (o un screenshot) abre una sola sesión.
 */
@Service
public class ScanSessionService {

    private static final Logger log = LoggerFactory.getLogger(ScanSessionService.class);
    static final Duration SESSION_TTL = Duration.ofMinutes(5);
    /** architecture.md §5: endpoints de staff de valor, 60 por minuto por actor. */
    static final int SCANS_PER_MINUTE = 60;

    private final AppUserRepository users;
    private final DeviceSessionRepository deviceSessions;
    private final ScanSessionRepository scanSessions;
    private final PointsBalanceRepository balances;
    private final MemberSecretCipher memberSecrets;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public ScanSessionService(
            AppUserRepository users,
            DeviceSessionRepository deviceSessions,
            ScanSessionRepository scanSessions,
            PointsBalanceRepository balances,
            MemberSecretCipher memberSecrets,
            RateLimiter rateLimiter,
            Clock clock) {
        this.users = users;
        this.deviceSessions = deviceSessions;
        this.scanSessions = scanSessions;
        this.balances = balances;
        this.memberSecrets = memberSecrets;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * {@code openScanSession} con el código del QR (PTS-R3, R4).
     *
     * @throws ApiException {@code 422 MEMBER_CODE_INVALID}, {@code 404 MEMBER_NOT_FOUND}, {@code 422 MEMBER_DISABLED},
     *     {@code 422 MEMBER_CODE_EXPIRED}, {@code 409 MEMBER_CODE_ALREADY_USED} o {@code 429}
     */
    @Transactional
    public ScanSessionView openWithCode(UUID staffId, String rawCode) {
        rateLimit(staffId);
        MemberCode code = MemberCode.parse(rawCode)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.MEMBER_CODE_INVALID));
        ScannedMember member = activeMember(users.findScannedMemberById(code.memberId()).orElse(null));

        Instant now = clock.instant();
        long step = matchingStep(member.id(), code.totp(), now)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.MEMBER_CODE_EXPIRED));
        UUID id = UuidV7.generate(now);
        try {
            scanSessions.insert(id, member.id(), staffId, ScanMethod.QR, step, now, now.plus(SESSION_TTL));
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCodes.MEMBER_CODE_ALREADY_USED);
        }
        log.info("Sesión de escaneo {} (QR) del socio {} por el staff {}", id, member.id(), staffId);
        return view(id, ScanMethod.QR, now.plus(SESSION_TTL), member);
    }

    /**
     * {@code openScanSession} con el número de socio tipeado (PTS-R5). Queda registrada como {@code MANUAL}.
     *
     * @throws ApiException {@code 404 MEMBER_NOT_FOUND}, {@code 422 MEMBER_DISABLED} o {@code 429}
     */
    @Transactional
    public ScanSessionView openManual(UUID staffId, long memberNumber) {
        rateLimit(staffId);
        ScannedMember member = activeMember(users.findScannedMemberByNumber(memberNumber).orElse(null));
        Instant now = clock.instant();
        UUID id = UuidV7.generate(now);
        scanSessions.insert(id, member.id(), staffId, ScanMethod.MANUAL, null, now, now.plus(SESSION_TTL));
        log.info("Sesión de escaneo {} (MANUAL) del socio {} por el staff {}", id, member.id(), staffId);
        return view(id, ScanMethod.MANUAL, now.plus(SESSION_TTL), member);
    }

    /**
     * {@code getScanSession}: ficha actualizada mientras la sesión siga vigente.
     *
     * @throws ApiException {@code 404 SCAN_SESSION_NOT_FOUND} si no existe o venció
     */
    @Transactional(readOnly = true)
    public ScanSessionView get(UUID scanSessionId) {
        ActiveScanSession session = scanSessions.findActive(scanSessionId, clock.instant())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCodes.SCAN_SESSION_NOT_FOUND));
        ScannedMember member = users.findScannedMemberById(session.memberId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCodes.SCAN_SESSION_NOT_FOUND));
        return view(session.id(), session.method(), session.expiresAt(), member);
    }

    /** Paso TOTP que coincide con el código en alguno de los dispositivos del socio, en la ventana de ±1 paso. */
    private OptionalLong matchingStep(UUID memberId, String totp, Instant now) {
        long current = Totp.step(now.getEpochSecond());
        List<byte[]> secrets = deviceSessions.findActiveMemberSecrets(memberId, now).stream().map(memberSecrets::decrypt).toList();
        for (long step = current - 1; step <= current + 1; step++) {
            boolean matched = false;
            for (byte[] secret : secrets) {
                matched |= Totp.matches(Totp.code(secret, step), totp); // sin cortar antes: tiempo parejo
            }
            if (matched) {
                return OptionalLong.of(step);
            }
        }
        return OptionalLong.empty();
    }

    /** Solo socios activos. Un staff o un id desconocido es "no encontrado"; una cuenta desactivada se avisa (PTS-R4). */
    private static ScannedMember activeMember(ScannedMember member) {
        if (member == null || member.role() != UserRole.CUSTOMER || member.status() == UserStatus.DELETED) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCodes.MEMBER_NOT_FOUND);
        }
        if (member.status() != UserStatus.ACTIVE) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.MEMBER_DISABLED);
        }
        return member;
    }

    private ScanSessionView view(UUID id, ScanMethod method, Instant expiresAt, ScannedMember member) {
        return new ScanSessionView(id, method, expiresAt, member, balances.balanceOf(member.id()));
    }

    private void rateLimit(UUID staffId) {
        rateLimiter.consume(RateLimitKey.of("scan-session", staffId.toString()), SCANS_PER_MINUTE, Duration.ofMinutes(1));
    }
}
