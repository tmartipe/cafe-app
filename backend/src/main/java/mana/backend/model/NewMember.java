package mana.backend.model;

import java.util.Objects;

/** Datos de un registro con email ya validados y normalizados (AUTH-R1). */
public record NewMember(String email, String password, String firstName, String termsVersion) {

    public NewMember {
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(firstName, "firstName");
        Objects.requireNonNull(termsVersion, "termsVersion");
    }

    @Override
    public String toString() {
        return "NewMember[termsVersion=" + termsVersion + "]"; // AUTH-NF3: sin email ni contraseña en logs
    }
}
