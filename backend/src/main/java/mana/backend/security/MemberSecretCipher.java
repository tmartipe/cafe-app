package mana.backend.security;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import mana.backend.common.crypto.Secrets;
import mana.backend.config.properties.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Cifra el {@code member_secret} con AES-256-GCM antes de guardarlo (design.md). Formato guardado:
 * IV de 12 bytes seguido del texto cifrado con su tag de 16 bytes. La clave es
 * {@code MEMBER_SECRET_ENCRYPTION_KEY}: 32 bytes en Base64.
 */
@Component
public class MemberSecretCipher {

    private static final Logger log = LoggerFactory.getLogger(MemberSecretCipher.class);
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey key;

    public MemberSecretCipher(AuthProperties properties) {
        this.key = new SecretKeySpec(keyBytes(properties), "AES");
    }

    public byte[] encrypt(byte[] plain) {
        byte[] iv = Secrets.randomBytes(IV_BYTES);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain);
            return ByteBuffer.allocate(IV_BYTES + encrypted.length).put(iv).put(encrypted).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el member_secret", e);
        }
    }

    public byte[] decrypt(byte[] stored) {
        if (stored == null || stored.length <= IV_BYTES) {
            throw new IllegalArgumentException("member_secret cifrado inválido");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key,
                    new GCMParameterSpec(TAG_BITS, Arrays.copyOfRange(stored, 0, IV_BYTES)));
            return cipher.doFinal(stored, IV_BYTES, stored.length - IV_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar el member_secret", e);
        }
    }

    private static byte[] keyBytes(AuthProperties properties) {
        String configured = properties.memberSecretKey();
        if (configured == null || configured.isBlank()) {
            if (!properties.devKeys()) {
                throw new IllegalStateException(
                        "Falta MEMBER_SECRET_ENCRYPTION_KEY (32 bytes en Base64). Ver design.md, Configuración.");
            }
            log.warn("MEMBER_SECRET_ENCRYPTION_KEY vacía: se genera una clave temporal (solo desarrollo).");
            return Secrets.randomBytes(32);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(configured.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("MEMBER_SECRET_ENCRYPTION_KEY no es Base64 válido", e);
        }
        if (bytes.length != 32) {
            throw new IllegalStateException("MEMBER_SECRET_ENCRYPTION_KEY debe tener 32 bytes (AES-256)");
        }
        return bytes;
    }
}
