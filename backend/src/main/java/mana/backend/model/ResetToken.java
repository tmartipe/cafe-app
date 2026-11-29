package mana.backend.model;

/** {@code resetToken} para definir la contraseña nueva (AUTH-R9) y cuántos segundos vale. */
public record ResetToken(String value, long expiresInSeconds) {

    @Override
    public String toString() {
        return "ResetToken[expiresIn=" + expiresInSeconds + "]"; // AUTH-NF3
    }
}
