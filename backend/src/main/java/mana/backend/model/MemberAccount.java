package mana.backend.model;

import java.util.UUID;

/** Cuenta de {@code app_user} con los datos que usan identity y los emails. */
public record MemberAccount(
        UUID id, long memberNumber, String email, boolean emailVerified, UserRole role, UserStatus status, String firstName) {

    @Override
    public String toString() {
        return "MemberAccount[id=" + id + ", role=" + role + ", status=" + status + "]"; // AUTH-NF3
    }
}
