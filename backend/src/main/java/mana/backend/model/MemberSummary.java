package mana.backend.model;

import java.util.UUID;

/** Lo que la app necesita del socio al iniciar sesión ({@code MemberSummary} del contrato). */
public record MemberSummary(UUID id, long memberNumber, String firstName, boolean emailVerified) {}
