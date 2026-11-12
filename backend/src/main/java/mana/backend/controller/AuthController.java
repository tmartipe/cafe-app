package mana.backend.controller;

import jakarta.validation.Valid;
import mana.backend.dto.RefreshTokenRequest;
import mana.backend.dto.TokenPairResponse;
import mana.backend.service.TokenService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Autenticación de socios en la API mobile ({@code openapi-mobile.yaml}, tag {@code auth}). */
@RestController
@RequestMapping("/api/mobile/v1/auth")
class AuthController {

    private final TokenService tokens;

    AuthController(TokenService tokens) {
        this.tokens = tokens;
    }

    /** {@code refreshTokens}: rota el refresh token (AUTH-R6). No requiere bearer. */
    @PostMapping("/refresh")
    TokenPairResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return TokenPairResponse.from(tokens.refresh(request.refreshToken()));
    }
}
