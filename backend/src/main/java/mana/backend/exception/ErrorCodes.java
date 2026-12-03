package mana.backend.exception;

/**
 * Códigos de error transversales. Cada módulo define los suyos (ej. {@code AUTH_EMAIL_TAKEN}) con
 * el mismo formato: MAYÚSCULAS_CON_GUIONES_BAJOS, estables en el tiempo (constitution §3).
 */
public final class ErrorCodes {

    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String AUTH_UNAUTHENTICATED = "AUTH_UNAUTHENTICATED";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String NOT_FOUND = "NOT_FOUND";
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    public static final String NOT_ACCEPTABLE = "NOT_ACCEPTABLE";
    public static final String CONFLICT = "CONFLICT";
    public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    // Autenticación (design.md 01, Errores)
    public static final String AUTH_INVALID_CREDENTIALS = "AUTH_INVALID_CREDENTIALS";
    public static final String AUTH_REFRESH_INVALID = "AUTH_REFRESH_INVALID";
    public static final String AUTH_EMAIL_TAKEN = "AUTH_EMAIL_TAKEN";
    public static final String AUTH_TERMS_OUTDATED = "AUTH_TERMS_OUTDATED";
    public static final String AUTH_EMAIL_ALREADY_VERIFIED = "AUTH_EMAIL_ALREADY_VERIFIED";
    public static final String AUTH_EMAIL_NOT_VERIFIED = "AUTH_EMAIL_NOT_VERIFIED";
    public static final String AUTH_CODE_INVALID = "AUTH_CODE_INVALID";
    public static final String AUTH_CODE_EXPIRED = "AUTH_CODE_EXPIRED";
    public static final String AUTH_CODE_ATTEMPTS_EXCEEDED = "AUTH_CODE_ATTEMPTS_EXCEEDED";
    public static final String AUTH_OAUTH_TOKEN_INVALID = "AUTH_OAUTH_TOKEN_INVALID";
    public static final String AUTH_ACCOUNT_DISABLED = "AUTH_ACCOUNT_DISABLED";
    public static final String AUTH_RESET_TOKEN_INVALID = "AUTH_RESET_TOKEN_INVALID";
    public static final String AUTH_PASSWORD_CHANGE_REQUIRED = "AUTH_PASSWORD_CHANGE_REQUIRED";
    public static final String AUTH_CURRENT_PASSWORD_INVALID = "AUTH_CURRENT_PASSWORD_INVALID";
    public static final String AUTH_PASSWORD_REUSED = "AUTH_PASSWORD_REUSED";

    // Tarjeta de puntos (design.md 02)
    public static final String MEMBER_CODE_INVALID = "MEMBER_CODE_INVALID";
    public static final String MEMBER_CODE_EXPIRED = "MEMBER_CODE_EXPIRED";
    public static final String MEMBER_CODE_ALREADY_USED = "MEMBER_CODE_ALREADY_USED";
    public static final String MEMBER_CODE_AMBIGUOUS = "MEMBER_CODE_AMBIGUOUS";
    public static final String MEMBER_NOT_FOUND = "MEMBER_NOT_FOUND";
    public static final String MEMBER_DISABLED = "MEMBER_DISABLED";
    public static final String SCAN_SESSION_NOT_FOUND = "SCAN_SESSION_NOT_FOUND";

    /** Motivos de {@link FieldErrorView#code()} (contrato: {@code FieldError.code}). */
    public static final String FIELD_REQUIRED = "REQUIRED";
    public static final String FIELD_INVALID_FORMAT = "INVALID_FORMAT";
    public static final String FIELD_TOO_SHORT = "TOO_SHORT";
    public static final String FIELD_TOO_LONG = "TOO_LONG";
    public static final String FIELD_OUT_OF_RANGE = "OUT_OF_RANGE";
    public static final String FIELD_INVALID_VALUE = "INVALID_VALUE";

    private ErrorCodes() {}

    /** Código por defecto cuando el error viene de Spring y no de una {@link ApiException}. */
    public static String forStatus(int status) {
        return switch (status) {
            case 400 -> VALIDATION_FAILED;
            case 401 -> AUTH_UNAUTHENTICATED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 409 -> CONFLICT;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 429 -> RATE_LIMITED;
            default -> status >= 500 ? INTERNAL_ERROR : VALIDATION_FAILED;
        };
    }
}
