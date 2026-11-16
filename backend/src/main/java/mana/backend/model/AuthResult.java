package mana.backend.model;

/** Resultado de registro o login: la sesión emitida y el socio. */
public record AuthResult(IssuedSession session, MemberSummary member, boolean newAccount) {}
