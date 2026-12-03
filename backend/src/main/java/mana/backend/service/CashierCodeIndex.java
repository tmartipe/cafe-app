package mana.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import mana.backend.common.crypto.CashierCode;
import mana.backend.common.crypto.Totp;
import mana.backend.repository.DeviceSessionRepository;
import mana.backend.repository.DeviceSessionRepository.EncryptedMemberSecret;
import mana.backend.security.MemberSecretCipher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Encuentra al socio a partir de un código de caja de 8 dígitos (PTS-R5, design.md 02 "Índice por paso").
 *
 * <p>El código no trae el id del socio, así que para cada paso se arma en memoria un mapa {@code código → socios}
 * con los dispositivos mobile activos. Se arma al primer uso del paso y se reutiliza mientras el paso esté en la
 * ventana aceptada.
 *
 * <p>Correctitud ante cambios de sesiones:
 * <ul>
 *   <li>Dispositivo nuevo: {@code TokenService} llama a {@link #invalidate()} al abrir una sesión mobile de socio.
 *       Además, si un código no aparece y el índice de ese paso tiene más de {@link #REBUILD_AFTER}, se rearma una
 *       vez (cubre otra instancia del backend o un login que no pasó por acá).</li>
 *   <li>Dispositivo revocado: cada candidato se confirma recalculando el código con los secretos activos del socio
 *       en ese momento, así un logout deja de servir de inmediato.</li>
 * </ul>
 */
@Service
public class CashierCodeIndex {

    private static final Logger log = LoggerFactory.getLogger(CashierCodeIndex.class);
    /** Antigüedad mínima del índice de un paso para rearmarlo cuando un código no aparece. */
    static final Duration REBUILD_AFTER = Duration.ofSeconds(5);

    private final DeviceSessionRepository deviceSessions;
    private final MemberSecretCipher memberSecrets;
    private final Clock clock;
    private final Map<Long, StepIndex> byStep = new ConcurrentHashMap<>();

    public CashierCodeIndex(DeviceSessionRepository deviceSessions, MemberSecretCipher memberSecrets, Clock clock) {
        this.deviceSessions = deviceSessions;
        this.memberSecrets = memberSecrets;
        this.clock = clock;
    }

    /** Socio que coincide con el código en uno de los pasos aceptados. */
    public sealed interface Match {
        record None() implements Match {}

        record Member(UUID memberId, long step) implements Match {}

        /** El código coincide con más de un socio (PTS-R5b). */
        record Ambiguous() implements Match {}
    }

    /** @param code 8 dígitos ya normalizados ({@link CashierCode#normalize}) */
    public Match find(String code) {
        Instant now = clock.instant();
        long[] steps = CashierCode.acceptedSteps(now.getEpochSecond());
        evictOlderThan(steps[0]);

        Map<UUID, Long> confirmed = new HashMap<>(); // socio → paso (el más reciente que coincide)
        for (long step : steps) {
            Set<UUID> candidates = candidates(step, code, now);
            for (UUID memberId : candidates) {
                if (confirm(memberId, step, code, now)) {
                    confirmed.put(memberId, step);
                }
            }
        }
        if (confirmed.isEmpty()) {
            return new Match.None();
        }
        if (confirmed.size() > 1) {
            log.info("Código de caja ambiguo entre {} socios", confirmed.size());
            return new Match.Ambiguous();
        }
        var only = confirmed.entrySet().iterator().next();
        return new Match.Member(only.getKey(), only.getValue());
    }

    private Set<UUID> candidates(long step, String code, Instant now) {
        StepIndex index = byStep.computeIfAbsent(step, s -> build(s, now));
        Set<UUID> found = index.codes().getOrDefault(code, Set.of());
        if (found.isEmpty() && Duration.between(index.builtAt(), now).compareTo(REBUILD_AFTER) >= 0) {
            index = build(step, now);
            byStep.put(step, index);
            found = index.codes().getOrDefault(code, Set.of());
        }
        return found;
    }

    /** Recalcula el código con los secretos activos del socio ahora (descarta dispositivos revocados). */
    private boolean confirm(UUID memberId, long step, String code, Instant now) {
        boolean matched = false;
        for (byte[] enc : deviceSessions.findActiveMemberSecrets(memberId, now)) {
            String expected = CashierCode.code(CashierCode.deriveKey(memberSecrets.decrypt(enc)), step);
            matched |= Totp.matches(expected, code); // sin cortar antes: tiempo parejo
        }
        return matched;
    }

    private StepIndex build(long step, Instant now) {
        long started = System.nanoTime();
        List<EncryptedMemberSecret> secrets = deviceSessions.findAllActiveMemberSecrets(now);
        Map<String, Set<UUID>> codes = new HashMap<>(secrets.size() * 2);
        for (EncryptedMemberSecret secret : secrets) {
            byte[] key = CashierCode.deriveKey(memberSecrets.decrypt(secret.secretEnc()));
            codes.computeIfAbsent(CashierCode.code(key, step), c -> new HashSet<>(2)).add(secret.memberId());
        }
        log.debug("Índice del código de caja para el paso {}: {} dispositivos en {} ms",
                step, secrets.size(), (System.nanoTime() - started) / 1_000_000);
        return new StepIndex(Map.copyOf(codes), now);
    }

    private void evictOlderThan(long oldestAccepted) {
        byStep.keySet().removeIf(step -> step < oldestAccepted);
    }

    /**
     * Descarta el índice para que el próximo código lo rearme. Si hay una transacción en curso, lo hace después del
     * commit, para no rearmarlo antes de que la sesión nueva sea visible.
     */
    public void invalidate() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    byStep.clear();
                }
            });
        } else {
            byStep.clear();
        }
    }

    private record StepIndex(Map<String, Set<UUID>> codes, Instant builtAt) {}
}
