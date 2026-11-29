package mana.mobile.app.data.auth

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

@Composable
actual fun rememberGoogleSignIn(webClientId: String?): GoogleSignIn {
    val context = LocalContext.current
    return remember(context, webClientId) { CredentialManagerGoogleSignIn(context, webClientId) }
}

/**
 * Credential Manager con `GetSignInWithGoogleOption` (el botón "Continuar con Google" explícito, que siempre
 * muestra el selector de cuentas). [context] tiene que ser la Activity para poder mostrar la UI.
 */
private class CredentialManagerGoogleSignIn(
    private val context: Context,
    private val webClientId: String?,
) : GoogleSignIn {

    override val isAvailable: Boolean = !webClientId.isNullOrBlank()

    override suspend fun requestIdToken(nonce: String): GoogleCredentialResult {
        val clientId = webClientId?.takeIf { it.isNotBlank() } ?: return GoogleCredentialResult.Failed
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).setNonce(nonce).build())
            .build()
        return try {
            val credential = CredentialManager.create(context).getCredential(context, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleCredentialResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
            } else {
                GoogleCredentialResult.Failed
            }
        } catch (e: GetCredentialCancellationException) {
            GoogleCredentialResult.Cancelled
        } catch (e: NoCredentialException) {
            // También llega acá cuando el client Android (paquete + SHA-1) no coincide: el mensaje lo dice.
            Log.w(TAG, "Sin credenciales: ${e.type} ${e.errorMessage}", e)
            GoogleCredentialResult.NoAccounts
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Falló getCredential: ${e.type} ${e.errorMessage}", e)
            GoogleCredentialResult.Failed
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "idToken de Google ilegible", e)
            GoogleCredentialResult.Failed
        }
    }
}

private const val TAG = "GoogleSignIn"
