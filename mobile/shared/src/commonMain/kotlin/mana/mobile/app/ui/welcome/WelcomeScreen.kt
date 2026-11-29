package mana.mobile.app.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import mana.mobile.app.presentation.root.WelcomeOptions
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.app_name
import mana.mobile.app.resources.welcome_apple
import mana.mobile.app.resources.welcome_google
import mana.mobile.app.resources.welcome_login
import mana.mobile.app.resources.welcome_privacy_link
import mana.mobile.app.resources.welcome_register
import mana.mobile.app.resources.welcome_tagline
import mana.mobile.app.resources.welcome_terms_link
import mana.mobile.app.resources.welcome_terms_middle
import mana.mobile.app.resources.welcome_terms_prefix
import mana.mobile.app.resources.welcome_terms_suffix
import org.jetbrains.compose.resources.stringResource

/** Acciones de la bienvenida. Registro, login y login social llegan en SCRUM-29 a SCRUM-31. */
data class WelcomeActions(
    val onGoogle: () -> Unit,
    val onApple: () -> Unit,
    val onRegister: () -> Unit,
    val onLogin: () -> Unit,
)

/** Bienvenida sin sesión (AUTH-R0). */
@Composable
fun WelcomeScreen(
    options: WelcomeOptions,
    actions: WelcomeActions,
    modifier: Modifier = Modifier,
    googleInProgress: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text(stringResource(Res.string.app_name), style = MaterialTheme.typography.displaySmall)
        Text(
            stringResource(Res.string.welcome_tagline),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        Spacer(Modifier.weight(1f))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            if (options.showGoogle) {
                OutlinedButton(onClick = actions.onGoogle, enabled = !googleInProgress, modifier = Modifier.fillMaxWidth()) {
                    if (googleInProgress) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(stringResource(Res.string.welcome_google))
                    }
                }
            }
            if (options.showApple) {
                OutlinedButton(onClick = actions.onApple, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(Res.string.welcome_apple))
                }
            }
            Button(onClick = actions.onRegister, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.welcome_register))
            }
            TextButton(onClick = actions.onLogin, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.welcome_login))
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            termsText(options),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "Al continuar, aceptás los Términos y la Política de privacidad", con enlaces si hay URL. */
@Composable
private fun termsText(options: WelcomeOptions): AnnotatedString {
    val prefix = stringResource(Res.string.welcome_terms_prefix)
    val terms = stringResource(Res.string.welcome_terms_link)
    val middle = stringResource(Res.string.welcome_terms_middle)
    val privacy = stringResource(Res.string.welcome_privacy_link)
    val suffix = stringResource(Res.string.welcome_terms_suffix)
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline),
    )
    return buildAnnotatedString {
        append(prefix)
        appendLink(terms, options.termsUrl, linkStyle)
        append(middle)
        appendLink(privacy, options.privacyUrl, linkStyle)
        append(suffix)
    }
}

private fun AnnotatedString.Builder.appendLink(text: String, url: String?, style: TextLinkStyles) {
    if (url == null) {
        append(text)
    } else {
        withLink(LinkAnnotation.Url(url, style)) { append(text) }
    }
}
