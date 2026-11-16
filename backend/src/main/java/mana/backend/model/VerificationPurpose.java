package mana.backend.model;

/** Para qué se emitió un código de 6 dígitos ({@code verification_code.purpose}). */
public enum VerificationPurpose {
    VERIFY_EMAIL,
    RESET_PASSWORD
}
