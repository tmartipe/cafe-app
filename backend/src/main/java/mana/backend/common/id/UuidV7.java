package mana.backend.common.id;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * Genera UUIDv7 (RFC 9562): 48 bits de milisegundos Unix seguidos de bits aleatorios. Son ordenables
 * por fecha de creación, lo que mantiene compactos los índices (constitution §3).
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private UuidV7() {}

    public static UUID generate(Instant now) {
        byte[] random = new byte[10];
        RANDOM.nextBytes(random);

        long millis = now.toEpochMilli() & 0xFFFF_FFFF_FFFFL;
        long msb = (millis << 16) | 0x7000L | ((random[0] & 0x0FL) << 8) | (random[1] & 0xFFL);

        long lsb = 0;
        for (int i = 2; i < 10; i++) {
            lsb = (lsb << 8) | (random[i] & 0xFFL);
        }
        lsb = (lsb & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L; // variante RFC
        return new UUID(msb, lsb);
    }
}
