package mana.mobile.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mana.mobile.app.data.local.SessionUser
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.home_card_button
import mana.mobile.app.resources.home_greeting
import mana.mobile.app.resources.home_member_number
import mana.mobile.app.resources.home_sign_out
import mana.mobile.app.resources.home_verify_email_body
import mana.mobile.app.resources.home_verify_email_button
import mana.mobile.app.resources.home_verify_email_title
import org.jetbrains.compose.resources.stringResource

/**
 * Home provisorio (design.md, Mobile): saludo, banner de email sin verificar y "Cerrar sesión".
 * Lo reemplaza el home real de las features 02 en adelante.
 */
@Composable
fun ProvisionalHomeScreen(
    user: SessionUser,
    onVerifyEmail: () -> Unit,
    onOpenCard: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(stringResource(Res.string.home_greeting, user.firstName), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(Res.string.home_member_number, user.memberNumber.toString()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!user.emailVerified) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.home_verify_email_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.home_verify_email_body), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onVerifyEmail) { Text(stringResource(Res.string.home_verify_email_button)) }
                }
            }
        }

        Button(onClick = onOpenCard, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.home_card_button))
        }

        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.home_sign_out))
        }
    }
}
