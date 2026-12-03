package mana.backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.temporal.ChronoUnit;
import mana.backend.model.ScanSessionView;

/** Contrato: {@code openapi-admin.yaml#/components/schemas/ScanSession} (PTS-R3). */
public record ScanSessionResponse(String scanSessionId, String method, String expiresAt, Member member, Points points) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Member(String id, String firstName, String lastName, long memberNumber, boolean emailVerified) {}

    public record Points(int balance) {}

    public static ScanSessionResponse from(ScanSessionView view) {
        var m = view.member();
        return new ScanSessionResponse(
                view.id().toString(),
                view.method().name(),
                view.expiresAt().truncatedTo(ChronoUnit.SECONDS).toString(), // ISO-8601 UTC
                new Member(m.id().toString(), m.firstName(), m.lastName(), m.memberNumber(), m.emailVerified()),
                new Points(view.pointsBalance()));
    }
}
