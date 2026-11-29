package mana.backend.dto;

import mana.backend.model.StaffLoginResult;

/** Contrato: {@code openapi-admin.yaml#/components/schemas/StaffSession} (AUTH-R21). */
public record StaffSessionResponse(TokenPairResponse tokens, StaffUserResponse user) {

    public static StaffSessionResponse from(StaffLoginResult result) {
        return new StaffSessionResponse(TokenPairResponse.from(result.tokens()), StaffUserResponse.from(result.user()));
    }
}
