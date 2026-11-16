package mana.mobile.app.ui.register

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import mana.mobile.app.domain.RegisterField
import mana.mobile.app.presentation.register.RegisterMessage
import mana.mobile.app.presentation.register.RegisterUiState
import mana.mobile.app.presentation.root.WelcomeOptions
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.back
import mana.mobile.app.resources.error_network
import mana.mobile.app.resources.register_accept_terms
import mana.mobile.app.resources.register_email
import mana.mobile.app.resources.register_email_taken
import mana.mobile.app.resources.register_error_email
import mana.mobile.app.resources.register_error_first_name
import mana.mobile.app.resources.register_error_password
import mana.mobile.app.resources.register_error_terms
import mana.mobile.app.resources.register_first_name
import mana.mobile.app.resources.register_hide_password
import mana.mobile.app.resources.register_password
import mana.mobile.app.resources.register_password_hint
import mana.mobile.app.resources.register_rate_limited
import mana.mobile.app.resources.register_show_password
import mana.mobile.app.resources.register_submit
import mana.mobile.app.resources.register_terms_outdated
import mana.mobile.app.resources.register_title
import mana.mobile.app.resources.welcome_privacy_link
import mana.mobile.app.resources.welcome_terms_link
import mana.mobile.app.resources.welcome_terms_middle
import org.jetbrains.compose.resources.stringResource

/** Callbacks del formulario de registro. */
data class RegisterActions(
    val onFirstNameChange: (String) -> Unit,
    val onEmailChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onAcceptedTermsChange: (Boolean) -> Unit,
    val onSubmit: () -> Unit,
    val onBack: () -> Unit,
)

/** Registro con email (SCRUM-42, AUTH-R1): nombre, email, contraseña y aceptación de términos. */
@Composable
fun RegisterScreen(state: RegisterUiState, options: WelcomeOptions, actions: RegisterActions, modifier: Modifier = Modifier) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val enabled = !state.submitting

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = actions.onBack, enabled = enabled) { Text(stringResource(Res.string.back)) }
        Text(stringResource(Res.string.register_title), style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = state.form.firstName,
            onValueChange = actions.onFirstNameChange,
            label = { Text(stringResource(Res.string.register_first_name)) },
            isError = RegisterField.FIRST_NAME in state.errors,
            supportingText = errorText(RegisterField.FIRST_NAME in state.errors, stringResource(Res.string.register_error_first_name)),
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.form.email,
            onValueChange = actions.onEmailChange,
            label = { Text(stringResource(Res.string.register_email)) },
            isError = RegisterField.EMAIL in state.errors,
            supportingText = errorText(
                RegisterField.EMAIL in state.errors && state.message != RegisterMessage.EMAIL_TAKEN,
                stringResource(Res.string.register_error_email),
            ),
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.form.password,
            onValueChange = actions.onPasswordChange,
            label = { Text(stringResource(Res.string.register_password)) },
            isError = RegisterField.PASSWORD in state.errors,
            supportingText = {
                Text(
                    stringResource(
                        if (RegisterField.PASSWORD in state.errors) Res.string.register_error_password else Res.string.register_password_hint,
                    ),
                )
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showPassword = !showPassword }) {
                    Text(stringResource(if (showPassword) Res.string.register_hide_password else Res.string.register_show_password))
                }
            },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = state.form.acceptedTerms, onCheckedChange = actions.onAcceptedTermsChange, enabled = enabled)
            Text(termsLabel(options), style = MaterialTheme.typography.bodyMedium)
        }
        if (RegisterField.TERMS in state.errors) {
            Text(
                stringResource(Res.string.register_error_terms),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.message?.let { message ->
            Text(
                stringResource(
                    when (message) {
                        RegisterMessage.EMAIL_TAKEN -> Res.string.register_email_taken
                        RegisterMessage.TERMS_OUTDATED -> Res.string.register_terms_outdated
                        RegisterMessage.RATE_LIMITED -> Res.string.register_rate_limited
                        RegisterMessage.NETWORK -> Res.string.error_network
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
                Text(stringResource(Res.string.register_submit))
            }
        }
    }
}

private fun errorText(show: Boolean, text: String): (@Composable () -> Unit)? = if (show) ({ Text(text) }) else null

@Composable
private fun termsLabel(options: WelcomeOptions) = buildAnnotatedString {
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    append(stringResource(Res.string.register_accept_terms))
    val terms = stringResource(Res.string.welcome_terms_link)
    if (options.termsUrl != null) withLink(LinkAnnotation.Url(options.termsUrl, style)) { append(terms) } else append(terms)
    append(stringResource(Res.string.welcome_terms_middle))
    val privacy = stringResource(Res.string.welcome_privacy_link)
    if (options.privacyUrl != null) withLink(LinkAnnotation.Url(options.privacyUrl, style)) { append(privacy) } else append(privacy)
}
