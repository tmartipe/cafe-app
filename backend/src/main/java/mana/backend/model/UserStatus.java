package mana.backend.model;

/** Estado de {@code app_user}. Solo {@code ACTIVE} puede iniciar sesión o renovar tokens. */
public enum UserStatus {
    ACTIVE,
    DISABLED,
    DELETED
}
