package mana.backend.service;

import mana.backend.model.RateLimitKey;
import mana.backend.repository.RateLimitCounterRepository;
import mana.backend.support.MutableClock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import mana.backend.TestcontainersConfiguration;
import mana.backend.exception.RateLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RateLimiterTest {

    @Autowired
    JdbcTemplate jdbc;

    private MutableClock clock;
    private RateLimiter limiter;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM rate_limit_counter");
        clock = new MutableClock(Instant.parse("2026-11-12T15:00:00Z"));
        limiter = new RateLimiter(new RateLimitCounterRepository(jdbc), clock);
    }

    @Test
    @DisplayName("Permite hasta el límite y rechaza el siguiente intento con Retry-After")
    void rejectsAfterLimit() {
        RateLimitKey key = RateLimitKey.of("login", "ana@example.com", "190.0.2.10");
        for (int i = 0; i < 5; i++) {
            limiter.consume(key, 5, Duration.ofMinutes(1));
        }
        clock.advance(Duration.ofSeconds(20));

        assertThatThrownBy(() -> limiter.consume(key, 5, Duration.ofMinutes(1)))
                .isInstanceOfSatisfying(RateLimitExceededException.class,
                        e -> assertThat(e.retryAfterSeconds()).isEqualTo(40));
    }

    @Test
    @DisplayName("requireBelow no suma intentos y bloquea al llegar al límite hasta que vence la ventana")
    void requireBelowOnlyChecks() {
        RateLimitKey key = RateLimitKey.of("login", "ana@example.com", "190.0.2.10");
        Duration window = Duration.ofMinutes(1);
        for (int i = 0; i < 10; i++) {
            limiter.requireBelow(key, 5, window); // nunca suma
        }
        for (int i = 0; i < 5; i++) {
            limiter.consume(key, 5, window);
        }
        clock.advance(Duration.ofSeconds(15));

        assertThatThrownBy(() -> limiter.requireBelow(key, 5, window))
                .isInstanceOfSatisfying(RateLimitExceededException.class,
                        e -> assertThat(e.retryAfterSeconds()).isEqualTo(45));
        clock.advance(Duration.ofSeconds(45));
        limiter.requireBelow(key, 5, window);
    }

    @Test
    @DisplayName("Al vencer la ventana el contador vuelve a empezar")
    void windowResets() {
        RateLimitKey key = RateLimitKey.of("resend", "user-1");
        limiter.consume(key, 1, Duration.ofMinutes(1));
        assertThatThrownBy(() -> limiter.consume(key, 1, Duration.ofMinutes(1)))
                .isInstanceOf(RateLimitExceededException.class);

        clock.advance(Duration.ofMinutes(1));

        limiter.consume(key, 1, Duration.ofMinutes(1)); // no lanza
    }

    @Test
    @DisplayName("Las claves son independientes y no guardan el email en claro")
    void keysAreIndependentAndHashed() {
        limiter.consume(RateLimitKey.of("login", "ana@example.com", "1.1.1.1"), 1, Duration.ofMinutes(1));
        limiter.consume(RateLimitKey.of("login", "beto@example.com", "1.1.1.1"), 1, Duration.ofMinutes(1));

        List<String> stored = jdbc.queryForList("SELECT bucket_key FROM rate_limit_counter", String.class);
        assertThat(stored).hasSize(2).allSatisfy(k -> assertThat(k).hasSize(64).doesNotContain("@"));
    }

    @Test
    @DisplayName("Con requests concurrentes nunca se aceptan más intentos que el límite")
    void concurrentRequestsRespectLimit() throws Exception {
        RateLimitKey key = RateLimitKey.of("login", "concurrente@example.com", "2.2.2.2");
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            tasks.add(() -> {
                try {
                    limiter.consume(key, 5, Duration.ofMinutes(1));
                    return true;
                } catch (RateLimitExceededException e) {
                    return false;
                }
            });
        }
        int accepted = 0;
        for (Future<Boolean> f : pool.invokeAll(tasks)) {
            if (f.get()) {
                accepted++;
            }
        }
        pool.shutdown();

        assertThat(accepted).isEqualTo(5);
    }

    @Test
    @DisplayName("La limpieza borra solo los contadores de más de un día")
    void purgeRemovesOldCounters() {
        limiter.consume(RateLimitKey.of("viejo"), 5, Duration.ofMinutes(1));
        clock.advance(Duration.ofDays(2));
        limiter.consume(RateLimitKey.of("nuevo"), 5, Duration.ofMinutes(1));

        assertThat(limiter.purgeExpired()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM rate_limit_counter", Integer.class)).isEqualTo(1);
    }
}
