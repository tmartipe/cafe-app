package mana.backend.security;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import mana.backend.config.properties.AuthProperties;
import mana.backend.model.UserRole;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Emite access tokens (AUTH-R5): {@code sub} = id del usuario, {@code sid} = sesión que lo emitió,
 * {@code role} = rol al momento de emitirlo. Duran {@code mana.auth.access-token-ttl} (15 min).
 */
@Component
public class AccessTokenIssuer {

    public static final String MOBILE_AUDIENCE = "mana-mobile";
    public static final String ADMIN_AUDIENCE = "mana-admin";
    public static final String ROLE_CLAIM = "role";
    public static final String SESSION_CLAIM = "sid";

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public AccessTokenIssuer(JwtEncoder encoder, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public String issue(UUID userId, UserRole role, UUID sessionId, String audience) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim(ROLE_CLAIM, role.name())
                .claim(SESSION_CLAIM, sessionId.toString())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long ttlSeconds() {
        return properties.accessTokenTtl().toSeconds();
    }
}
