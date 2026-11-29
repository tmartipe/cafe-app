package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.LoginCandidate;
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
        return insert(id, email, passwordHash, false, firstName, termsVersion, now);
    }

    /** Crea un socio que entró con Google o Apple: email verificado por el proveedor y sin contraseña (AUTH-R3). */
    public long insertSocialCustomer(UUID id, String email, String firstName, String termsVersion, Instant now) {
        return insert(id, email, null, true, firstName, termsVersion, now);
    }

    private long insert(
            UUID id, String email, String passwordHash, boolean emailVerified, String firstName, String termsVersion, Instant now) {
        OffsetDateTime at = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        Long memberNumber = jdbc.queryForObject("""
                INSERT INTO app_user (id, email, password_hash, email_verified, role, terms_version, terms_accepted_at, created_at)
                VALUES (?, ?, ?, ?, 'CUSTOMER', ?, ?, ?)
                RETURNING member_number
                """, Long.class, id, email, passwordHash, emailVerified, termsVersion, at, at);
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

    /** Cuenta y hash de la contraseña para el login (AUTH-R5). El hash es {@code null} si solo usa Google o Apple. */
    public Optional<LoginCandidate> findForLogin(String email) {
        return jdbc.query("""
                SELECT u.id, u.member_number, u.email, u.email_verified, u.role, u.status, p.first_name, u.password_hash
                FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
                WHERE u.email = ?
                """, (rs, n) -> new LoginCandidate(MAPPER.mapRow(rs, n), rs.getString("password_hash")), email)
                .stream().findFirst();
    }

    /** Busca por email (citext: sin distinguir mayúsculas) y bloquea la fila hasta el fin de la transacción. */
    public Optional<MemberAccount> findByEmailForUpdate(String email) {
        return jdbc.query("""
                SELECT u.id, u.member_number, u.email, u.email_verified, u.role, u.status, p.first_name
                FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
                WHERE u.email = ?
                FOR UPDATE OF u
                """, MAPPER, email).stream().findFirst();
    }

    /**
     * AUTH-R3: el dueño del email lo demostró con Google o Apple. Se marca verificado y se borra la contraseña,
     * por si la cargó otra persona antes.
     */
    public void claimWithVerifiedEmail(UUID id) {
        jdbc.update("UPDATE app_user SET email_verified = TRUE, password_hash = NULL WHERE id = ?", id);
    }

    /** Guarda la versión de términos aceptada (AUTH-R1/R3). */
    public void acceptTerms(UUID id, String termsVersion, Instant now) {
        jdbc.update("""
                UPDATE app_user SET terms_version = ?, terms_accepted_at = ?
                WHERE id = ? AND terms_version IS DISTINCT FROM ?
                """, termsVersion, OffsetDateTime.ofInstant(now, ZoneOffset.UTC), id, termsVersion);
    }

    /**
     * AUTH-R9/R10: contraseña nueva tras la recuperación. Recibir el código demostró ser dueño del email, así que
     * también queda verificado.
     */
    public void resetPassword(UUID id, String passwordHash) {
        jdbc.update("UPDATE app_user SET password_hash = ?, email_verified = TRUE WHERE id = ?", passwordHash, id);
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
