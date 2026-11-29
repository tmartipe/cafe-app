package mana.backend.dto;

import mana.backend.model.StaffUser;

/** Contrato: {@code common.yaml#/components/schemas/StaffUser}. */
public record StaffUserResponse(String id, String email, String firstName, String role, boolean mustChangePassword) {

    public static StaffUserResponse from(StaffUser user) {
        return new StaffUserResponse(user.id().toString(), user.email(), user.firstName(), user.role().name(), user.mustChangePassword());
    }
}
