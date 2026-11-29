package mana.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import mana.backend.dto.ChangePasswordRequest;
import mana.backend.dto.RefreshTokenRequest;
import mana.backend.dto.StaffLoginRequest;
import mana.backend.dto.StaffSessionResponse;
import mana.backend.dto.TokenPairResponse;
import mana.backend.security.AccessTokenIssuer;
import mana.backend.security.ClientIp;
import mana.backend.service.StaffAuthService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Autenticación del staff en la API admin ({@code openapi-admin.yaml}, tag {@code auth}). Solo la llama el BFF. */
@RestController
@RequestMapping("/api/admin/v1/auth")
class AdminAuthController {

    private final StaffAuthService staffAuth;

    AdminAuthController(StaffAuthService staffAuth) {
        this.staffAuth = staffAuth;
    }

    /** {@code staffLogin} (AUTH-R21). */
    @PostMapping("/login")
    StaffSessionResponse login(@Valid @RequestBody StaffLoginRequest request, HttpServletRequest http) {
        return StaffSessionResponse.from(staffAuth.login(request.email(), request.password(), ClientIp.of(http)));
    }

    /** {@code staffRefreshTokens} (AUTH-R23). */
    @PostMapping("/refresh")
    TokenPairResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return TokenPairResponse.from(staffAuth.refresh(request.refreshToken()));
    }

    /** {@code staffChangePassword} (AUTH-R10, R22): tokens nuevos para la sesión actual. */
    @PostMapping("/password/change")
    TokenPairResponse changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = UUID.fromString(jwt.getSubject());
        UUID sessionId = UUID.fromString(jwt.getClaimAsString(AccessTokenIssuer.SESSION_CLAIM));
        return TokenPairResponse.from(staffAuth.changePassword(userId, sessionId, request.currentPassword(), request.newPassword()));
    }

    /** {@code staffLogout} (AUTH-R24). */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshTokenRequest request) {
        staffAuth.logout(request.refreshToken());
    }
}
