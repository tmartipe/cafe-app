package mana.backend.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Contrato: {@code openapi-admin.yaml#/components/schemas/ScanSessionRequest}. El código del QR o el número de
 * socio, nunca los dos (PTS-R3, R5).
 */
public record ScanSessionRequest(@Size(min = 1, max = 128) String code, @Min(1) Long memberNumber) {

    @AssertTrue(message = "Mandá el código del QR o el número de socio, uno solo")
    public boolean isExactlyOne() {
        return (code == null) != (memberNumber == null);
    }

    @Override
    public String toString() {
        return "ScanSessionRequest[manual=" + (memberNumber != null) + "]"; // el código no va a los logs
    }
}
