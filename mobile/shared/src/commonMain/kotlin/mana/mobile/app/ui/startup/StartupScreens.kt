package mana.mobile.app.ui.startup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import mana.mobile.app.resources.Res
import mana.mobile.app.ui.theme.ManaIsotipo
import mana.mobile.app.resources.startup_update_body
import mana.mobile.app.resources.startup_update_button
import mana.mobile.app.resources.startup_update_title
import org.jetbrains.compose.resources.stringResource

/** Splash: el isotipo de Maná mientras se resuelven `app-config` y la sesión. */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(32.dp)) {
            ManaIsotipo(modifier = Modifier.size(112.dp))
            CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        }
    }
}

/** Pantalla bloqueante cuando la versión instalada es menor que `minSupportedVersion`. */
@Composable
fun ForceUpdateScreen(storeUrl: String, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.startup_update_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.startup_update_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = { uriHandler.openUri(storeUrl) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.startup_update_button))
        }
    }
}
