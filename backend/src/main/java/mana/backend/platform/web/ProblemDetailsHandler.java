package mana.backend.platform.web;

import jakarta.validation.ConstraintViolation;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Convierte toda excepción de la API en Problem Details (RFC 9457) con {@code code} estable
 * (constitution §3, architecture.md §5).
 */
@RestControllerAdvice
public class ProblemDetailsHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailsHandler.class);

    private final ProblemMessages messages;

    public ProblemDetailsHandler(ProblemMessages messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Object> handleApiException(ApiException ex) {
        HttpHeaders headers = new HttpHeaders();
        if (ex instanceof RateLimitExceededException rate) {
            headers.set(HttpHeaders.RETRY_AFTER, Long.toString(rate.retryAfterSeconds()));
        }
        return problem(ex.status().value(), ex.code(), ex.detail(), ex.fieldErrors(), ex.properties(), headers);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex) {
        log.error("Error no manejado", ex);
        // Sin detalle: nunca exponer mensajes internos al cliente.
        return problem(500, ErrorCodes.INTERNAL_ERROR, null, List.of(), Map.of(), new HttpHeaders());
    }

    /** Errores de Bean Validation sobre el body (@Valid). */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Locale locale = LocaleContextHolder.getLocale();
        List<FieldErrorView> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new FieldErrorView(fe.getField(), fieldCode(fe), message(fe, locale)))
                .toList();
        return problem(400, ErrorCodes.VALIDATION_FAILED, null, errors, Map.of(), headers);
    }

    /** JSON mal formado o con tipos incorrectos. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return problem(400, ErrorCodes.VALIDATION_FAILED, "El cuerpo del request no es JSON válido.",
                List.of(), Map.of(), headers);
    }

    /** El resto de las excepciones de Spring MVC (404, 405, 415, headers faltantes…). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        int status = statusCode.value();
        return problem(status, ErrorCodes.forStatus(status), null, List.of(), Map.of(), headers);
    }

    private ResponseEntity<Object> problem(
            int status,
            String code,
            String detail,
            List<FieldErrorView> errors,
            Map<String, Object> extra,
            HttpHeaders headers) {
        String title = messages.title(code, LocaleContextHolder.getLocale());
        HttpHeaders out = new HttpHeaders();
        if (headers != null) {
            out.putAll(headers);
        }
        out.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return ResponseEntity.status(status).headers(out).body(ProblemBody.of(status, code, title, detail, errors, extra));
    }

    private String message(FieldError fe, Locale locale) {
        String msg = fe.getDefaultMessage();
        return msg != null ? msg : messages.title(ErrorCodes.VALIDATION_FAILED, locale);
    }

    /** Traduce la anotación de Bean Validation al motivo del contrato. */
    static String fieldCode(FieldError fe) {
        String constraint = fe.getCode() == null ? "" : fe.getCode();
        return switch (constraint) {
            case "NotNull", "NotBlank", "NotEmpty", "AssertTrue" -> ErrorCodes.FIELD_REQUIRED;
            case "Email", "Pattern", "Past", "Future", "PastOrPresent", "FutureOrPresent", "UUID" ->
                    ErrorCodes.FIELD_INVALID_FORMAT;
            case "Min", "Max", "DecimalMin", "DecimalMax", "Positive", "PositiveOrZero", "Negative",
                    "NegativeOrZero", "Range" -> ErrorCodes.FIELD_OUT_OF_RANGE;
            case "Size", "Length" -> sizeCode(fe);
            default -> ErrorCodes.FIELD_INVALID_VALUE;
        };
    }

    private static String sizeCode(FieldError fe) {
        try {
            ConstraintViolation<?> violation = fe.unwrap(ConstraintViolation.class);
            Object min = violation.getConstraintDescriptor().getAttributes().get("min");
            Object value = fe.getRejectedValue();
            int length = value instanceof CharSequence cs ? cs.length()
                    : value instanceof java.util.Collection<?> c ? c.size() : -1;
            if (min instanceof Integer m && length >= 0 && length < m) {
                return ErrorCodes.FIELD_TOO_SHORT;
            }
            return ErrorCodes.FIELD_TOO_LONG;
        } catch (IllegalArgumentException e) {
            return ErrorCodes.FIELD_INVALID_VALUE;
        }
    }
}
