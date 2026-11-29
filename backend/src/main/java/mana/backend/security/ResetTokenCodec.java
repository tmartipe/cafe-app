package mana.backend.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.RSAKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import mana.backend.config.properties.AuthProperties;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * {@code resetToken} de la recuperación de contraseña (AUTH-R9): JWT RS256 con la misma clave que los access
 * tokens, pero con otra audiencia ({@value #AUDIENCE}), así nunca sirve como access token ni al revés. El
 * decoder es propio (no es un bean) para no interferir con el de la cadena de seguridad.
 */
@Component
public class ResetTokenCodec {

    public static final String AUDIENCE = "mana-password-reset";

    private final JwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final AuthProperties properties;
    private final Clock clock;

    public ResetTokenCodec(JwtEncoder encoder, RSAKey key, AuthProperties properties, Clock clock) throws JOSEException {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
        this.decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps,
                new JwtIssuerValidator(properties.issuer()),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD, aud -> aud != null && aud.contains(AUDIENCE))));
    }

    public String issue(UUID userId, UUID jti, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .audience(List.of(AUDIENCE))
                .id(jti.toString())
                .issuedAt(clock.instant())
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
    }

    /** Usuario y {@code jti} de un token válido y vigente; vacío si la firma, el emisor, la audiencia o el vencimiento fallan. */
    public Optional<Decoded> decode(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            return Optional.of(new Decoded(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getId())));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    public record Decoded(UUID userId, UUID jti) {}
}
