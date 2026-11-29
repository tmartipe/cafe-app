package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code password_reset_token} (migración V5): resetTokens emitidos y si ya se usaron. */
@Repository
public class PasswordResetTokenRepository {

    private final JdbcTemplate jdbc;

    public PasswordResetTokenRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID jti, UUID userId, Instant expiresAt, Instant now) {
        jdbc.update("INSERT INTO password_reset_token (jti, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)",
                jti, userId, utc(expiresAt), utc(now));
    }

    /** Marca el token como usado si es de ese usuario, sigue vigente y no se usó. Devuelve si lo marcó. */
    public boolean markUsed(UUID jti, UUID userId, Instant now) {
        return jdbc.update("""
                UPDATE password_reset_token SET used_at = ?
                WHERE jti = ? AND user_id = ? AND used_at IS NULL AND expires_at > ?
                """, utc(now), jti, userId, utc(now)) == 1;
    }

    /** Invalida los tokens pendientes del usuario (al cambiar la contraseña, los otros no deben servir). */
    public void invalidateAllForUser(UUID userId, Instant now) {
        jdbc.update("UPDATE password_reset_token SET used_at = ? WHERE user_id = ? AND used_at IS NULL", utc(now), userId);
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
