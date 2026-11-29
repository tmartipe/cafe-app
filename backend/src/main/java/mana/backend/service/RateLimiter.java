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
            throw exceeded(counter, window, now);
        }
    }

    /**
     * Falla si la clave ya acumuló {@code limit} intentos en la ventana vigente, sin sumar uno. Sirve para límites
     * que solo cuentan fallos (ej. login, AUTH-R7): se verifica antes y se llama a {@link #consume} solo al fallar.
     *
     * @throws RateLimitExceededException si la clave está bloqueada
     */
    public void requireBelow(RateLimitKey key, int limit, Duration window) {
        Instant now = clock.instant();
        var counter = counters.find(key.hash(), now.minus(window));
        if (counter.isPresent() && counter.get().hits() >= limit) {
            throw exceeded(counter.get(), window, now);
        }
    }

    private static RateLimitExceededException exceeded(Counter counter, Duration window, Instant now) {
        Instant resetAt = counter.windowStart().plus(window);
        return new RateLimitExceededException((long) Math.ceil(Duration.between(now, resetAt).toMillis() / 1000.0));
    }

    /** Borra contadores viejos (cada hora). */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purgeExpired() {
        return counters.deleteOlderThan(clock.instant().minus(RETENTION));
    }
}
