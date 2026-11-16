package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.MemberAccount;
import mana.backend.model.UserRole;
import mana.backend.model.UserStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** Acceso a {@code app_user} y {@code profile} (migración V3). */
@Repository
public class AppUserRepository {

    private final JdbcTemplate jdbc;

    public AppUserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Crea un socio con su perfil y devuelve el número de socio asignado.
     *
     * @throws org.springframework.dao.DuplicateKeyException si el email ya existe (citext, sin distinguir mayúsculas)
     */
    public long insertCustomer(
            UUID id, String email, String passwordHash, String firstName, String termsVersion, Instant now) {
        OffsetDateTime at = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        Long memberNumber = jdbc.queryForObject("""
                INSERT INTO app_user (id, email, password_hash, role, terms_version, terms_accepted_at, created_at)
                VALUES (?, ?, ?, 'CUSTOMER', ?, ?, ?)
                RETURNING member_number
                """, Long.class, id, email, passwordHash, termsVersion, at, at);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, ?, ?)", id, firstName, at);
        return memberNumber;
    }

    public Optional<MemberAccount> findById(UUID id) {
        return jdbc.query("""
                SELECT u.id, u.member_number, u.email, u.email_verified, u.role, u.status, p.first_name
                FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
                WHERE u.id = ?
                """, MAPPER, id).stream().findFirst();
    }

    /** Marca el email como verificado. Devuelve {@code false} si ya lo estaba. */
    public boolean markEmailVerified(UUID id) {
        return jdbc.update("UPDATE app_user SET email_verified = TRUE WHERE id = ? AND email_verified = FALSE", id) == 1;
    }

    private static final RowMapper<MemberAccount> MAPPER = (rs, n) -> new MemberAccount(
            rs.getObject("id", UUID.class),
            rs.getLong("member_number"),
            rs.getString("email"),
            rs.getBoolean("email_verified"),
            UserRole.valueOf(rs.getString("role")),
            UserStatus.valueOf(rs.getString("status")),
            rs.getString("first_name"));
}
