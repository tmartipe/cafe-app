package mana.backend.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Configuración de seguridad base.
 *
 * <p>Expone el health check y los endpoints públicos de la API mobile. El resto de {@code /api/mobile/v1/**}
 * exige un access token JWT válido (SCRUM-36); todo lo demás se niega. La API admin se agrega en SCRUM-58.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    /** Endpoints mobile que no requieren token (contrato: {@code security: []}). */
    static final String[] PUBLIC_MOBILE_ENDPOINTS = {
        "/api/mobile/v1/app-config",
        "/api/mobile/v1/auth/register",
        "/api/mobile/v1/auth/login",
        "/api/mobile/v1/auth/password/forgot",
        "/api/mobile/v1/auth/password/reset/verify",
        "/api/mobile/v1/auth/password/reset",
        "/api/mobile/v1/auth/oauth/google",
        "/api/mobile/v1/auth/refresh",
        "/api/mobile/v1/auth/logout"};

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
            .oauth2ResourceServer(oauth -> oauth
                .authenticationEntryPoint(problemHandlers)
                .accessDeniedHandler(problemHandlers)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers(PUBLIC_MOBILE_ENDPOINTS).permitAll()
                .requestMatchers("/api/mobile/v1/**").authenticated()
                .anyRequest().denyAll());
        return http.build();
    }

    /** El claim {@code role} del access token se convierte en la autoridad {@code ROLE_<rol>}. */
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(AccessTokenIssuer.ROLE_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
