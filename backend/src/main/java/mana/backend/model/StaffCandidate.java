package mana.backend.model;

/** Cuenta encontrada por email en el login del admin, con su estado y el hash de la contraseña. */
public record StaffCandidate(StaffUser user, UserStatus status, String passwordHash) {

    @Override
    public String toString() {
        return "StaffCandidate[id=" + user.id() + ", role=" + user.role() + "]"; // AUTH-NF3: nunca el hash
    }
}
