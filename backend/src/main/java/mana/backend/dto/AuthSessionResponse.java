package mana.backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import mana.backend.model.AuthResult;

/** Contrato: {@code openapi-mobile.yaml#/components/schemas/AuthSession} (AUTH-R5). */
public record AuthSessionResponse(
        TokenPairResponse tokens,
        String memberSecret,
        @JsonProperty("isNewAccount") boolean isNewAccount, // sin esto Jackson lo publicaría como "newAccount"
        MemberSummaryResponse user) {

    public static AuthSessionResponse from(AuthResult result) {
        return new AuthSessionResponse(
                TokenPairResponse.from(result.session().tokens()),
                result.session().memberSecret(),
                result.newAccount(),
                MemberSummaryResponse.from(result.member()));
    }

    @Override
    public String toString() {
        return "AuthSessionResponse[user=" + user.id() + "]"; // AUTH-NF3
    }
}
