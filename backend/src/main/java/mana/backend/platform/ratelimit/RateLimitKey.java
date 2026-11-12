package mana.backend.platform.ratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;

/**
 * Clave de un límite: un nombre (ej. {@code "login"}) más las partes que lo identifican (email, IP…).
 * Solo se guarda su SHA-256, así la tabla no contiene datos personales.
 */
public record RateLimitKey(String hash) {

    public RateLimitKey {
        Objects.requireNonNull(hash);
        if (hash.length() != 64) {
            throw new IllegalArgumentException("hash SHA-256 inválido");
        }
    }

    public static RateLimitKey of(String name, String... parts) {
        StringBuilder raw = new StringBuilder(Objects.requireNonNull(name));
        for (String part : parts) {
            raw.append('|').append(part == null ? "" : part.trim().toLowerCase(Locale.ROOT));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.toString().getBytes(StandardCharsets.UTF_8));
            return new RateLimitKey(HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
