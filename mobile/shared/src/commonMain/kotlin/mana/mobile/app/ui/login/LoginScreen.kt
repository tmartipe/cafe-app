package mana.mobile.app.ui.login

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import mana.mobile.app.presentation.login.LoginField
import mana.mobile.app.presentation.login.LoginMessage
import mana.mobile.app.presentation.login.LoginUiState
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.account_disabled
import mana.mobile.app.resources.back
import mana.mobile.app.resources.error_network
import mana.mobile.app.resources.login_error_password
import mana.mobile.app.resources.login_forgot_password
import mana.mobile.app.resources.login_invalid_credentials
import mana.mobile.app.resources.login_no_account
import mana.mobile.app.resources.login_rate_limited
import mana.mobile.app.resources.login_submit
import mana.mobile.app.resources.login_title
import mana.mobile.app.resources.register_email
import mana.mobile.app.resources.register_error_email
import mana.mobile.app.resources.register_hide_password
import mana.mobile.app.resources.register_password
import mana.mobile.app.resources.register_show_password
import org.jetbrains.compose.resources.stringResource

/** Callbacks de la pantalla de login. */
data class LoginActions(
    val onEmailChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onForgotPassword: () -> Unit,
    val onRegister: () -> Unit,
    val onBack: () -> Unit,
)

/** Login con email y contraseña (SCRUM-45, AUTH-R5, R7). */
@Composable
fun LoginScreen(state: LoginUiState, actions: LoginActions, modifier: Modifier = Modifier) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.submitting

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = actions.onBack, enabled = enabled) { Text(stringResource(Res.string.back)) }
        Text(stringResource(Res.string.login_title), style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = state.email,
            onValueChange = actions.onEmailChange,
            label = { Text(stringResource(Res.string.register_email)) },
            isError = LoginField.EMAIL in state.errors,
            supportingText = errorText(LoginField.EMAIL in state.errors, stringResource(Res.string.register_error_email)),
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.password,
            onValueChange = actions.onPasswordChange,
            label = { Text(stringResource(Res.string.register_password)) },
            isError = LoginField.PASSWORD in state.errors,
            supportingText = errorText(LoginField.PASSWORD in state.errors, stringResource(Res.string.login_error_password)),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(stringResource(if (showPassword) Res.string.register_hide_password else Res.string.register_show_password))
                }
            },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { actions.onSubmit() }),
            modifier = Modifier.fillMaxWidth(),
        )

        state.message?.let { message ->
            Text(
                stringResource(
                    when (message) {
                        LoginMessage.INVALID_CREDENTIALS -> Res.string.login_invalid_credentials
                        LoginMessage.RATE_LIMITED -> Res.string.login_rate_limited
                        LoginMessage.ACCOUNT_DISABLED -> Res.string.account_disabled
                        LoginMessage.NETWORK -> Res.string.error_network
                    },
                ),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Button(onClick = actions.onSubmit, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            if (state.submitting) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(2.dp))
            } else {
                Text(stringResource(Res.string.login_submit))
            }
        }
        TextButton(onClick = actions.onForgotPassword, enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(Res.string.login_forgot_password))
        }
        TextButton(onClick = actions.onRegister, enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(Res.string.login_no_account))
        }
    }
}

private fun errorText(show: Boolean, text: String): (@Composable () -> Unit)? = if (show) ({ Text(text) }) else null
