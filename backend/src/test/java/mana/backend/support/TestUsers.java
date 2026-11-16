package mana.backend.support;

import java.time.Instant;
import java.util.UUID;
import mana.backend.common.id.UuidV7;
import mana.backend.model.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;

/** Crea usuarios directo en la base para los tests (el registro llega en SCRUM-40). */
public final class TestUsers {

    private TestUsers() {}

    public static UUID insert(JdbcTemplate jdbc, UserRole role) {
        UUID id = UuidV7.generate(Instant.now());
        jdbc.update("INSERT INTO app_user (id, email, role) VALUES (?, ?, ?)",
                id, "user-" + id + "@example.com", role.name());
        return id;
    }

    public static void setStatus(JdbcTemplate jdbc, UUID id, String status) {
        jdbc.update("UPDATE app_user SET status = ? WHERE id = ?", status, id);
    }
}
