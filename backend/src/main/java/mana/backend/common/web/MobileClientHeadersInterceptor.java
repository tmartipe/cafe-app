package mana.backend.common.web;

import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.exception.FieldErrorView;
import mana.backend.model.ClientPlatform;
import mana.backend.model.MobileClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Exige {@code X-App-Version} (semver) y {@code X-Platform} ({@code android}/{@code ios}) en toda la API
 * mobile (contrato: parámetros obligatorios de {@code openapi-mobile.yaml}). Si faltan o son inválidos,
 * responde {@code 400 VALIDATION_FAILED} con el detalle por header.
 */
@Component
public class MobileClientHeadersInterceptor implements HandlerInterceptor {

    public static final String APP_VERSION_HEADER = "X-App-Version";
    public static final String PLATFORM_HEADER = "X-Platform";

    /** Mismo patrón que el contrato. */
    static final Pattern APP_VERSION = Pattern.compile("^[0-9]+\\.[0-9]+\\.[0-9]+([-+][0-9A-Za-z.-]+)?$");

    private final MessageSource messageSource;

    public MobileClientHeadersInterceptor(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Locale locale = LocaleContextHolder.getLocale();
        List<FieldErrorView> errors = new ArrayList<>();

        String version = request.getHeader(APP_VERSION_HEADER);
        if (version == null || version.isBlank()) {
            errors.add(error(APP_VERSION_HEADER, ErrorCodes.FIELD_REQUIRED, "header.required", locale));
        } else if (version.length() > 32 || !APP_VERSION.matcher(version).matches()) {
            errors.add(error(APP_VERSION_HEADER, ErrorCodes.FIELD_INVALID_FORMAT, "header.invalid", locale));
        }

        String platformHeader = request.getHeader(PLATFORM_HEADER);
        Optional<ClientPlatform> platform = ClientPlatform.fromHeader(platformHeader);
        if (platformHeader == null || platformHeader.isBlank()) {
            errors.add(error(PLATFORM_HEADER, ErrorCodes.FIELD_REQUIRED, "header.required", locale));
        } else if (platform.isEmpty()) {
            errors.add(error(PLATFORM_HEADER, ErrorCodes.FIELD_INVALID_VALUE, "header.invalid", locale));
        }

        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        request.setAttribute(MobileClient.REQUEST_ATTRIBUTE, new MobileClient(version, platform.orElseThrow()));
        return true;
    }

    private FieldErrorView error(String header, String code, String messageKey, Locale locale) {
        String message = messageSource.getMessage(messageKey, new Object[] {header}, header, locale);
        return new FieldErrorView(header, code, message);
    }
}
