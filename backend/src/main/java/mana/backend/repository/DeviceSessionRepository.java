package mana.backend.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.ClientPlatform;
import mana.backend.model.DeviceSession;
import mana.backend.model.RevocationReason;
import mana.backend.model.SessionClient;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Acceso a {@code device_session} (migración V3). La lógica de rotación está en {@code TokenService}. */
@Repository
public class DeviceSessionRepository {

    private static final String SELECT_WITH_USER = """
            SELECT s.*, u.role AS user_role, u.status AS user_status, u.must_change_password AS user_must_change_password
            FROM device_session s JOIN app_user u ON u.id = s.user_id
            """;

    private final JdbcTemplate jdbc;

    public DeviceSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(DeviceSession s, String refreshHash) {
        jdbc.update("""
                INSERT INTO device_session (id, user_id, client, platform, installation_id, device_model,
                    refresh_hash, token_family, member_secret_enc, created_at, last_used_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                s.id(), s.userId(), s.client().name(),
                s.platform() == null ? null : s.platform().headerValue(),
                s.installationId(), s.deviceModel(), refreshHash, s.tokenFamily(), s.memberSecretEnc(),
                utc(s.createdAt()), utc(s.lastUsedAt()), utc(s.expiresAt()));
    }

    /** Busca por hash del refresh token y bloquea la fila hasta el fin de la transacción. */
    public Optional<SessionWithUser> findByRefreshHashForUpdate(String refreshHash) {
        return jdbc.query(SELECT_WITH_USER + " WHERE s.refresh_hash = ? FOR UPDATE OF s", MAPPER, refreshHash)
                .stream().findFirst();
    }

    public Optional<SessionWithUser> findByIdForUpdate(UUID id) {
        return jdbc.query(SELECT_WITH_USER + " WHERE s.id = ? FOR UPDATE OF s", MAPPER, id).stream().findFirst();
    }

    /** Marca la sesión como rotada y apunta a la que la reemplaza. */
    public void markRotated(UUID id, UUID replacedBy, Instant now) {
        jdbc.update("""
                UPDATE device_session SET revoked_at = ?, revoked_reason = 'ROTATED', replaced_by = ?, last_used_at = ?
                WHERE id = ? AND revoked_at IS NULL
                """, utc(now), replacedBy, utc(now), id);
    }

    /** Revoca las sesiones activas de la familia. Devuelve cuántas revocó. */
    public int revokeFamily(UUID tokenFamily, RevocationReason reason, Instant now) {
        return jdbc.update("""
                UPDATE device_session SET revoked_at = ?, revoked_reason = ?
                WHERE token_family = ? AND revoked_at IS NULL
                """, utc(now), reason.name(), tokenFamily);
    }

    /** Revoca todas las sesiones activas del usuario. Devuelve cuántas revocó. */
    public int revokeAllForUser(UUID userId, RevocationReason reason, Instant now) {
        return jdbc.update("""
                UPDATE device_session SET revoked_at = ?, revoked_reason = ?
                WHERE user_id = ? AND revoked_at IS NULL
                """, utc(now), reason.name(), userId);
    }

    /** {@code member_secret} cifrados de los dispositivos mobile con sesión activa del socio (PTS-R1, architecture.md §4). */
    public java.util.List<byte[]> findActiveMemberSecrets(UUID userId, Instant now) {
        return jdbc.query("""
                SELECT member_secret_enc FROM device_session
                WHERE user_id = ? AND client = 'MOBILE' AND revoked_at IS NULL AND expires_at > ?
                  AND member_secret_enc IS NOT NULL
                """, (rs, n) -> rs.getBytes("member_secret_enc"), userId, utc(now));
    }

    /**
     * {@code member_secret} cifrados de todos los dispositivos mobile con sesión activa de socios no eliminados, para
     * armar el índice del código de caja (PTS-R5, design.md 02).
     */
    public java.util.List<EncryptedMemberSecret> findAllActiveMemberSecrets(Instant now) {
        return jdbc.query("""
                SELECT s.user_id, s.member_secret_enc FROM device_session s JOIN app_user u ON u.id = s.user_id
                WHERE s.client = 'MOBILE' AND s.revoked_at IS NULL AND s.expires_at > ?
                  AND s.member_secret_enc IS NOT NULL AND u.role = 'CUSTOMER' AND u.status <> 'DELETED'
                """, (rs, n) -> new EncryptedMemberSecret(rs.getObject("user_id", UUID.class), rs.getBytes("member_secret_enc")),
                utc(now));
    }

    /** {@code member_secret} cifrado de un dispositivo, con su socio. */
    public record EncryptedMemberSecret(UUID memberId, byte[] secretEnc) {}

    /** AUTH-R10: revoca las sesiones activas del usuario salvo la familia de la sesión actual. */
    public int revokeAllForUserExceptFamily(UUID userId, UUID keepFamily, RevocationReason reason, Instant now) {
        return jdbc.update("""
                UPDATE device_session SET revoked_at = ?, revoked_reason = ?
                WHERE user_id = ? AND token_family <> ? AND revoked_at IS NULL
                """, utc(now), reason.name(), userId, keepFamily);
    }

    /** AUTH-R25: revoca la sesión activa del usuario en esa instalación, si hay una. */
    public int revokeActiveForInstallation(UUID userId, UUID installationId, Instant now) {
        return jdbc.update("""
                UPDATE device_session SET revoked_at = ?, revoked_reason = 'REPLACED'
                WHERE user_id = ? AND installation_id = ? AND revoked_at IS NULL
                """, utc(now), userId, installationId);
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static final RowMapper<SessionWithUser> MAPPER = (rs, n) -> {
        String platform = rs.getString("platform");
        String reason = rs.getString("revoked_reason");
        DeviceSession session = new DeviceSession(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                SessionClient.valueOf(rs.getString("client")),
                platform == null ? null : ClientPlatform.fromHeader(platform).orElseThrow(),
                rs.getObject("installation_id", UUID.class),
                rs.getString("device_model"),
                rs.getObject("token_family", UUID.class),
                rs.getBytes("member_secret_enc"),
                instant(rs, "created_at"),
                instant(rs, "last_used_at"),
                instant(rs, "expires_at"),
                instant(rs, "revoked_at"),
                reason == null ? null : RevocationReason.valueOf(reason),
                rs.getObject("replaced_by", UUID.class));
        return new SessionWithUser(
                session, UserRole.valueOf(rs.getString("user_role")), UserStatus.valueOf(rs.getString("user_status")),
                rs.getBoolean("user_must_change_password"));
    };

    /** Sesión junto con el rol, el estado y si tiene que cambiar la contraseña (AUTH-R22), actuales de su usuario. */
    public record SessionWithUser(DeviceSession session, UserRole role, UserStatus status, boolean mustChangePassword) {}
}
