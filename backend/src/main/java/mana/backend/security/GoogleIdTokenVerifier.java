package mana.backend.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import mana.backend.config.properties.GoogleAuthProperties;
import mana.backend.exception.ApiException;
import mana.backend.exception.ErrorCodes;
import mana.backend.model.AuthProvider;
import mana.backend.model.SocialIdentity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Valida el idToken de Google (design.md, Login social): firma contra las JWKs de Google (Nimbus las
 * cachea), vencimiento, {@code iss}, que {@code aud} sea uno de nuestros client IDs, que el email esté
 * verificado y que el {@code nonce} sea el que generó la app (evita reusar un token robado).
 *
 * <p>No es un {@code JwtDecoder} de Spring a propósito: el resource server usa el de nuestros access tokens.
 */
@Component
public class GoogleIdTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(GoogleIdTokenVerifier.class);
    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");

    private final NimbusJwtDecoder decoder;

    @Autowired
    public GoogleIdTokenVerifier(GoogleAuthProperties properties) {
        this(NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri()).jwsAlgorithm(SignatureAlgorithm.RS256).build(),
                properties.clientIds());
        if (properties.clientIds().isEmpty()) {
            log.warn("GOOGLE_OAUTH_CLIENT_IDS vacío: el login con Google va a rechazar todos los tokens.");
        }
    }

    /** Para tests: tokens firmados con una clave propia en lugar de la de Google. */
    public static GoogleIdTokenVerifier withPublicKey(RSAPublicKey key, List<String> clientIds) {
        return new GoogleIdTokenVerifier(NimbusJwtDecoder.withPublicKey(key).build(), clientIds);
    }

    private GoogleIdTokenVerifier(NimbusJwtDecoder decoder, List<String> clientIds) {
        OAuth2TokenValidator<Jwt> issuer = new JwtClaimValidator<String>(JwtClaimNames.ISS, ISSUERS::contains);
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                JwtClaimNames.AUD, aud -> aud != null && aud.stream().anyMatch(clientIds::contains));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), issuer, audience));
        this.decoder = decoder;
    }

    /**
     * @throws ApiException {@code 401 AUTH_OAUTH_TOKEN_INVALID} si el token no es válido, no es para nosotros,
     *     no trae un email verificado o el nonce no coincide
     */
    public SocialIdentity verify(String idToken, String expectedNonce) {
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException e) {
            log.info("idToken de Google rechazado: {}", e.getMessage());
            throw invalid();
        }
        String nonce = jwt.getClaimAsString("nonce");
        if (nonce == null || !MessageDigest.isEqual(
                nonce.getBytes(StandardCharsets.UTF_8), expectedNonce.getBytes(StandardCharsets.UTF_8))) {
            throw invalid();
        }
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))) {
            throw invalid();
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        return new SocialIdentity(AuthProvider.GOOGLE, jwt.getSubject(), normalized, firstName(jwt, normalized));
    }

    private static String firstName(Jwt jwt, String email) {
        for (String claim : List.of("given_name", "name")) {
            String value = jwt.getClaimAsString(claim);
            if (value != null && !value.isBlank()) {
                return truncate(value.strip());
            }
        }
        return truncate(email.substring(0, email.indexOf('@')));
    }

    private static String truncate(String name) {
        return name.length() <= 80 ? name : name.substring(0, 80);
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, ErrorCodes.AUTH_OAUTH_TOKEN_INVALID);
    }
}
