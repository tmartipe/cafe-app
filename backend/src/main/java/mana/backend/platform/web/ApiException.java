package mana.backend.platform.web;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * Error de negocio que se devuelve al cliente como Problem Details (RFC 9457).
 *
 * <p>Los módulos la lanzan con su código estable, por ejemplo
 * {@code throw new ApiException(HttpStatus.CONFLICT, "AUTH_EMAIL_TAKEN")}. El título se busca en
 * {@code messages.properties} como {@code problem.<CODE>.title}, en el idioma de {@code Accept-Language}.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final String detail;
    private final List<FieldErrorView> fieldErrors;
    private final Map<String, Object> properties;

    public ApiException(HttpStatus status, String code) {
        this(status, code, null, List.of(), Map.of());
    }

    public ApiException(HttpStatus status, String code, String detail) {
        this(status, code, detail, List.of(), Map.of());
    }

    public ApiException(
            HttpStatus status,
            String code,
            String detail,
            List<FieldErrorView> fieldErrors,
            Map<String, Object> properties) {
        super(code + (detail != null ? ": " + detail : ""));
        this.status = status;
        this.code = code;
        this.detail = detail;
        this.fieldErrors = List.copyOf(fieldErrors);
        this.properties = Map.copyOf(properties);
    }

    /** {@code VALIDATION_FAILED} con el detalle por campo. */
    public static ApiException validation(List<FieldErrorView> fieldErrors) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_FAILED, null, fieldErrors, Map.of());
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public String detail() {
        return detail;
    }

    public List<FieldErrorView> fieldErrors() {
        return fieldErrors;
    }

    /** Propiedades extra del Problem (miembros de extensión de RFC 9457). */
    public Map<String, Object> properties() {
        return properties;
    }
}
