package mana.mobile.app.ui.reset

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import mana.mobile.app.presentation.reset.PasswordResetUiState
import mana.mobile.app.presentation.reset.ResetMessage
import mana.mobile.app.presentation.reset.ResetStep
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.back
import mana.mobile.app.resources.error_network
import mana.mobile.app.resources.register_email
import mana.mobile.app.resources.register_error_email
import mana.mobile.app.resources.register_error_password
import mana.mobile.app.resources.register_hide_password
import mana.mobile.app.resources.register_password_hint
import mana.mobile.app.resources.register_show_password
import mana.mobile.app.resources.reset_code_body
import mana.mobile.app.resources.reset_email_body
import mana.mobile.app.resources.reset_new_password
import mana.mobile.app.resources.reset_new_password_body
import mana.mobile.app.resources.reset_rate_limited
import mana.mobile.app.resources.reset_save
import mana.mobile.app.resources.reset_send_code
import mana.mobile.app.resources.reset_title
import mana.mobile.app.resources.reset_token_expired
import mana.mobile.app.resources.verify_code_label
import mana.mobile.app.resources.verify_code_sent
import mana.mobile.app.resources.verify_needs_new_code
import mana.mobile.app.resources.verify_resend
import mana.mobile.app.resources.verify_resend_in
import mana.mobile.app.resources.verify_submit
import mana.mobile.app.resources.verify_wrong_code
import org.jetbrains.compose.resources.stringResource

/** Callbacks de la recuperación de contraseña. */
data class PasswordResetActions(
    val onEmailChange: (String) -> Unit,
    val onCodeChange: (String) -> Unit,
    val onNewPasswordChange: (String) -> Unit,
    val onRequestCode: () -> Unit,
    val onSubmitCode: () -> Unit,
    val onSubmitNewPassword: () -> Unit,
    val onBack: () -> Unit,
)

/** Recuperación de contraseña en tres pasos (SCRUM-51, AUTH-R9): email → código → contraseña nueva. */
@Composable
fun PasswordResetScreen(state: PasswordResetUiState, actions: PasswordResetActions, modifier: Modifier = Modifier) {
    val enabled = !state.submitting
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = actions.onBack, enabled = enabled) { Text(stringResource(Res.string.back)) }
        Text(stringResource(Res.string.reset_title), style = MaterialTheme.typography.headlineMedium)

        when (state.step) {
            ResetStep.EMAIL -> EmailStep(state, actions, enabled)
            ResetStep.CODE -> CodeStep(state, actions, enabled)
            ResetStep.NEW_PASSWORD -> NewPasswordStep(state, actions, enabled)
        }

        state.message?.let { message ->
            val info = message == ResetMessage.CODE_SENT
            Text(
                stringResource(message.text()),
                color = if (info) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmailStep(state: PasswordResetUiState, actions: PasswordResetActions, enabled: Boolean) {
    Text(stringResource(Res.string.reset_email_body), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = state.email,
        onValueChange = actions.onEmailChange,
        label = { Text(stringResource(Res.string.register_email)) },
        isError = state.message == ResetMessage.INVALID_EMAIL,
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onRequestCode() }),
        modifier = Modifier.fillMaxWidth(),
    )
    SubmitButton(stringResource(Res.string.reset_send_code), state.submitting, enabled, actions.onRequestCode)
}

@Composable
private fun CodeStep(state: PasswordResetUiState, actions: PasswordResetActions, enabled: Boolean) {
    Text(stringResource(Res.string.reset_code_body, state.email.trim()), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = state.code,
        onValueChange = actions.onCodeChange,
        label = { Text(stringResource(Res.string.verify_code_label)) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onSubmitCode() }),
        modifier = Modifier.fillMaxWidth(),
    )
    SubmitButton(
        stringResource(Res.string.verify_submit),
        state.submitting,
        enabled && state.code.length == PasswordResetUiState.CODE_LENGTH,
        actions.onSubmitCode,
    )
    TextButton(onClick = actions.onRequestCode, enabled = state.canResend, modifier = Modifier.fillMaxWidth()) {
        Text(
            if (state.resendCooldown > 0) stringResource(Res.string.verify_resend_in, state.resendCooldown)
            else stringResource(Res.string.verify_resend),
        )
    }
}

@Composable
private fun NewPasswordStep(state: PasswordResetUiState, actions: PasswordResetActions, enabled: Boolean) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(Res.string.reset_new_password_body), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = state.newPassword,
        onValueChange = actions.onNewPasswordChange,
        label = { Text(stringResource(Res.string.reset_new_password)) },
        isError = state.message == ResetMessage.INVALID_PASSWORD,
        supportingText = { Text(stringResource(Res.string.register_password_hint)) },
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { showPassword = !showPassword }) {
                Text(stringResource(if (showPassword) Res.string.register_hide_password else Res.string.register_show_password))
            }
        },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onSubmitNewPassword() }),
        modifier = Modifier.fillMaxWidth(),
    )
    SubmitButton(stringResource(Res.string.reset_save), state.submitting, enabled, actions.onSubmitNewPassword)
}

@Composable
private fun SubmitButton(label: String, submitting: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (submitting) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(2.dp))
        } else {
            Text(label)
        }
    }
}

private fun ResetMessage.text() = when (this) {
    ResetMessage.INVALID_EMAIL -> Res.string.register_error_email
    ResetMessage.RATE_LIMITED -> Res.string.reset_rate_limited
    ResetMessage.WRONG_CODE -> Res.string.verify_wrong_code
    ResetMessage.NEEDS_NEW_CODE -> Res.string.verify_needs_new_code
    ResetMessage.CODE_SENT -> Res.string.verify_code_sent
    ResetMessage.INVALID_PASSWORD -> Res.string.register_error_password
    ResetMessage.TOKEN_EXPIRED -> Res.string.reset_token_expired
    ResetMessage.NETWORK -> Res.string.error_network
}
