package mana.mobile.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta provisoria de cafetería; se reemplaza cuando exista el sistema de diseño.
private val Espresso = Color(0xFF3E2723)
private val Crema = Color(0xFFD7A86E)
private val Leche = Color(0xFFFFF8F0)

private val ManaLightColors = lightColorScheme(
    primary = Espresso,
    onPrimary = Color.White,
    secondary = Crema,
    onSecondary = Espresso,
    background = Leche,
    onBackground = Espresso,
    surface = Leche,
    onSurface = Espresso,
)

@Composable
fun ManaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ManaLightColors, content = content)
}
