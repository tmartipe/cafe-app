package mana.backend.controller;

import java.util.UUID;
import mana.backend.dto.StaffUserResponse;
import mana.backend.service.StaffAuthService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** {@code getStaffMe}: el staff logueado ({@code openapi-admin.yaml}, tag {@code account}). */
@RestController
class AdminMeController {

    private final StaffAuthService staffAuth;

    AdminMeController(StaffAuthService staffAuth) {
        this.staffAuth = staffAuth;
    }

    @GetMapping("/api/admin/v1/me")
    StaffUserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return StaffUserResponse.from(staffAuth.me(UUID.fromString(jwt.getSubject())));
    }
}
