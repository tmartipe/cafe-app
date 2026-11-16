package mana.backend.model;

import java.time.Instant;
import java.util.UUID;

/** Fila de {@code device_session}: un refresh token emitido (el token en sí nunca se guarda). */
public record DeviceSession(
        UUID id,
        UUID userId,
        SessionClient client,
        ClientPlatform platform,
        UUID installationId,
        String deviceModel,
        UUID tokenFamily,
        byte[] memberSecretEnc,
        Instant createdAt,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant revokedAt,
        RevocationReason revokedReason,
        UUID replacedBy) {

    public boolean isActive(Instant now) {
        return revokedAt == null && now.isBefore(expiresAt);
    }
}
