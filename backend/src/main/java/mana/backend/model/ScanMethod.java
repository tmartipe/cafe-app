package mana.backend.model;

/** Cómo se identificó al socio en caja (PTS-R3, R5). */
public enum ScanMethod {
    /** QR escaneado con la cámara o un lector (TOTP de 30 s). */
    QR,
    /** Código de caja de 8 dígitos tipeado por el staff (TOTP de 180 s). */
    CODE
}
