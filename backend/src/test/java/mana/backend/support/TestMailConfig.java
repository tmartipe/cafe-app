package mana.backend.support;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reemplaza el SMTP en todos los tests de contexto completo. Es un {@code @Configuration} común (no
 * {@code @TestConfiguration}) para que lo levante el component scan de la aplicación.
 */
@Configuration(proxyBeanMethods = false)
public class TestMailConfig {

    @Bean
    CapturingMailSender mailSender() {
        return new CapturingMailSender();
    }
}
