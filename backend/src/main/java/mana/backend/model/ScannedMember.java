package mana.backend.model;

import java.util.UUID;

/** Socio identificado en caja, con lo que el staff necesita ver (PTS-R3). */
public record ScannedMember(
        UUID id, String firstName, String lastName, long memberNumber, boolean emailVerified, UserRole role, UserStatus status) {}
