package mana.backend.model.event;

import java.util.UUID;

/**
 * Un socio pidió recuperar la contraseña (AUTH-R9). Como {@link UserRegistered}, no lleva el código: lo genera el
 * listener, así la respuesta sale enseguida y el tiempo no delata si el email existe.
 */
public record PasswordResetRequested(UUID userId) {}
