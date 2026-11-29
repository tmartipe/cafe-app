package mana.mobile.app.data.remote.dto

import kotlinx.serialization.Serializable

/** `TokenPair` de `api/common.yaml`. */
@Serializable
data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresIn: Long,
) {
    override fun toString() = "TokenPairDto(expiresIn=$expiresIn)" // AUTH-NF3: sin tokens en logs
}

/** `RefreshTokenRequest` de `api/common.yaml`. */
@Serializable
data class RefreshTokenRequestDto(val refreshToken: String) {
    override fun toString() = "RefreshTokenRequestDto(****)"
}

/** `Device` de `api/openapi-mobile.yaml` (AUTH-R25). */
@Serializable
data class DeviceDto(
    val installationId: String,
    val platform: String,
    val model: String? = null,
)

/** `MemberSummary` de `api/openapi-mobile.yaml`. */
@Serializable
data class MemberSummaryDto(
    val id: String,
    val memberNumber: Long,
    val firstName: String,
    val emailVerified: Boolean,
)

/** `AuthSession` de `api/openapi-mobile.yaml`: respuesta de registro, login y login social (AUTH-R5). */
@Serializable
data class AuthSessionDto(
    val tokens: TokenPairDto,
    val memberSecret: String,
    val isNewAccount: Boolean,
    val user: MemberSummaryDto,
) {
    override fun toString() = "AuthSessionDto(user=${user.id}, isNewAccount=$isNewAccount)"
}

/** `RegisterRequest` de `api/openapi-mobile.yaml` (AUTH-R1). */
@Serializable
data class RegisterRequestDto(
    val email: String,
    val password: String,
    val firstName: String,
    val acceptedTermsVersion: String,
    val device: DeviceDto,
) {
    override fun toString() = "RegisterRequestDto(terms=$acceptedTermsVersion)" // AUTH-NF3
}

/** `VerifyEmailRequest` de `api/openapi-mobile.yaml` (AUTH-R2). */
@Serializable
data class VerifyEmailRequestDto(val code: String) {
    override fun toString() = "VerifyEmailRequestDto(******)"
}

/** `LoginRequest` de `api/openapi-mobile.yaml` (AUTH-R5). */
@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String,
    val device: DeviceDto,
) {
    override fun toString() = "LoginRequestDto()" // AUTH-NF3
}

/** `ForgotPasswordRequest` de `api/openapi-mobile.yaml` (AUTH-R9). */
@Serializable
data class ForgotPasswordRequestDto(val email: String) {
    override fun toString() = "ForgotPasswordRequestDto()" // AUTH-NF3
}

/** `VerifyResetCodeRequest` de `api/openapi-mobile.yaml` (AUTH-R9). */
@Serializable
data class VerifyResetCodeRequestDto(val email: String, val code: String) {
    override fun toString() = "VerifyResetCodeRequestDto(code=******)" // AUTH-NF3
}

/** `ResetTokenResponse` de `api/openapi-mobile.yaml` (AUTH-R9). */
@Serializable
data class ResetTokenDto(val resetToken: String, val expiresIn: Long) {
    override fun toString() = "ResetTokenDto(expiresIn=$expiresIn)" // AUTH-NF3
}

/** `ResetPasswordRequest` de `api/openapi-mobile.yaml` (AUTH-R9, R10). */
@Serializable
data class ResetPasswordRequestDto(val resetToken: String, val newPassword: String) {
    override fun toString() = "ResetPasswordRequestDto()" // AUTH-NF3
}

/** `GoogleLoginRequest` de `api/openapi-mobile.yaml` (AUTH-R3). */
@Serializable
data class GoogleLoginRequestDto(
    val idToken: String,
    val nonce: String,
    val acceptedTermsVersion: String,
    val device: DeviceDto,
) {
    override fun toString() = "GoogleLoginRequestDto(terms=$acceptedTermsVersion)" // AUTH-NF3
}
