package mana.backend;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Verifica que los módulos solo se comuniquen por sus APIs públicas (constitution §3). */
class ModularityTests {

    @Test
    void verifiesModularStructure() {
        ApplicationModules.of(BackendApplication.class).verify();
    }
}
