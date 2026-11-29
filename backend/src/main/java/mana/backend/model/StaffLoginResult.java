package mana.backend.model;

/** Login de staff: los tokens de la sesión del BFF y el usuario (AUTH-R21). */
public record StaffLoginResult(IssuedTokens tokens, StaffUser user) {}
