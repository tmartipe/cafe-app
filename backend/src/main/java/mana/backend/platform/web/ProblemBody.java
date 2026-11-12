package mana.backend.platform.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Arma el cuerpo JSON del error con la forma exacta del contrato ({@code common.yaml#Problem}).
 *
 * <p>Se construye a mano en lugar de serializar {@code ProblemDetail}: así los miembros de extensión
 * ({@code code}, {@code errors}) quedan en la raíz sin depender del mixin de Jackson.
 */
public final class ProblemBody {

    private ProblemBody() {}

    public static Map<String, Object> of(
            int status,
            String code,
            String title,
            String detail,
            List<FieldErrorView> errors,
            Map<String, Object> extra) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", title);
        body.put("status", status);
        if (detail != null && !detail.isBlank()) {
            body.put("detail", detail);
        }
        body.put("code", code);
        if (errors != null && !errors.isEmpty()) {
            body.put("errors", errors);
        }
        if (extra != null) {
            extra.forEach(body::putIfAbsent);
        }
        return body;
    }

    /** Serialización mínima a JSON para los handlers de seguridad, que corren fuera de Spring MVC. */
    public static String toJson(int status, String code, String title) {
        return "{\"type\":\"about:blank\",\"title\":" + quote(title) + ",\"status\":" + status
                + ",\"code\":" + quote(code) + "}";
    }

    private static String quote(String value) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
