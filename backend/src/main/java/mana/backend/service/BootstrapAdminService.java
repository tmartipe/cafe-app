package mana.backend.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import mana.backend.common.id.UuidV7;
import mana.backend.config.properties.BootstrapAdminProperties;
import mana.backend.model.PasswordPolicy;
import mana.backend.model.UserRole;
import mana.backend.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Crea el primer ADMIN al arrancar (AUTH-R20, SCRUM-57). Si ya hay un ADMIN no hace nada, aunque las variables
 * estén definidas; si no hay y faltan, avisa en el log y el backend arranca igual. Corre en una transacción con
 * un advisory lock, así dos instancias que arrancan juntas no lo crean dos veces.
 */
@Service
public class BootstrapAdminService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminService.class);
    /** Clave del {@code pg_advisory_xact_lock}: cualquier número fijo y propio de este proceso. */
    static final long LOCK_KEY = 0x6d616e61_61646d6eL; // "manaadmn"

    /** Resultado, para el log y los tests. */
    public enum Outcome { CREATED, ADMIN_EXISTS, NOT_CONFIGURED, INVALID_CONFIG, EMAIL_TAKEN }

    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transactions;
    private final BootstrapAdminProperties properties;
    private final Clock clock;

    public BootstrapAdminService(
            AppUserRepository users,
            PasswordEncoder passwords,
            TransactionTemplate transactions,
            BootstrapAdminProperties properties,
            Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        bootstrap(properties);
    }

    public Outcome bootstrap(BootstrapAdminProperties config) {
        Outcome outcome = transactions.execute(status -> {
            users.lockAdvisory(LOCK_KEY);
            if (users.existsWithRole(UserRole.ADMIN)) {
                return Outcome.ADMIN_EXISTS;
            }
            if (!config.isComplete()) {
                log.warn("No hay ningún ADMIN y faltan BOOTSTRAP_ADMIN_EMAIL o BOOTSTRAP_ADMIN_PASSWORD: "
                        + "no se va a poder entrar al panel admin hasta definirlas y reiniciar.");
                return Outcome.NOT_CONFIGURED;
            }
            String email = RegistrationService.normalizeEmail(config.email());
            if (!PasswordPolicy.isValidEmail(email) || !PasswordPolicy.isValid(config.password())) {
                log.warn("BOOTSTRAP_ADMIN_EMAIL no es un email válido o BOOTSTRAP_ADMIN_PASSWORD no tiene entre {} y {} "
                        + "caracteres: no se creó el ADMIN.", PasswordPolicy.MIN_LENGTH, PasswordPolicy.MAX_LENGTH);
                return Outcome.INVALID_CONFIG;
            }
            Instant now = clock.instant();
            UUID id = UuidV7.generate(now);
            try {
                users.insertStaff(id, email, passwords.encode(config.password()), UserRole.ADMIN, config.name(), true, now);
            } catch (DuplicateKeyException e) {
                status.setRollbackOnly();
                log.warn("No se creó el ADMIN: {} ya pertenece a otra cuenta.", email);
                return Outcome.EMAIL_TAKEN;
            }
            log.info("Se creó el primer ADMIN ({}); tiene que cambiar la contraseña al entrar.", email);
            return Outcome.CREATED;
        });
        return outcome;
    }
}
