package mana.backend.common.id;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void hasVersion7AndRfcVariantAndEmbedsTheTimestamp() {
        Instant now = Instant.parse("2026-11-12T15:00:00.123Z");
        UUID id = UuidV7.generate(now);

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(now.toEpochMilli());
    }

    @Test
    void sortsByCreationTime() {
        UUID earlier = UuidV7.generate(Instant.parse("2026-11-12T15:00:00Z"));
        UUID later = UuidV7.generate(Instant.parse("2026-11-12T15:00:00.001Z"));

        assertThat(earlier.toString()).isLessThan(later.toString());
        assertThat(UuidV7.generate(Instant.EPOCH)).isNotEqualTo(UuidV7.generate(Instant.EPOCH));
    }
}
