package mana.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import mana.backend.common.crypto.CashierCode;
import mana.backend.common.crypto.Totp;
import mana.backend.common.id.UuidV7;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.exception.RateLimitExceededException;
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
 * Identificar al socio en caja (PTS-R3–R5, architecture.md §4). Hay dos códigos, los dos generados en el teléfono:
 *
 * <ul>
 *   <li><b>QR</b> {@code CAFE1:<memberId>:<totp>}: se prueban los secretos de todos los dispositivos con sesión
 *       activa del socio, en los pasos de 30 s {@code ahora-1}, {@code ahora} y {@code ahora+1}.</li>
 *   <li><b>Código de caja</b> de 8 dígitos (paso de 180 s): no trae el socio, así que se busca en
 *       {@link CashierCodeIndex}. Los fallos cuentan para el bloqueo de PTS-NF4.</li>
 * </ul>
 *
 * <p>El trío {@code (socio, método, paso)} es único en la base, así un mismo código (o un screenshot) abre una sola
 * sesión. El número de socio no abre sesiones (PTS-R5c).
 */
@Service
public class ScanSessionService {

    private static final Logger log = LoggerFactory.getLogger(ScanSessionService.class);
    static final Duration SESSION_TTL = Duration.ofMinutes(5);
    /** architecture.md §5: endpoints de staff de valor, 60 por minuto por actor. */
    static final int SCANS_PER_MINUTE = 60;
    /** PTS-NF4: códigos de caja rechazados por staff. */
    static final int CODE_FAILURES_SHORT = 5;
    static final Duration CODE_FAILURES_SHORT_WINDOW = Duration.ofMinutes(10);
    static final int CODE_FAILURES_DAILY = 20;
    static final Duration CODE_FAILURES_DAILY_WINDOW = Duration.ofDays(1);

    private final AppUserRepository users;
    private final DeviceSessionRepository deviceSessions;
    private final ScanSessionRepository scanSessions;
    private final PointsBalanceRepository balances;
    private final MemberSecretCipher memberSecrets;
    private final CashierCodeIndex cashierCodes;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public ScanSessionService(
            AppUserRepository users,
            DeviceSessionRepository deviceSessions,
            ScanSessionRepository scanSessions,
            PointsBalanceRepository balances,
            MemberSecretCipher memberSecrets,
            CashierCodeIndex cashierCodes,
            RateLimiter rateLimiter,
            Clock clock) {
        this.users = users;
        this.deviceSessions = deviceSessions;
        this.scanSessions = scanSessions;
        this.balances = balances;
        this.memberSecrets = memberSecrets;
        this.cashierCodes = cashierCodes;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * {@code openScanSession}: distingue el tipo de código por su formato. Lo que empieza con {@code CAFE1:} es un QR;
     * 8 dígitos (con o sin espacios) son un código de caja; cualquier otra cosa es inválida.
     *
     * <p>No es transaccional a propósito: el conteo de fallos del código de caja tiene que quedar guardado aunque la
     * request termine en error. La única escritura de la sesión es un INSERT.
     *
     * @throws ApiException {@code 422 MEMBER_CODE_INVALID}, {@code 404 MEMBER_NOT_FOUND}, {@code 422 MEMBER_DISABLED},
     *     {@code 422 MEMBER_CODE_EXPIRED}, {@code 409 MEMBER_CODE_ALREADY_USED}, {@code 409 MEMBER_CODE_AMBIGUOUS} o
     *     {@code 429} (rate limit o bloqueo de PTS-NF4)
     */
    public ScanSessionView open(UUID staffId, String rawCode) {
        rateLimit(staffId);
        if (rawCode != null && rawCode.strip().startsWith(MemberCode.PREFIX + ":")) {
            return openWithQr(staffId, rawCode);
        }
        return openWithCashierCode(staffId, rawCode);
    }

    /** QR escaneado (PTS-R3, R4). */
    private ScanSessionView openWithQr(UUID staffId, String rawCode) {
        MemberCode code = MemberCode.parse(rawCode)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.MEMBER_CODE_INVALID));
        ScannedMember member = activeMember(users.findScannedMemberById(code.memberId()).orElse(null));

        Instant now = clock.instant();
        long step = matchingQrStep(member.id(), code.totp(), now)
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCodes.MEMBER_CODE_EXPIRED));
        return insert(staffId, member, ScanMethod.QR, step, now);
    }

    /** Código de caja tipeado (PTS-R5, R5b, NF4). */
    private ScanSessionView openWithCashierCode(UUID staffId, String rawCode) {
        RateLimitKey shortKey = RateLimitKey.of("cashier-code-10m", staffId.toString());
        RateLimitKey dailyKey = RateLimitKey.of("cashier-code-day", staffId.toString());
        rateLimiter.requireBelow(dailyKey, CODE_FAILURES_DAILY, CODE_FAILURES_DAILY_WINDOW);
        rateLimiter.requireBelow(shortKey, CODE_FAILURES_SHORT, CODE_FAILURES_SHORT_WINDOW);

        String code = CashierCode.normalize(rawCode).orElse(null);
        CashierCodeIndex.Match match = code == null ? new CashierCodeIndex.Match.None() : cashierCodes.find(code);
        return switch (match) {
            case CashierCodeIndex.Match.None none -> {
                countFailure(staffId, shortKey, dailyKey);
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                        code == null ? ErrorCodes.MEMBER_CODE_INVALID : ErrorCodes.MEMBER_CODE_EXPIRED);
            }
            case CashierCodeIndex.Match.Ambiguous ambiguous ->
                    throw new ApiException(HttpStatus.CONFLICT, ErrorCodes.MEMBER_CODE_AMBIGUOUS);
            case CashierCodeIndex.Match.Member found -> {
                ScannedMember member = activeMember(users.findScannedMemberById(found.memberId()).orElse(null));
                yield insert(staffId, member, ScanMethod.CODE, found.step(), clock.instant());
            }
        };
    }

    private ScanSessionView insert(UUID staffId, ScannedMember member, ScanMethod method, long step, Instant now) {
        UUID id = UuidV7.generate(now);
        try {
            scanSessions.insert(id, member.id(), staffId, method, step, now, now.plus(SESSION_TTL));
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, ErrorCodes.MEMBER_CODE_ALREADY_USED);
        }
        log.info("Sesión de escaneo {} ({}) del socio {} por el staff {}", id, method, member.id(), staffId);
        return view(id, method, now.plus(SESSION_TTL), member);
    }

    /** Suma un fallo a los dos contadores de PTS-NF4 y deja constancia si el staff llega al tope diario. */
    private void countFailure(UUID staffId, RateLimitKey shortKey, RateLimitKey dailyKey) {
        rateLimiter.consume(shortKey, CODE_FAILURES_SHORT, CODE_FAILURES_SHORT_WINDOW);
        rateLimiter.consume(dailyKey, CODE_FAILURES_DAILY, CODE_FAILURES_DAILY_WINDOW);
        log.info("Código de caja rechazado para el staff {}", staffId);
        try {
            rateLimiter.requireBelow(dailyKey, CODE_FAILURES_DAILY, CODE_FAILURES_DAILY_WINDOW);
        } catch (RateLimitExceededException e) {
            log.warn("AUDITORÍA: el staff {} acumuló {} códigos de caja rechazados en 24 h; ingreso por código bloqueado",
                    staffId, CODE_FAILURES_DAILY);
        }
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

    /** Paso TOTP del QR que coincide en alguno de los dispositivos del socio, en la ventana de ±1 paso. */
    private OptionalLong matchingQrStep(UUID memberId, String totp, Instant now) {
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
