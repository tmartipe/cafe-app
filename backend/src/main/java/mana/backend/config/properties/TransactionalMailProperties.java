package mana.backend.config.properties;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Emails transaccionales ({@code mana.mail.*}). El servidor SMTP es {@code spring.mail.*}. */
@Validated
@ConfigurationProperties(prefix = "mana.mail")
public record TransactionalMailProperties(@NotBlank String from) {}
