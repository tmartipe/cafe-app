package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code rate_limit_counter} (migración V2). La lógica del límite está en {@code RateLimiter}. */
@Repository
public class RateLimitCounterRepository {

    private static final String INCREMENT_SQL = """
            INSERT INTO rate_limit_counter (bucket_key, window_start, hits)
            VALUES (?, ?, 1)
            ON CONFLICT (bucket_key) DO UPDATE SET
                hits = CASE WHEN rate_limit_counter.window_start <= ? THEN 1
                            ELSE rate_limit_counter.hits + 1 END,
                window_start = CASE WHEN rate_limit_counter.window_start <= ? THEN EXCLUDED.window_start
                                    ELSE rate_limit_counter.window_start END
            RETURNING hits, window_start
            """;

    private final JdbcTemplate jdbc;

    public RateLimitCounterRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Suma un intento a la clave en un único {@code INSERT … ON CONFLICT}, seguro con concurrencia y con
     * varias instancias. Si la ventana guardada empezó en {@code expiredBefore} o antes, reinicia el contador.
     */
    public Counter increment(String bucketKey, Instant now, Instant expiredBefore) {
        OffsetDateTime nowUtc = utc(now);
        OffsetDateTime expired = utc(expiredBefore);
        return jdbc.queryForObject(INCREMENT_SQL,
                (rs, n) -> new Counter(rs.getInt("hits"), rs.getObject("window_start", OffsetDateTime.class).toInstant()),
                bucketKey, nowUtc, expired, expired);
    }

    /** Contador vigente de la clave, sin sumar un intento: vacío si no hay o si su ventana empezó en {@code expiredBefore} o antes. */
    public Optional<Counter> find(String bucketKey, Instant expiredBefore) {
        return jdbc.query("SELECT hits, window_start FROM rate_limit_counter WHERE bucket_key = ? AND window_start > ?",
                (rs, n) -> new Counter(rs.getInt("hits"), rs.getObject("window_start", OffsetDateTime.class).toInstant()),
                bucketKey, utc(expiredBefore)).stream().findFirst();
    }

    /** Borra los contadores cuya ventana empezó antes de {@code cutoff}. */
    public int deleteOlderThan(Instant cutoff) {
        return jdbc.update("DELETE FROM rate_limit_counter WHERE window_start < ?", utc(cutoff));
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Intentos acumulados y comienzo de la ventana vigente. */
    public record Counter(int hits, Instant windowStart) {}
}
