package mana.mobile.app.data.auth

import androidx.compose.runtime.Composable

/** Google Sign-In for iOS llega con SCRUM-49 (necesita el SDK de Google en Xcode y probarlo en una Mac). */
@Composable
actual fun rememberGoogleSignIn(webClientId: String?): GoogleSignIn = Unavailable

private object Unavailable : GoogleSignIn {
    override val isAvailable = false

    override suspend fun requestIdToken(nonce: String) = GoogleCredentialResult.Failed
}
