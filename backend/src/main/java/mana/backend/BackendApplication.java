package mana.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulithic;

/**
 * Backend de Maná App: monolito modular con un módulo de Spring Modulith por feature
 * (ver specs/constitution.md §3 y specs/architecture.md §6).
 */
@Modulithic(sharedModules = "platform")
@SpringBootApplication
public class BackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(BackendApplication.class, args);
    }
}
