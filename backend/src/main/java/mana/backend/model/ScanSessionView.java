package mana.backend.model;

import java.time.Instant;
import java.util.UUID;

/** Sesión de escaneo con la ficha del socio (PTS-R3). Créditos, cupones y premios se suman con sus features. */
public record ScanSessionView(UUID id, ScanMethod method, Instant expiresAt, ScannedMember member, int pointsBalance) {}
