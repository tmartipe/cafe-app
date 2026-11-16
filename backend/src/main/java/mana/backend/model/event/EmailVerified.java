package mana.backend.model.event;

import java.util.UUID;

/** El socio verificó su email (AUTH-R2). */
public record EmailVerified(UUID userId) {}
