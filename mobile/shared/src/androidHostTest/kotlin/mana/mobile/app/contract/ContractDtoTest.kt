package mana.mobile.app.contract

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import mana.mobile.app.data.remote.dto.AppConfigDto
import mana.mobile.app.data.remote.dto.AuthSessionDto
import mana.mobile.app.data.remote.dto.DeviceDto
import mana.mobile.app.data.remote.dto.ForgotPasswordRequestDto
import mana.mobile.app.data.remote.dto.GoogleLoginRequestDto
import mana.mobile.app.data.remote.dto.LoginRequestDto
import mana.mobile.app.data.remote.dto.MemberSummaryDto
import mana.mobile.app.data.remote.dto.RefreshTokenRequestDto
import mana.mobile.app.data.remote.dto.RegisterRequestDto
import mana.mobile.app.data.remote.dto.ResetPasswordRequestDto
import mana.mobile.app.data.remote.dto.ResetTokenDto
import mana.mobile.app.data.remote.dto.VerifyResetCodeRequestDto
import mana.mobile.app.data.remote.dto.VerifyEmailRequestDto
import mana.mobile.app.data.remote.dto.TokenPairDto
import mana.mobile.app.data.remote.dto.FeaturesDto
import mana.mobile.app.data.remote.dto.FieldErrorDto
import mana.mobile.app.data.remote.dto.ProblemDto
import mana.mobile.app.data.remote.dto.TermsDto

/**
 * Los DTOs escritos a mano cumplen el contrato (SCRUM-23). Cada DTO nuevo suma acá su par de tests:
 * el ejemplo del contrato se decodifica, y el DTO serializado valida contra el esquema.
 */
class ContractDtoTest {

    // ---------------------------------------------------------------- app-config

    @Test
    fun appConfigExampleDecodes() {
        val dto = Contract.decode(AppConfigDto.serializer(), Contract.responseExample(Contract.MOBILE, "getAppConfig", "200"))

        assertEquals("0.1.0", dto.minSupportedVersion)
        assertEquals(false, dto.features.appleSignIn)
    }

    @Test
    fun appConfigConformsToSchema() {
        val dto = AppConfigDto(
            minSupportedVersion = "0.1.0",
            latestVersion = "0.2.0",
            storeUrl = "https://play.google.com/store/apps/details?id=mana.mobile.app",
            terms = TermsDto("2026-11", "https://mana.example/terminos", "https://mana.example/privacidad"),
            // Los dos en false: con encodeDefaults apagado no se enviarían y el esquema los exige.
            features = FeaturesDto(googleSignIn = false, appleSignIn = false),
        )

        Contract.assertConforms(AppConfigDto.serializer(), dto, Contract.MOBILE, "AppConfig")
    }

    // ---------------------------------------------------------------- sesión y tokens (SCRUM-38)

    @Test
    fun tokenPairExampleDecodes() {
        val example = Contract.doc(Contract.COMMON).at("/components/schemas/TokenPair/examples/0")

        val dto = Contract.decode(TokenPairDto.serializer(), example)

        assertEquals("Bearer", dto.tokenType)
        assertEquals(900, dto.expiresIn)
    }

    @Test
    fun tokenPairConformsToSchema() {
        Contract.assertConforms(TokenPairDto.serializer(), TokenPairDto("eyJ.a.b", "rt_1", "Bearer", 900), Contract.COMMON, "TokenPair")
    }

    @Test
    fun refreshRequestExampleDecodesAndConforms() {
        val dto = Contract.decode(RefreshTokenRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "refreshTokens"))

        Contract.assertConforms(RefreshTokenRequestDto.serializer(), dto, Contract.COMMON, "RefreshTokenRequest")
    }

    @Test
    fun deviceFromLoginExampleDecodesAndConforms() {
        val example = Contract.requestExample(Contract.MOBILE, "login").get("device")

        val dto = Contract.decode(DeviceDto.serializer(), example)

        assertEquals("android", dto.platform)
        Contract.assertConforms(DeviceDto.serializer(), dto, Contract.MOBILE, "Device")
        Contract.assertConforms(DeviceDto.serializer(), dto.copy(model = "Pixel 8"), Contract.MOBILE, "Device")
    }

    @Test
    fun authSessionConformsToSchema() {
        val session = AuthSessionDto(
            tokens = TokenPairDto("eyJ.a.b", "rt_1", "Bearer", 900),
            memberSecret = "A".repeat(52),
            isNewAccount = true,
            user = MemberSummaryDto("0193a6d2-7c4e-7b1a-9f00-3c2d1e0f4a5b", 10234, "Ana", emailVerified = false),
        )

        Contract.assertConforms(AuthSessionDto.serializer(), session, Contract.MOBILE, "AuthSession")
    }

    // ---------------------------------------------------------------- registro y verificación (SCRUM-42/43)

    @Test
    fun registerRequestExampleDecodesAndConforms() {
        val dto = Contract.decode(RegisterRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "register"))

        assertEquals("ana@example.com", dto.email)
        Contract.assertConforms(RegisterRequestDto.serializer(), dto, Contract.MOBILE, "RegisterRequest")
        Contract.assertConforms(
            RegisterRequestDto.serializer(),
            dto.copy(device = dto.device.copy(model = null)),
            Contract.MOBILE,
            "RegisterRequest",
        )
    }

    @Test
    fun verifyEmailRequestExampleDecodesAndConforms() {
        val dto = Contract.decode(VerifyEmailRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "verifyEmail"))

        Contract.assertConforms(VerifyEmailRequestDto.serializer(), dto, Contract.MOBILE, "VerifyEmailRequest")
    }

    @Test
    fun registerResponseExampleDecodes() {
        val dto = Contract.decode(AuthSessionDto.serializer(), Contract.responseExample(Contract.MOBILE, "register", "201"))

        assertEquals(true, dto.isNewAccount)
        assertEquals(false, dto.user.emailVerified)
    }

    // ---------------------------------------------------------------- login con Google (SCRUM-48)

    @Test
    fun googleLoginRequestExampleDecodesAndConforms() {
        val dto = Contract.decode(GoogleLoginRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "loginWithGoogle"))

        Contract.assertConforms(GoogleLoginRequestDto.serializer(), dto, Contract.MOBILE, "GoogleLoginRequest")
        Contract.assertConforms(
            GoogleLoginRequestDto.serializer(),
            dto.copy(nonce = "a".repeat(64), device = dto.device.copy(model = "Pixel 8")),
            Contract.MOBILE,
            "GoogleLoginRequest",
        )
    }

    @Test
    fun loginRequestMatchesTheContract() {
        val dto = Contract.decode(LoginRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "login"))

        Contract.assertConforms(LoginRequestDto.serializer(), dto, Contract.MOBILE, "LoginRequest")
        Contract.assertConforms(
            LoginRequestDto.serializer(),
            dto.copy(device = dto.device.copy(model = "Pixel 8")),
            Contract.MOBILE,
            "LoginRequest",
        )
    }

    // ---------------------------------------------------------------- recuperación de contraseña (SCRUM-51)

    @Test
    fun forgotPasswordRequestMatchesTheContract() {
        val dto = Contract.decode(ForgotPasswordRequestDto.serializer(), Contract.requestExample(Contract.MOBILE, "forgotPassword"))

        Contract.assertConforms(ForgotPasswordRequestDto.serializer(), dto, Contract.MOBILE, "ForgotPasswordRequest")
    }

    @Test
    fun verifyResetCodeRequestMatchesTheContract() {
        val dto = Contract.decode(
            VerifyResetCodeRequestDto.serializer(),
            Contract.requestExample(Contract.MOBILE, "verifyPasswordResetCode"),
        )

        Contract.assertConforms(VerifyResetCodeRequestDto.serializer(), dto, Contract.MOBILE, "VerifyResetCodeRequest")
    }

    @Test
    fun resetTokenResponseExampleDecodes() {
        val dto = Contract.decode(ResetTokenDto.serializer(), Contract.responseExample(Contract.MOBILE, "verifyPasswordResetCode", "200"))

        assertEquals(600L, dto.expiresIn)
        Contract.assertConforms(ResetTokenDto.serializer(), dto, Contract.MOBILE, "ResetTokenResponse")
    }

    @Test
    fun resetPasswordRequestConformsToSchema() {
        Contract.assertConforms(
            ResetPasswordRequestDto.serializer(),
            ResetPasswordRequestDto(resetToken = "eyJ.x.y", newPassword = "una-contraseña-nueva"),
            Contract.MOBILE,
            "ResetPasswordRequest",
        )
    }

    // ---------------------------------------------------------------- errores (Problem)

    @Test
    fun everyProblemExampleDecodes() {
        val examples = Contract.componentResponseExamples(Contract.COMMON) +
            Contract.componentResponseExamples(Contract.MOBILE)

        assertTrue(examples.size >= 10, "se esperaban los ejemplos de error de common y mobile")
        examples.forEach { (name, example) ->
            val problem = Contract.decode(ProblemDto.serializer(), example)
            assertTrue(problem.code.isNotBlank(), "$name sin code")
        }
    }

    @Test
    fun validationProblemKeepsFieldErrors() {
        val problem = Contract.decode(ProblemDto.serializer(), Contract.componentResponseExamples(Contract.COMMON).getValue("BadRequest"))

        assertEquals("VALIDATION_FAILED", problem.code)
        assertEquals("email", problem.errors.single().field)
    }

    @Test
    fun problemConformsToSchema() {
        val problem = ProblemDto(
            title = "Hay datos inválidos",
            status = 400,
            code = "VALIDATION_FAILED",
            errors = listOf(FieldErrorDto("email", "INVALID_FORMAT", "El email no es válido.")),
        )

        Contract.assertConforms(ProblemDto.serializer(), problem, Contract.COMMON, "Problem")
    }

    // ---------------------------------------------------------------- el validador detecta errores

    @Test
    fun validatorRejectsWhatTheContractDoesNotAllow() {
        val missingField = """{"minSupportedVersion":"0.1.0","latestVersion":"0.2.0","storeUrl":"https://x.example",
            "terms":{"version":"1","termsUrl":"https://x.example/t","privacyUrl":"https://x.example/p"},
            "features":{"googleSignIn":true}}"""
        val badFormat = """{"type":"about:blank","title":"x","status":99,"code":"minusculas"}"""

        assertTrue(Contract.validate(missingField, Contract.MOBILE, "AppConfig").isNotEmpty(), "faltaba appleSignIn")
        assertTrue(Contract.validate(badFormat, Contract.COMMON, "Problem").size >= 2, "status y code inválidos")
    }
}
