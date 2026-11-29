package mana.backend.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.List;
import mana.backend.config.properties.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Access tokens JWT firmados con RS256 (design.md). La clave privada llega en {@code JWT_SIGNING_KEY}
 * como PEM PKCS#8; la pública se deriva de ella.
 */
@Configuration(proxyBeanMethods = false)
class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    RSAKey jwtSigningKey(AuthProperties properties) {
        String pem = properties.jwtSigningKey();
        KeyPair keyPair;
        if (pem == null || pem.isBlank()) {
            if (!properties.devKeys()) {
                throw new IllegalStateException(
                        "Falta JWT_SIGNING_KEY (clave privada RSA en PEM PKCS#8). Ver design.md, Configuración.");
            }
            log.warn("JWT_SIGNING_KEY vacía: se genera una clave RSA temporal (solo desarrollo). "
                    + "Los tokens emitidos dejan de valer al reiniciar.");
            keyPair = generate();
        } else {
            keyPair = parse(pem);
        }
        try {
            return new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey(keyPair.getPrivate())
                    .keyIDFromThumbprint()
                    .build();
        } catch (JOSEException e) {
            throw new IllegalStateException("No se pudo calcular el kid de la clave JWT", e);
        }
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    /** Valida firma, vencimiento, emisor y que el token sea para la app mobile. */
    @Bean
    JwtDecoder jwtDecoder(RSAKey key, AuthProperties properties) throws JOSEException {
        return decoderFor(key, properties, AccessTokenIssuer.MOBILE_AUDIENCE);
    }

    /**
     * Decoder de una audiencia. El del admin ({@link AccessTokenIssuer#ADMIN_AUDIENCE}) no es un bean: lo usa solo la
     * cadena del admin, y un segundo {@code JwtDecoder} en el contexto confundiría a la de la app.
     */
    static JwtDecoder decoderFor(RSAKey key, AuthProperties properties, String audience) throws JOSEException {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        JwtClaimValidator<List<String>> audienceValidator = new JwtClaimValidator<>(
                JwtClaimNames.AUD, aud -> aud != null && aud.contains(audience));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()), audienceValidator));
        return decoder;
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA no disponible", e);
        }
    }

    static KeyPair parse(String pem) {
        String base64 = pem
                .replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            var privateKey = (RSAPrivateCrtKey) factory.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
            var publicKey = factory.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new KeyPair(publicKey, privateKey);
        } catch (IllegalArgumentException | ClassCastException | NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("JWT_SIGNING_KEY no es una clave privada RSA en PEM PKCS#8", e);
        }
    }
}
