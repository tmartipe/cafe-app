package mana.backend.platform.web;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;

class ProblemDetailsHandlerTest {

    record SampleRequest(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 12) String password) {}

    @RestController
    static class SampleController {
        @PostMapping("/sample")
        String create(@Valid @RequestBody SampleRequest request) {
            return "ok";
        }

        @GetMapping("/conflict")
        String conflict() {
            throw new ApiException(HttpStatus.CONFLICT, "AUTH_EMAIL_TAKEN");
        }

        @GetMapping("/rate-limited")
        String rateLimited() {
            throw new RateLimitExceededException(42);
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("detalle interno que no debe salir");
        }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);

        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mvc = MockMvcBuilders.standaloneSetup(new SampleController())
                .setControllerAdvice(new ProblemDetailsHandler(new ProblemMessages(messageSource)))
                .setValidator(validator)
                .setLocaleResolver(new FixedLocaleResolver(Locale.forLanguageTag("es-AR")))
                .build();
    }

    @Test
    @DisplayName("Una ApiException responde Problem Details con su status, code y título en es-AR")
    void apiException() throws Exception {
        mvc.perform(get("/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("AUTH_EMAIL_TAKEN"))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$", not(hasKey("properties"))));
    }

    @Test
    @DisplayName("Los errores de validación responden VALIDATION_FAILED con el motivo por campo")
    void validationErrors() throws Exception {
        mvc.perform(post("/sample")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"no-es-email\",\"password\":\"corta\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.title").value("Hay datos inválidos"))
                .andExpect(jsonPath("$.errors[?(@.field == 'email')].code").value(hasItem("INVALID_FORMAT")))
                .andExpect(jsonPath("$.errors[?(@.field == 'password')].code").value(hasItem("TOO_SHORT")))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
    }

    @Test
    @DisplayName("Un campo obligatorio faltante responde REQUIRED y uno demasiado largo TOO_LONG")
    void requiredAndTooLong() throws Exception {
        mvc.perform(post("/sample")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"una-contraseña-demasiado-larga\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'email')].code").value(hasItem("REQUIRED")))
                .andExpect(jsonPath("$.errors[?(@.field == 'password')].code").value(hasItem("TOO_LONG")));
    }

    @Test
    @DisplayName("Un JSON mal formado responde VALIDATION_FAILED")
    void malformedJson() throws Exception {
        mvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON).content("{no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("RATE_LIMITED incluye el header Retry-After")
    void rateLimited() throws Exception {
        mvc.perform(get("/rate-limited"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    }

    @Test
    @DisplayName("Un error inesperado responde INTERNAL_ERROR sin exponer el detalle interno")
    void unexpectedError() throws Exception {
        mvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$", not(hasKey("detail"))));
    }

    @Test
    @DisplayName("Un método no soportado responde METHOD_NOT_ALLOWED")
    void methodNotAllowed() throws Exception {
        mvc.perform(post("/conflict"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
