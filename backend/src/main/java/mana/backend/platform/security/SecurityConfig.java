package mana.backend.platform.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuración de seguridad base.
 *
 * <p>Expone el health check y los endpoints públicos de la API mobile, y niega todo lo demás.
 * Las cadenas con JWT para /api/mobile/** y /api/admin/** se agregan en SCRUM-36 y SCRUM-58.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    /** Endpoints mobile que no requieren token (contrato: {@code security: []}). */
    static final String[] PUBLIC_MOBILE_ENDPOINTS = {"/api/mobile/v1/app-config"};

    @Bean
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http, ProblemSecurityHandlers problemHandlers)
            throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // API stateless; el BFF maneja CSRF del admin.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .exceptionHandling(e -> e
                .authenticationEntryPoint(problemHandlers)
                .accessDeniedHandler(problemHandlers))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers(PUBLIC_MOBILE_ENDPOINTS).permitAll()
                .anyRequest().denyAll());
        return http.build();
    }
}
