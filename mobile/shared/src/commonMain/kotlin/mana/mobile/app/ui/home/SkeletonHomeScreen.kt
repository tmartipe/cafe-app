package mana.mobile.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.app_name
import mana.mobile.app.resources.skeleton_subtitle
import org.jetbrains.compose.resources.stringResource

/** Pantalla provisoria del esqueleto. La reemplaza la bienvenida de SCRUM-39. */
@Composable
fun SkeletonHomeScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.app_name), style = MaterialTheme.typography.headlineLarge)
        Text(
            stringResource(Res.string.skeleton_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
