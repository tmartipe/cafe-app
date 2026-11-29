package mana.backend.model;

/** Por qué se revocó una {@code device_session}. */
public enum RevocationReason {
    /** Se usó su refresh token y se reemplazó por una sesión nueva de la misma familia (AUTH-R6). */
    ROTATED,
    /** Se presentó un refresh token ya rotado: se revoca toda la familia (AUTH-R6). */
    REUSE_DETECTED,
    /** El mismo usuario inició sesión de nuevo desde la misma instalación (AUTH-R25). */
    REPLACED,
    /** El usuario cerró sesión (AUTH-R8). */
    LOGOUT,
    /** Se vinculó Google o Apple a una cuenta con el email sin verificar: se cierran sus sesiones (AUTH-R3). */
    ACCOUNT_CLAIMED,
    /** El socio definió una contraseña nueva con el código de recuperación: se cierran todas sus sesiones (AUTH-R10). */
    PASSWORD_RESET,
    /** Sesión de staff sin uso durante 12 h (AUTH-R23). */
    IDLE_TIMEOUT,
    /** El usuario cambió la contraseña: se cierran sus otras sesiones (AUTH-R10). */
    PASSWORD_CHANGED
}
