package mana.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Contrato: {@code openapi-admin.yaml#/components/schemas/ScanSessionRequest}. El contenido del QR
 * ({@code CAFE1:<memberId>:<totp>}) o el código de caja de 8 dígitos (PTS-R3, R5). No se acepta el número de socio
 * (PTS-R5c).
 */
public record ScanSessionRequest(@NotBlank @Size(max = 128) String code) {

    @Override
    public String toString() {
        return "ScanSessionRequest[***]"; // el código no va a los logs
    }
}
