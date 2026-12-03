package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.ScanMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code member_scan_session} (migraciones V8 y V9). */
@Repository
public class ScanSessionRepository {

    private final JdbcTemplate jdbc;

    public ScanSessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * @param codeStep paso aceptado: de 30 s si es QR, de 180 s si es código de caja
     * @throws org.springframework.dao.DuplicateKeyException si ese {@code (socio, método, paso)} ya abrió una sesión
     *     (PTS-R4)
     */
    public void insert(UUID id, UUID memberId, UUID staffId, ScanMethod method, long codeStep, Instant createdAt, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO member_scan_session (id, member_id, staff_id, method, code_step, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, memberId, staffId, method.name(), codeStep, utc(createdAt), utc(expiresAt));
    }

    /** Sesión vigente: socio, método y vencimiento. Vacío si no existe o venció. */
    public Optional<ActiveScanSession> findActive(UUID id, Instant now) {
        return jdbc.query("""
                SELECT member_id, staff_id, method, expires_at FROM member_scan_session
                WHERE id = ? AND expires_at > ?
                """, (rs, n) -> new ActiveScanSession(
                        id,
                        rs.getObject("member_id", UUID.class),
                        rs.getObject("staff_id", UUID.class),
                        ScanMethod.valueOf(rs.getString("method")),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()),
                id, utc(now)).stream().findFirst();
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    public record ActiveScanSession(UUID id, UUID memberId, UUID staffId, ScanMethod method, Instant expiresAt) {}
}
