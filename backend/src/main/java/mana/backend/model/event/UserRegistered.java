package mana.backend.model.event;

import java.util.UUID;

/**
 * Se creó una cuenta de socio con email (dominio identity). No lleva secretos: el código de verificación
 * lo genera el listener, porque el evento queda guardado en el registro de publicaciones.
 */
public record UserRegistered(UUID userId) {}
