package mana.backend.platform.web;

import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/** Títulos legibles de los errores, en el idioma de la request (es-AR por defecto). */
@Component
public class ProblemMessages {

    private final MessageSource messageSource;

    public ProblemMessages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String title(String code, Locale locale) {
        String generic = messageSource.getMessage("problem.default.title", null, "Ocurrió un error", locale);
        return messageSource.getMessage("problem." + code + ".title", null, generic, locale);
    }
}
