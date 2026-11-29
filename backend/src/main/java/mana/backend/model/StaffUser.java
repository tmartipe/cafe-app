package mana.backend.model;

import java.util.UUID;

/** Cuenta de staff como la ve el admin (contrato: {@code common.yaml#/components/schemas/StaffUser}). */
public record StaffUser(UUID id, String email, String firstName, UserRole role, boolean mustChangePassword) {}
