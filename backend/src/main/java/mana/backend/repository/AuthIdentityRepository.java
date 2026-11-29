package mana.backend.repository;

import java.util.Optional;
import java.util.UUID;
import mana.backend.model.AuthProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code auth_identity}: proveedores de login social vinculados a cada cuenta (AUTH-R3). */
@Repository
public class AuthIdentityRepository {

    private final JdbcTemplate jdbc;

    public AuthIdentityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> findUserId(AuthProvider provider, String subject) {
        return jdbc.queryForList(
                        "SELECT user_id FROM auth_identity WHERE provider = ? AND subject = ?", UUID.class, provider.name(), subject)
                .stream()
                .findFirst();
    }

    /** Proveedores vinculados a la cuenta, para explicar con cuál inicia sesión (AUTH-R9b). */
    public java.util.List<AuthProvider> providersOf(UUID userId) {
        return jdbc.queryForList("SELECT provider FROM auth_identity WHERE user_id = ? ORDER BY provider", String.class, userId)
                .stream().map(AuthProvider::valueOf).toList();
    }

    /** Vincula el proveedor a la cuenta. Si ya estaba vinculado (otro request en paralelo), no hace nada. */
    public void link(AuthProvider provider, String subject, UUID userId) {
        jdbc.update("""
                INSERT INTO auth_identity (provider, subject, user_id) VALUES (?, ?, ?)
                ON CONFLICT (provider, subject) DO NOTHING
                """, provider.name(), subject, userId);
    }
}
