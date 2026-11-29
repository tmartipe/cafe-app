package mana.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import mana.backend.dto.AuthSessionResponse;
import mana.backend.dto.ForgotPasswordRequest;
import mana.backend.dto.GoogleLoginRequest;
import mana.backend.dto.LoginRequest;
import mana.backend.dto.RefreshTokenRequest;
import mana.backend.dto.RegisterRequest;
import mana.backend.dto.ResetPasswordRequest;
import mana.backend.dto.ResetTokenResponse;
import mana.backend.dto.TokenPairResponse;
import mana.backend.dto.VerifyEmailRequest;
import mana.backend.dto.VerifyResetCodeRequest;
import mana.backend.service.EmailVerificationService;
import mana.backend.service.LoginService;
import mana.backend.service.PasswordResetService;
import mana.backend.service.RegistrationService;
import mana.backend.service.SocialLoginService;
import mana.backend.service.TokenService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Autenticación de socios en la API mobile ({@code openapi-mobile.yaml}, tag {@code auth}). */
@RestController
@RequestMapping("/api/mobile/v1/auth")
class AuthController {

    private final TokenService tokens;
    private final RegistrationService registration;
    private final EmailVerificationService emailVerification;
    private final SocialLoginService socialLogin;
    private final LoginService login;
    private final PasswordResetService passwordReset;

    AuthController(
            TokenService tokens,
            RegistrationService registration,
            EmailVerificationService emailVerification,
            SocialLoginService socialLogin,
            LoginService login,
            PasswordResetService passwordReset) {
        this.tokens = tokens;
        this.registration = registration;
        this.emailVerification = emailVerification;
        this.socialLogin = socialLogin;
        this.login = login;
        this.passwordReset = passwordReset;
    }

    /** {@code register} (AUTH-R1, R2, R25). Sin bearer. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthSessionResponse register(@Valid @RequestBody RegisterRequest request) {
        return AuthSessionResponse.from(registration.register(request.toModel(), request.device().toModel()));
    }

    /** {@code login} (AUTH-R5, R7, R25): email y contraseña. Sin bearer. */
    @PostMapping("/login")
    AuthSessionResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return AuthSessionResponse.from(
                login.login(request.email(), request.password(), http.getRemoteAddr(), request.device().toModel()));
    }

    /** {@code loginWithGoogle} (AUTH-R3, R25): login o registro. Sin bearer. */
    @PostMapping("/oauth/google")
    AuthSessionResponse loginWithGoogle(@Valid @RequestBody GoogleLoginRequest request) {
        return AuthSessionResponse.from(socialLogin.loginWithGoogle(
                request.idToken(), request.nonce(), request.acceptedTermsVersion(), request.device().toModel()));
    }

    /** {@code verifyEmail} (AUTH-R2). */
    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VerifyEmailRequest request) {
        emailVerification.verify(userId(jwt), request.code());
    }

    /** {@code resendVerificationEmail} (AUTH-R2): un reenvío por minuto. */
    @PostMapping("/verify-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resendVerificationEmail(@AuthenticationPrincipal Jwt jwt) {
        emailVerification.resend(userId(jwt));
    }

    /** {@code forgotPassword} (AUTH-R9, R9b): siempre {@code 202}, exista o no el email. Sin bearer. */
    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
        passwordReset.forgot(request.email(), http.getRemoteAddr());
    }

    /** {@code verifyPasswordResetCode} (AUTH-R9): código → {@code resetToken} de 10 minutos. Sin bearer. */
    @PostMapping("/password/reset/verify")
    ResetTokenResponse verifyPasswordResetCode(@Valid @RequestBody VerifyResetCodeRequest request) {
        return ResetTokenResponse.from(passwordReset.verify(request.email(), request.code()));
    }

    /** {@code resetPassword} (AUTH-R9, R10): contraseña nueva; revoca todas las sesiones. Sin bearer. */
    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordReset.reset(request.resetToken(), request.newPassword());
    }

    /** {@code refreshTokens}: rota el refresh token (AUTH-R6). No requiere bearer. */
    @PostMapping("/refresh")
    TokenPairResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return TokenPairResponse.from(tokens.refresh(request.refreshToken()));
    }

    /** {@code logout} (AUTH-R8): idempotente; sin bearer, así funciona con el access token vencido. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshTokenRequest request) {
        tokens.logout(request.refreshToken());
    }

    private static UUID userId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
