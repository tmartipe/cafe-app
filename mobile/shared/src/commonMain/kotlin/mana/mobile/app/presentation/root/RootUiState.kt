package mana.mobile.app.presentation.root

import mana.mobile.app.Platform
import mana.mobile.app.data.local.SessionUser
import mana.mobile.app.data.remote.dto.AppConfigDto
import mana.mobile.app.data.session.SessionState
import mana.mobile.app.domain.StartupDecision

/** Qué muestra la raíz de la app (design.md, Mobile: la navegación reacciona a `SessionState`). */
sealed interface RootUiState {
    /** Splash: falta `app-config` o leer la sesión guardada. */
    data object Loading : RootUiState

    data class UpdateRequired(val storeUrl: String) : RootUiState

    /** Sin sesión: bienvenida (AUTH-R0). */
    data class Welcome(val options: WelcomeOptions) : RootUiState

    /**
     * Con sesión válida: directo al home (AUTH-R0). Recién registrado, primero "Ingresá el código" (AUTH-R2).
     */
    data class Home(val user: SessionUser, val promptEmailVerification: Boolean = false) : RootUiState

    companion object {
        fun from(decision: StartupDecision?, session: SessionState, platform: Platform): RootUiState = when {
            decision == null -> Loading
            decision is StartupDecision.UpdateRequired -> UpdateRequired(decision.storeUrl)
            session is SessionState.Unknown -> Loading
            session is SessionState.LoggedIn -> Home(session.user, session.promptEmailVerification)
            else -> Welcome(WelcomeOptions.from((decision as StartupDecision.Continue).config, platform))
        }
    }
}

/**
 * Opciones de la bienvenida (AUTH-R0). Los botones sociales dependen de `features` de `app-config`, y
 * Apple solo existe en iOS. Sin `app-config` (sin conexión) se ofrece solo email y los términos van sin enlace.
 */
data class WelcomeOptions(
    val showGoogle: Boolean,
    val showApple: Boolean,
    val termsUrl: String?,
    val privacyUrl: String?,
    /** Versión vigente que se envía al registrarse (AUTH-R1). `null` sin `app-config`: no se puede registrar. */
    val termsVersion: String? = null,
) {
    companion object {
        fun from(config: AppConfigDto?, platform: Platform) = WelcomeOptions(
            showGoogle = config?.features?.googleSignIn == true,
            showApple = platform == Platform.IOS && config?.features?.appleSignIn == true,
            termsUrl = config?.terms?.termsUrl,
            privacyUrl = config?.terms?.privacyUrl,
            termsVersion = config?.terms?.version,
        )
    }
}
