package mana.mobile.app.ui.verify

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import mana.mobile.app.presentation.verify.VerifyEmailUiState
import mana.mobile.app.presentation.verify.VerifyMessage
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.error_network
import mana.mobile.app.resources.verify_body
import mana.mobile.app.resources.verify_code_label
import mana.mobile.app.resources.verify_code_sent
import mana.mobile.app.resources.verify_later
import mana.mobile.app.resources.verify_needs_new_code
import mana.mobile.app.resources.verify_resend
import mana.mobile.app.resources.verify_resend_in
import mana.mobile.app.resources.verify_submit
import mana.mobile.app.resources.verify_title
import mana.mobile.app.resources.verify_wrong_code
import org.jetbrains.compose.resources.stringResource

/** Callbacks de la pantalla del código. */
data class VerifyEmailActions(
    val onCodeChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onResend: () -> Unit,
    val onLater: () -> Unit,
)

/** "Ingresá el código" (SCRUM-43, AUTH-R2). No es bloqueante: "Hacerlo después" va al home. */
@Composable
fun VerifyEmailScreen(state: VerifyEmailUiState, actions: VerifyEmailActions, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(Res.string.verify_title), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(Res.string.verify_body), style = MaterialTheme.typography.bodyLarge)

        OutlinedTextField(
            value = state.code,
            onValueChange = actions.onCodeChange,
            label = { Text(stringResource(Res.string.verify_code_label)) },
            isError = state.message == VerifyMessage.WRONG_CODE || state.message == VerifyMessage.NEEDS_NEW_CODE,
            singleLine = true,
            enabled = !state.submitting,
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )

        state.message?.let { message ->
            val isError = message != VerifyMessage.CODE_SENT
            Text(
                stringResource(
                    when (message) {
                        VerifyMessage.WRONG_CODE -> Res.string.verify_wrong_code
                        VerifyMessage.NEEDS_NEW_CODE -> Res.string.verify_needs_new_code
                        VerifyMessage.CODE_SENT -> Res.string.verify_code_sent
                        VerifyMessage.NETWORK -> Res.string.error_network
                    },
                ),
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(onClick = actions.onSubmit, enabled = state.canSubmit, modifier = Modifier.fillMaxWidth()) {
            if (state.submitting) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(2.dp))
            } else {
                Text(stringResource(Res.string.verify_submit))
            }
        }
        OutlinedButton(onClick = actions.onResend, enabled = state.canResend, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (state.resendCooldown > 0) {
                    stringResource(Res.string.verify_resend_in, state.resendCooldown)
                } else {
                    stringResource(Res.string.verify_resend)
                },
            )
        }
        TextButton(onClick = actions.onLater, enabled = !state.submitting, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.verify_later))
        }
    }
}
