package mana.backend.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import mana.backend.common.crypto.Secrets;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.AuthProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.VerificationPurpose;
import mana.backend.repository.VerificationCodeRepository;
import mana.backend.repository.VerificationCodeRepository.ActiveCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Códigos de 6 dígitos para verificar el email y recuperar la contraseña (AUTH-R2, R9).
 *
 * <p>Se generan con {@link SecureRandom} y se guarda solo un HMAC-SHA256 con {@code CODE_PEPPER}
 * (AUTH-NF2). Cada código vence en {@code mana.auth.verification-code-ttl} (30 min) o, si es de recuperación,
 * en {@code mana.auth.reset-code-ttl} (15 min); admite 5 intentos y
 * emitir uno nuevo invalida el anterior.
 */
@Service
public class VerificationCodeService {

    private static final Logger log = LoggerFactory.getLogger(VerificationCodeService.class);
    static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final VerificationCodeRepository codes;
    private final AuthProperties properties;
    private final Clock clock;
    private final byte[] pepper;

    public VerificationCodeService(VerificationCodeRepository codes, AuthProperties properties, Clock clock) {
        this.codes = codes;
        this.properties = properties;
        this.clock = clock;
        this.pepper = pepper(properties);
    }

    /** Emite un código nuevo e invalida el anterior. Devuelve el código en claro: solo se usa para enviarlo. */
    @Transactional
    public String issue(UUID userId, VerificationPurpose purpose) {
        Instant now = clock.instant();
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        codes.consumeActive(userId, purpose, now);
        codes.insert(UuidV7.generate(now), userId, purpose, hash(userId, purpose, code), now.plus(ttl(purpose)), now);
        return code;
    }

    /**
     * Valida y consume el código vigente.
     *
     * @throws ApiException {@code 422} con {@code AUTH_CODE_INVALID}, {@code AUTH_CODE_EXPIRED} (venció o no hay
     *     ninguno vigente) o {@code AUTH_CODE_ATTEMPTS_EXCEEDED}. El intento fallido se guarda igual.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(UUID userId, VerificationPurpose purpose, String code) {
        Instant now = clock.instant();
        ActiveCode active = codes.findActiveForUpdate(userId, purpose).orElseThrow(() -> rejected(ErrorCodes.AUTH_CODE_EXPIRED));
        if (!now.isBefore(active.expiresAt())) {
            throw rejected(ErrorCodes.AUTH_CODE_EXPIRED);
        }
        if (active.attempts() >= MAX_ATTEMPTS) {
            throw rejected(ErrorCodes.AUTH_CODE_ATTEMPTS_EXCEEDED);
        }
        boolean matches = MessageDigest.isEqual(
                active.codeHash().getBytes(StandardCharsets.US_ASCII),
                hash(userId, purpose, code).getBytes(StandardCharsets.US_ASCII));
        if (!matches) {
            codes.incrementAttempts(active.id());
            throw rejected(active.attempts() + 1 >= MAX_ATTEMPTS
                    ? ErrorCodes.AUTH_CODE_ATTEMPTS_EXCEEDED
                    : ErrorCodes.AUTH_CODE_INVALID);
        }
        codes.consume(active.id(), now);
    }

    private String hash(UUID userId, VerificationPurpose purpose, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            byte[] digest = mac.doFinal((userId + ":" + purpose.name() + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }

    private static ApiException rejected(String code) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code);
    }

    private static byte[] pepper(AuthProperties properties) {
        String configured = properties.codePepper();
        if (configured == null || configured.isBlank()) {
            if (!properties.devKeys()) {
                throw new IllegalStateException("Falta CODE_PEPPER (secreto para el HMAC de los códigos). Ver design.md, Configuración.");
            }
            log.warn("CODE_PEPPER vacío: se genera uno temporal (solo desarrollo).");
            return Secrets.randomBytes(32);
        }
        return configured.getBytes(StandardCharsets.UTF_8);
    }

    private java.time.Duration ttl(VerificationPurpose purpose) {
        return purpose == VerificationPurpose.RESET_PASSWORD ? properties.resetCodeTtl() : properties.verificationCodeTtl();
    }
}
