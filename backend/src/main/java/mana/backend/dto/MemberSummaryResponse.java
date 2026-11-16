package mana.backend.dto;

import java.util.UUID;
import mana.backend.model.MemberSummary;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/MemberSummary}. */
public record MemberSummaryResponse(UUID id, long memberNumber, String firstName, boolean emailVerified) {

    public static MemberSummaryResponse from(MemberSummary member) {
        return new MemberSummaryResponse(member.id(), member.memberNumber(), member.firstName(), member.emailVerified());
    }
}
