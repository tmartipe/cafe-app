package mana.backend.model;

/** Cuenta encontrada por email en el login, con el hash de su contraseña ({@code null} si no tiene). */
public record LoginCandidate(MemberAccount account, String passwordHash) {

    @Override
    public String toString() {
        return "LoginCandidate[" + account + "]"; // AUTH-NF3: nunca el hash
    }
}
