package mana.mobile.app.data.auth

import androidx.compose.runtime.Composable

/** Resultado de pedirle a la plataforma un idToken de Google. */
sealed interface GoogleCredentialResult {
    data class Success(val idToken: String) : GoogleCredentialResult {
        override fun toString() = "Success(****)" // AUTH-NF3
    }

    /** El usuario cerró el selector de cuentas. */
    data object Cancelled : GoogleCredentialResult

    /** No hay cuentas de Google en el dispositivo. */
    data object NoAccounts : GoogleCredentialResult

    data object Failed : GoogleCredentialResult
}

/**
 * Sign in with Google de la plataforma (design.md, Login social). Android usa Credential Manager con el Web
 * client ID como `serverClientId`; iOS todavía no está (SCRUM-49) y devuelve [isAvailable] `false`.
 */
interface GoogleSignIn {
    val isAvailable: Boolean

    /** Pide el idToken. [nonce] queda dentro del token y el backend verifica que coincida. */
    suspend fun requestIdToken(nonce: String): GoogleCredentialResult
}

/** Necesita la Activity actual para mostrar el selector, por eso se obtiene desde Compose. */
@Composable
expect fun rememberGoogleSignIn(webClientId: String?): GoogleSignIn
