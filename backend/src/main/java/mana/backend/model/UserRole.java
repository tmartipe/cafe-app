package mana.backend.model;

/** Rol de {@code app_user}. Los de staff son jerárquicos: {@code ADMIN ⊃ MANAGER ⊃ STAFF} (architecture.md §2). */
public enum UserRole {
    CUSTOMER,
    STAFF,
    MANAGER,
    ADMIN
}
