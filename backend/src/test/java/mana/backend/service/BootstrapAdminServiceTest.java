package mana.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import mana.backend.TestcontainersConfiguration;
import mana.backend.config.properties.BootstrapAdminProperties;
import mana.backend.model.UserRole;
import mana.backend.service.BootstrapAdminService.Outcome;
import mana.backend.support.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** SCRUM-57 / AUTH-R20: bootstrap del primer ADMIN. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BootstrapAdminServiceTest {

    @Autowired BootstrapAdminService bootstrap;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;

    private String email;

    @BeforeEach
    void noAdmins() {
        // La base es compartida con otros tests que crean ADMINs: para este test, que no haya ninguno.
        jdbc.update("UPDATE app_user SET role = 'MANAGER' WHERE role = 'ADMIN'");
        email = "admin-" + UUID.randomUUID() + "@mana.local";
    }

    @Test
    @DisplayName("Sin ADMIN y con las variables: lo crea verificado, con 'debe cambiar la contraseña' y el nombre")
    void createsFirstAdmin() {
        Outcome outcome = bootstrap.bootstrap(new BootstrapAdminProperties(" " + email.toUpperCase() + " ", "una-contraseña-larga", "Tomás"));

        assertThat(outcome).isEqualTo(Outcome.CREATED);
        Map<String, Object> row = jdbc.queryForMap("""
                SELECT u.role, u.email_verified, u.must_change_password, u.password_hash, u.terms_version, p.first_name
                FROM app_user u JOIN profile p ON p.user_id = u.id WHERE u.email = ?""", email);
        assertThat(row.get("role")).isEqualTo("ADMIN");
        assertThat(row.get("email_verified")).isEqualTo(true);
        assertThat(row.get("must_change_password")).isEqualTo(true);
        assertThat(passwords.matches("una-contraseña-larga", (String) row.get("password_hash"))).isTrue();
        assertThat(row.get("terms_version")).isNull();
        assertThat(row.get("first_name")).isEqualTo("Tomás");
    }

    @Test
    @DisplayName("Si ya hay un ADMIN no hace nada, aunque las variables estén definidas")
    void doesNothingIfAnAdminExists() {
        TestUsers.insert(jdbc, UserRole.ADMIN);

        Outcome outcome = bootstrap.bootstrap(new BootstrapAdminProperties(email, "una-contraseña-larga", null));

        assertThat(outcome).isEqualTo(Outcome.ADMIN_EXISTS);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM app_user WHERE email = ?", Integer.class, email)).isZero();
    }

    @Test
    @DisplayName("Sin variables: avisa y no crea nada; el nombre por defecto es 'Administrador'")
    void notConfiguredAndDefaultName() {
        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties(null, null, null))).isEqualTo(Outcome.NOT_CONFIGURED);
        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties(email, "", " "))).isEqualTo(Outcome.NOT_CONFIGURED);
        assertThat(adminCount()).isZero();

        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties(email, "una-contraseña-larga", " "))).isEqualTo(Outcome.CREATED);
        assertThat(jdbc.queryForObject(
                "SELECT p.first_name FROM profile p JOIN app_user u ON u.id = p.user_id WHERE u.email = ?", String.class, email))
                .isEqualTo("Administrador");
    }

    @Test
    @DisplayName("Contraseña corta, email inválido o email de otra cuenta: no crea el ADMIN")
    void invalidConfiguration() {
        UUID customer = TestUsers.insert(jdbc, UserRole.CUSTOMER);
        String taken = jdbc.queryForObject("SELECT email::text FROM app_user WHERE id = ?", String.class, customer);

        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties(email, "corta", null))).isEqualTo(Outcome.INVALID_CONFIG);
        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties("no-es-email", "una-contraseña-larga", null)))
                .isEqualTo(Outcome.INVALID_CONFIG);
        assertThat(bootstrap.bootstrap(new BootstrapAdminProperties(taken, "una-contraseña-larga", null))).isEqualTo(Outcome.EMAIL_TAKEN);
        assertThat(adminCount()).isZero();
        assertThat(jdbc.queryForObject("SELECT role FROM app_user WHERE id = ?", String.class, customer)).isEqualTo("CUSTOMER");
    }

    @Test
    @DisplayName("Dos instancias que arrancan a la vez crean un solo ADMIN (advisory lock)")
    void concurrentBootstrapCreatesOne() throws Exception {
        BootstrapAdminProperties config = new BootstrapAdminProperties(email, "una-contraseña-larga", null);
        BootstrapAdminProperties other = new BootstrapAdminProperties("otro-" + email, "una-contraseña-larga", null);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Outcome>> results = pool.invokeAll(List.<Callable<Outcome>>of(
                    () -> bootstrap.bootstrap(config), () -> bootstrap.bootstrap(other)));

            assertThat(results.stream().map(BootstrapAdminServiceTest::get).toList())
                    .containsExactlyInAnyOrder(Outcome.CREATED, Outcome.ADMIN_EXISTS);
            assertThat(adminCount()).isOne();
        } finally {
            pool.shutdownNow();
        }
    }

    private int adminCount() {
        return jdbc.queryForObject("SELECT count(*) FROM app_user WHERE role = 'ADMIN'", Integer.class);
    }

    private static Outcome get(Future<Outcome> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
