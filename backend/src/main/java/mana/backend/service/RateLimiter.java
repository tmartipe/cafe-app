package mana.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import mana.backend.exception.RateLimitExceededException;
import mana.backend.model.RateLimitKey;
import mana.backend.repository.RateLimitCounterRepository;
import mana.backend.repository.RateLimitCounterRepository.Counter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Límite de intentos con ventana fija (SCRUM-26). Uso típico:
 * {@code rateLimiter.consume(RateLimitKey.of("login", email, ip), 5, Duration.ofMinutes(1))}.
 *
 * <p>La ventana empieza con el primer intento y dura {@code window}; al vencer, el contador vuelve a 1.
 */
@Service
public class RateLimiter {

    /** Los contadores con más de un día no sirven para ningún límite actual. */
    static final Duration RETENTION = Duration.ofDays(1);

    private final RateLimitCounterRepository counters;
    private final Clock clock;

    public RateLimiter(RateLimitCounterRepository counters, Clock clock) {
        this.counters = counters;
        this.clock = clock;
    }

    /**
     * Registra un intento.
     *
     * @throws RateLimitExceededException si con este intento se supera {@code limit} dentro de la ventana
     */
    public void consume(RateLimitKey key, int limit, Duration window) {
        if (limit < 1 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("límite o ventana inválidos");
        }
        Instant now = clock.instant();
        Counter counter = counters.increment(key.hash(), now, now.minus(window));

        if (counter.hits() > limit) {
            Instant resetAt = counter.windowStart().plus(window);
            long retryAfter = (long) Math.ceil(Duration.between(now, resetAt).toMillis() / 1000.0);
            throw new RateLimitExceededException(retryAfter);
        }
    }

    /** Borra contadores viejos (cada hora). */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purgeExpired() {
        return counters.deleteOlderThan(clock.instant().minus(RETENTION));
    }
}
