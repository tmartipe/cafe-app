package mana.backend.platform.logging;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * Reemplaza {@code %m} / {@code %msg} / {@code %message} de Logback por el mensaje enmascarado.
 * Se registra en {@code logback-spring.xml}.
 */
public class MaskingMessageConverter extends MessageConverter {

    @Override
    public String convert(ILoggingEvent event) {
        return SensitiveDataMasker.mask(super.convert(event));
    }
}
