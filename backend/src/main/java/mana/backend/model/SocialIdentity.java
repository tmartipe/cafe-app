package mana.backend.model;

/**
 * Identidad validada de un proveedor de login social (AUTH-R3).
 *
 * @param subject el {@code sub} del proveedor: identifica a la persona aunque cambie de email
 * @param email email normalizado; el proveedor lo verificó
 * @param firstName nombre para el perfil si hay que crear la cuenta (nunca vacío)
 */
public record SocialIdentity(AuthProvider provider, String subject, String email, String firstName) {

    @Override
    public String toString() {
        return "SocialIdentity[provider=" + provider + "]"; // AUTH-NF3
    }
}
