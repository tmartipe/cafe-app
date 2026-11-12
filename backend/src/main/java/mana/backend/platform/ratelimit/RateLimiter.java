package mana.backend.platform.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import mana.backend.platform.web.RateLimitExceededException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Límite de intentos con ventana fija, guardado en PostgreSQL.
 *
 * <p>Cada llamada a {@link #consume} suma un intento con un único {@code INSERT … ON CONFLICT}, así
 * dos requests concurrentes nunca se pisan aunque haya varias instancias del backend. La ventana
 * empieza con el primer intento y dura {@code window}; al vencer, el contador vuelve a 1.
 */
@Component
public class RateLimiter {

    private static final String CONSUME_SQL = """
            INSERT INTO rate_limit_counter (bucket_key, window_start, hits)
            VALUES (?, ?, 1)
            ON CONFLICT (bucket_key) DO UPDATE SET
                hits = CASE WHEN rate_limit_counter.window_start <= ? THEN 1
                            ELSE rate_limit_counter.hits + 1 END,
                window_start = CASE WHEN rate_limit_counter.window_start <= ? THEN EXCLUDED.window_start
                                    ELSE rate_limit_counter.window_start END
            RETURNING hits, window_start
            """;

    /** Los contadores con más de un día no sirven para ningún límite actual. */
    static final Duration RETENTION = Duration.ofDays(1);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public RateLimiter(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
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
        OffsetDateTime nowUtc = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        OffsetDateTime expiredBefore = nowUtc.minus(window);

        Result result = jdbc.queryForObject(CONSUME_SQL,
                (rs, n) -> new Result(rs.getInt("hits"), rs.getObject("window_start", OffsetDateTime.class).toInstant()),
                key.hash(), nowUtc, expiredBefore, expiredBefore);

        if (result.hits() > limit) {
            Instant resetAt = result.windowStart().plus(window);
            long retryAfter = (long) Math.ceil(Duration.between(now, resetAt).toMillis() / 1000.0);
            throw new RateLimitExceededException(retryAfter);
        }
    }

    /** Borra contadores viejos (cada hora). */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purgeExpired() {
        OffsetDateTime cutoff = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).minus(RETENTION);
        return jdbc.update("DELETE FROM rate_limit_counter WHERE window_start < ?", cutoff);
    }

    private record Result(int hits, Instant windowStart) {}
}
