package mana.mobile.app.data.remote.dto

import kotlinx.serialization.Serializable

/** `AppConfig` de `api/openapi-mobile.yaml` (versión del contrato 1.0.0). */
@Serializable
data class AppConfigDto(
    val minSupportedVersion: String,
    val latestVersion: String,
    val storeUrl: String,
    val terms: TermsDto,
    val features: FeaturesDto,
)

@Serializable
data class TermsDto(
    val version: String,
    val termsUrl: String,
    val privacyUrl: String,
)

/** Los flags que la app no conoce se ignoran (`ignoreUnknownKeys`). */
@Serializable
data class FeaturesDto(
    val googleSignIn: Boolean = false,
    val appleSignIn: Boolean = false,
)
