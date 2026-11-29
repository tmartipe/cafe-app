package mana.backend.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;
import mana.backend.config.properties.AdminApiProperties;
import mana.backend.config.properties.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad de las dos APIs (constitution P8):
 *
 * <ul>
 *   <li>{@code /api/admin/**}: exige {@code X-BFF-Key} antes que nada (AUTH-R26) y access tokens con audiencia
 *       {@code mana-admin} de roles de staff.
 *   <li>{@code /api/mobile/**}: access tokens con audiencia {@code mana-mobile} y rol {@code CUSTOMER}.
 * </ul>
 *
 * Un token de una API nunca sirve en la otra. Todo lo demás, salvo el health check, se niega.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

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

    /** Endpoints admin sin bearer (solo {@code X-BFF-Key}; contrato: {@code security: [bffKey]}). */
    static final String[] PUBLIC_ADMIN_ENDPOINTS = {
        "/api/admin/v1/auth/login",
        "/api/admin/v1/auth/refresh",
        "/api/admin/v1/auth/logout"};

    static final String[] STAFF_ROLES = {"STAFF", "MANAGER", "ADMIN"};

    @Bean
    @Order(1)
    SecurityFilterChain adminSecurityFilterChain(
            HttpSecurity http,
            ProblemSecurityHandlers problemHandlers,
            AdminApiProperties adminApi,
            RSAKey key,
            AuthProperties properties) throws Exception {
        if (adminApi.bffApiKey() == null) {
            log.warn("BFF_API_KEY no está definida: la API admin va a responder 401 a todo.");
        }
        base(http, problemHandlers)
            .securityMatcher("/api/admin/**")
            .addFilterBefore(new BffKeyFilter(adminApi.bffApiKey(), problemHandlers), BearerTokenAuthenticationFilter.class)
            .oauth2ResourceServer(oauth -> oauth
                .authenticationEntryPoint(problemHandlers)
                .accessDeniedHandler(problemHandlers)
                .jwt(jwt -> jwt
                    .decoder(adminDecoder(key, properties))
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_ADMIN_ENDPOINTS).permitAll()
                .requestMatchers("/api/admin/v1/**").hasAnyRole(STAFF_ROLES)
                .anyRequest().denyAll());
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http, ProblemSecurityHandlers problemHandlers)
            throws Exception {
        base(http, problemHandlers)
            .oauth2ResourceServer(oauth -> oauth
                .authenticationEntryPoint(problemHandlers)
                .accessDeniedHandler(problemHandlers)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/error").permitAll()
                .requestMatchers(PUBLIC_MOBILE_ENDPOINTS).permitAll()
                .requestMatchers("/api/mobile/v1/**").hasRole("CUSTOMER")
                .anyRequest().denyAll());
        return http.build();
    }

    private static HttpSecurity base(HttpSecurity http, ProblemSecurityHandlers problemHandlers) throws Exception {
        return http
            .csrf(csrf -> csrf.disable()) // APIs stateless; el BFF maneja el CSRF del admin.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .exceptionHandling(e -> e
                .authenticationEntryPoint(problemHandlers)
                .accessDeniedHandler(problemHandlers));
    }

    private static org.springframework.security.oauth2.jwt.JwtDecoder adminDecoder(RSAKey key, AuthProperties properties)
            throws JOSEException {
        return JwtConfig.decoderFor(key, properties, AccessTokenIssuer.ADMIN_AUDIENCE);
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
