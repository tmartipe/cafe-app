package mana.mobile.app.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.isotipo_azul_blanco
import mana.mobile.app.resources.logo_azul
import mana.mobile.app.resources.logo_blanco
import mana.mobile.app.resources.logo_description
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Logotipo "MANÁ · CAFÉ & JUEGOS" (PNG del sistema de diseño, nunca redibujado): azul sobre fondos claros y blanco
 * sobre el fondo negro del tema oscuro. Deja alrededor el margen de seguridad de la marca.
 */
@Composable
fun ManaLogo(modifier: Modifier = Modifier, darkTheme: Boolean = isSystemInDarkTheme()) {
    Image(
        painter = painterResource(if (darkTheme) Res.drawable.logo_blanco else Res.drawable.logo_azul),
        contentDescription = stringResource(Res.string.logo_description),
        contentScale = ContentScale.Fit,
        modifier = modifier.padding(16.dp),
    )
}

/** Isotipo: la "M" blanca en el círculo azul. */
@Composable
fun ManaIsotipo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(Res.drawable.isotipo_azul_blanco),
        contentDescription = stringResource(Res.string.logo_description),
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
