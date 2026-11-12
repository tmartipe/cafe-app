package mana.backend.platform.logging;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Oculta credenciales y secretos antes de que lleguen a un log (AUTH-NF3).
 *
 * <p>Cubre las formas en que suelen aparecer: campos JSON, pares {@code clave=valor}, headers
 * {@code Authorization} y {@code X-BFF-Key}, JWT y refresh tokens. Es una red de seguridad: el código
 * igual no debe loguear estos datos a propósito.
 */
public final class SensitiveDataMasker {

    static final String MASK = "***";

    private static final String SENSITIVE_KEYS =
            "password|currentPassword|newPassword|accessToken|refreshToken|resetToken|idToken|memberSecret|"
                    + "secret|token|apiKey|bffKey";

    private record Rule(Pattern pattern, String replacement) {}

    private static final List<Rule> RULES = List.of(
            // "password": "valor"  (JSON)
            new Rule(Pattern.compile("(?i)(\"(?:" + SENSITIVE_KEYS + ")\"\\s*:\\s*\")[^\"]*(\")"), "$1" + MASK + "$2"),
            // "code": "123456"  (códigos de verificación de 6 dígitos; los códigos de error no se tocan)
            new Rule(Pattern.compile("(\"code\"\\s*:\\s*\")\\d{6}(\")"), "$1" + MASK + "$2"),
            // password=valor  (toString de objetos, query strings, form data)
            new Rule(Pattern.compile("(?i)\\b(" + SENSITIVE_KEYS + ")=([^\\s,&;)\\]}]+)"), "$1=" + MASK),
            // Authorization: Bearer xxx  /  X-BFF-Key: xxx
            new Rule(Pattern.compile("(?i)(authorization\\s*[:=]\\s*)(bearer\\s+|basic\\s+)?[^\\s,;]+"), "$1$2" + MASK),
            new Rule(Pattern.compile("(?i)(x-bff-key\\s*[:=]\\s*)[^\\s,;]+"), "$1" + MASK),
            // JWT sueltos
            new Rule(Pattern.compile("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]+"), MASK),
            // Refresh tokens opacos (rt_…)
            new Rule(Pattern.compile("\\brt_[A-Za-z0-9_-]+"), "rt_" + MASK));

    private SensitiveDataMasker() {}

    public static String mask(String message) {
        if (message == null || message.isEmpty()) {
            return message;
        }
        String result = message;
        for (Rule rule : RULES) {
            Matcher m = rule.pattern().matcher(result);
            if (m.find()) {
                result = m.replaceAll(rule.replacement());
            }
        }
        return result;
    }
}
