package mana.backend.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProblemBodyTest {

    @Test
    void escapesJsonForSecurityHandlers() {
        String json = ProblemBody.toJson(401, "AUTH_UNAUTHENTICATED", "Necesitás \"iniciar\" sesión\n");

        assertThat(json).isEqualTo(
                "{\"type\":\"about:blank\",\"title\":\"Necesitás \\\"iniciar\\\" sesión\\n\",\"status\":401,"
                        + "\"code\":\"AUTH_UNAUTHENTICATED\"}");
    }
}
