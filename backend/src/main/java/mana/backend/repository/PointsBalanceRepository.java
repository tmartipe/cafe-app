package mana.backend.repository;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acceso a {@code points_balance} (migración V8). Sin fila, el saldo es 0. */
@Repository
public class PointsBalanceRepository {

    private final JdbcTemplate jdbc;

    public PointsBalanceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int balanceOf(UUID memberId) {
        return jdbc.queryForList("SELECT balance FROM points_balance WHERE member_id = ?", Integer.class, memberId)
                .stream().findFirst().orElse(0);
    }
}
