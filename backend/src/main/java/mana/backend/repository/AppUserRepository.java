package mana.backend.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import mana.backend.model.LoginCandidate;
import mana.backend.model.MemberAccount;
import mana.backend.model.ScannedMember;
import mana.backend.model.StaffCandidate;
import mana.backend.model.StaffUser;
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

    /**
     * Crea una cuenta de staff con email verificado (AUTH-R20). No acepta términos: esos son de los socios.
     *
     * @throws org.springframework.dao.DuplicateKeyException si el email ya existe
     */
    public void insertStaff(
            UUID id, String email, String passwordHash, UserRole role, String firstName, boolean mustChangePassword, Instant now) {
        if (role == UserRole.CUSTOMER) {
            throw new IllegalArgumentException("insertStaff es para roles de staff");
        }
        OffsetDateTime at = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        jdbc.update("""
                INSERT INTO app_user (id, email, password_hash, email_verified, role, must_change_password, created_at)
                VALUES (?, ?, ?, TRUE, ?, ?, ?)
                """, id, email, passwordHash, role.name(), mustChangePassword, at);
        jdbc.update("INSERT INTO profile (user_id, first_name, updated_at) VALUES (?, ?, ?)", id, firstName, at);
    }

    /** ¿Hay alguna cuenta no eliminada con ese rol? */
    public boolean existsWithRole(UserRole role) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM app_user WHERE role = ? AND status <> 'DELETED')", Boolean.class, role.name()));
    }

    /** Lock de Postgres hasta el fin de la transacción, para tareas que no deben correr en paralelo entre instancias. */
    public void lockAdvisory(long key) {
        jdbc.query("SELECT pg_advisory_xact_lock(?)", rs -> {}, key);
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

    /** Cualquier cuenta por email, con lo que necesita el login del admin (AUTH-R21). */
    public Optional<StaffCandidate> findStaffForLogin(String email) {
        return jdbc.query("""
                SELECT u.id, u.email, u.role, u.status, u.must_change_password, u.password_hash, p.first_name
                FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
                WHERE u.email = ?
                """, (rs, n) -> new StaffCandidate(
                        STAFF_MAPPER.mapRow(rs, n), UserStatus.valueOf(rs.getString("status")), rs.getString("password_hash")),
                email).stream().findFirst();
    }

    /** Cuenta de staff activa por id; vacío si no existe, no está activa o es de un socio. */
    public Optional<StaffUser> findActiveStaff(UUID id) {
        return jdbc.query("""
                SELECT u.id, u.email, u.role, u.must_change_password, p.first_name
                FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
                WHERE u.id = ? AND u.status = 'ACTIVE' AND u.role <> 'CUSTOMER'
                """, STAFF_MAPPER, id).stream().findFirst();
    }

    /** Hash de la contraseña de una cuenta de staff activa; vacío si no existe, no está activa o no tiene contraseña. */
    public Optional<String> findPasswordHash(UUID id) {
        return jdbc.queryForList("""
                SELECT password_hash FROM app_user
                WHERE id = ? AND status = 'ACTIVE' AND role <> 'CUSTOMER' AND password_hash IS NOT NULL
                """, String.class, id).stream().findFirst();
    }

    /** AUTH-R22: contraseña nueva del staff; deja de tener que cambiarla. */
    public void changeStaffPassword(UUID id, String passwordHash) {
        jdbc.update("UPDATE app_user SET password_hash = ?, must_change_password = FALSE WHERE id = ?", passwordHash, id);
    }

    /** Socio por id, para la caja (PTS-R3). */
    public Optional<ScannedMember> findScannedMemberById(UUID id) {
        return jdbc.query(SCANNED_SELECT + " WHERE u.id = ?", SCANNED_MAPPER, id).stream().findFirst();
    }

    /** Socio por número de socio, para el ingreso manual en caja (PTS-R5). */
    public Optional<ScannedMember> findScannedMemberByNumber(long memberNumber) {
        return jdbc.query(SCANNED_SELECT + " WHERE u.member_number = ?", SCANNED_MAPPER, memberNumber).stream().findFirst();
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

    private static final String SCANNED_SELECT = """
            SELECT u.id, u.member_number, u.email_verified, u.role, u.status, p.first_name, p.last_name
            FROM app_user u LEFT JOIN profile p ON p.user_id = u.id
            """;

    private static final RowMapper<ScannedMember> SCANNED_MAPPER = (rs, n) -> new ScannedMember(
            rs.getObject("id", UUID.class),
            rs.getString("first_name"),
            rs.getString("last_name"),
            rs.getLong("member_number"),
            rs.getBoolean("email_verified"),
            UserRole.valueOf(rs.getString("role")),
            UserStatus.valueOf(rs.getString("status")));

    private static final RowMapper<StaffUser> STAFF_MAPPER = (rs, n) -> new StaffUser(
            rs.getObject("id", UUID.class),
            rs.getString("email"),
            rs.getString("first_name"),
            UserRole.valueOf(rs.getString("role")),
            rs.getBoolean("must_change_password"));

    private static final RowMapper<MemberAccount> MAPPER = (rs, n) -> new MemberAccount(
            rs.getObject("id", UUID.class),
            rs.getLong("member_number"),
            rs.getString("email"),
            rs.getBoolean("email_verified"),
            UserRole.valueOf(rs.getString("role")),
            UserStatus.valueOf(rs.getString("status")),
            rs.getString("first_name"));
}
