package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.VerificationPurpose;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code verification_code}. Hay como máximo un código vigente por usuario y propósito. */
@Repository
public class VerificationCodeRepository {

    private final JdbcTemplate jdbc;

    public VerificationCodeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Invalida el código vigente, si hay (AUTH-R2: pedir uno nuevo invalida el anterior). */
    public void consumeActive(UUID userId, VerificationPurpose purpose, Instant now) {
        jdbc.update("""
                UPDATE verification_code SET consumed_at = ?
                WHERE user_id = ? AND purpose = ? AND consumed_at IS NULL
                """, utc(now), userId, purpose.name());
    }

    public void insert(UUID id, UUID userId, VerificationPurpose purpose, String codeHash, Instant expiresAt, Instant now) {
        jdbc.update("""
                INSERT INTO verification_code (id, user_id, purpose, code_hash, expires_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, userId, purpose.name(), codeHash, utc(expiresAt), utc(now));
    }

    /** El código vigente, bloqueado hasta el fin de la transacción (los intentos se cuentan en orden). */
    public Optional<ActiveCode> findActiveForUpdate(UUID userId, VerificationPurpose purpose) {
        return jdbc.query("""
                SELECT id, code_hash, attempts, expires_at FROM verification_code
                WHERE user_id = ? AND purpose = ? AND consumed_at IS NULL
                FOR UPDATE
                """, (rs, n) -> new ActiveCode(
                        rs.getObject("id", UUID.class),
                        rs.getString("code_hash"),
                        rs.getInt("attempts"),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()),
                userId, purpose.name()).stream().findFirst();
    }

    public void incrementAttempts(UUID id) {
        jdbc.update("UPDATE verification_code SET attempts = attempts + 1 WHERE id = ?", id);
    }

    public void consume(UUID id, Instant now) {
        jdbc.update("UPDATE verification_code SET consumed_at = ? WHERE id = ?", utc(now), id);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Código vigente. {@code codeHash} es HMAC-SHA256; el código en claro nunca se guarda (AUTH-NF2). */
    public record ActiveCode(UUID id, String codeHash, int attempts, Instant expiresAt) {}
}
