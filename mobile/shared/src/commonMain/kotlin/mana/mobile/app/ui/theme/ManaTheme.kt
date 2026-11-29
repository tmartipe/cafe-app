package mana.mobile.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.poppins_black
import mana.mobile.app.resources.poppins_bold
import mana.mobile.app.resources.poppins_medium
import mana.mobile.app.resources.poppins_regular
import mana.mobile.app.resources.poppins_semibold
import org.jetbrains.compose.resources.Font

/** Paleta de marca (sistema de diseño Maná, tokens.json). Nada fuera de estos colores. */
object ManaColors {
    val Azul = Color(0xFF466DB5)
    val Beige = Color(0xFFF2E0C0)
    val Amarillo = Color(0xFFF8951D) // en los archivos se llama "amarillo"; se ve naranja
    val Marron = Color(0xFF7E4D2C)
    val Verde = Color(0xFF6BB548)
    val Negro = Color(0xFF231F20)
    val Blanco = Color(0xFFFFFFFF)
    /** Tinte para la "M" gigante de marca de agua. Solo decorativo, nunca texto. */
    val AzulTinte = Color(0xFFEBEEF7)
    /** `ink-muted` del tema oscuro: beige aclarado para texto secundario. */
    val BeigeClaro = Color(0xFFFBF5EA)
}

/**
 * Tema claro: 60% blanco/beige, azul como primario y amarillo como acento. Sobre amarillo y verde el texto va en
 * negro; sobre azul y marrón, en blanco. Los errores usan marrón (no hay rojo en la paleta) con su caja beige.
 */
private val ManaLightColors = lightColorScheme(
    primary = ManaColors.Azul,
    onPrimary = ManaColors.Blanco,
    primaryContainer = ManaColors.AzulTinte,
    onPrimaryContainer = ManaColors.Negro,
    secondary = ManaColors.Amarillo,
    onSecondary = ManaColors.Negro,
    secondaryContainer = ManaColors.Beige,
    onSecondaryContainer = ManaColors.Negro,
    tertiary = ManaColors.Verde,
    onTertiary = ManaColors.Negro,
    background = ManaColors.Blanco,
    onBackground = ManaColors.Negro,
    surface = ManaColors.Blanco,
    onSurface = ManaColors.Negro,
    surfaceVariant = ManaColors.Beige,
    onSurfaceVariant = ManaColors.Marron,
    surfaceContainerLowest = ManaColors.Blanco,
    surfaceContainerLow = ManaColors.Blanco,
    surfaceContainer = ManaColors.Blanco,
    surfaceContainerHigh = ManaColors.Beige,
    surfaceContainerHighest = ManaColors.Beige,
    outline = ManaColors.Marron,
    outlineVariant = ManaColors.Beige,
    error = ManaColors.Marron,
    onError = ManaColors.Blanco,
    errorContainer = ManaColors.Beige,
    onErrorContainer = ManaColors.Negro,
    inverseSurface = ManaColors.Negro,
    inverseOnSurface = ManaColors.Blanco,
    inversePrimary = ManaColors.Beige,
)

/** Tema oscuro (tokens `dark`): fondo negro, bloques destacados en azul, texto blanco o beige aclarado. */
private val ManaDarkColors = darkColorScheme(
    primary = ManaColors.Beige,
    onPrimary = ManaColors.Negro,
    primaryContainer = ManaColors.Azul,
    onPrimaryContainer = ManaColors.Blanco,
    secondary = ManaColors.Amarillo,
    onSecondary = ManaColors.Negro,
    secondaryContainer = ManaColors.Azul,
    onSecondaryContainer = ManaColors.Blanco,
    tertiary = ManaColors.Verde,
    onTertiary = ManaColors.Negro,
    background = ManaColors.Negro,
    onBackground = ManaColors.Blanco,
    surface = ManaColors.Negro,
    onSurface = ManaColors.Blanco,
    surfaceVariant = ManaColors.Azul,
    onSurfaceVariant = ManaColors.BeigeClaro,
    surfaceContainerLowest = ManaColors.Negro,
    surfaceContainerLow = ManaColors.Negro,
    surfaceContainer = ManaColors.Negro,
    surfaceContainerHigh = ManaColors.Azul,
    surfaceContainerHighest = ManaColors.Azul,
    outline = ManaColors.Beige,
    outlineVariant = ManaColors.Azul,
    error = ManaColors.Amarillo,
    onError = ManaColors.Negro,
    errorContainer = ManaColors.Amarillo,
    onErrorContainer = ManaColors.Negro,
    inverseSurface = ManaColors.Blanco,
    inverseOnSurface = ManaColors.Negro,
    inversePrimary = ManaColors.Azul,
)

/** Poppins, la tipografía de la marca: Black en titulares de impacto, Bold/SemiBold en títulos, Regular en texto. */
@Composable
private fun poppins() = FontFamily(
    Font(Res.font.poppins_regular, FontWeight.Normal),
    Font(Res.font.poppins_medium, FontWeight.Medium),
    Font(Res.font.poppins_semibold, FontWeight.SemiBold),
    Font(Res.font.poppins_bold, FontWeight.Bold),
    Font(Res.font.poppins_black, FontWeight.Black),
)

@Composable
private fun manaTypography(): Typography {
    val family = poppins()
    fun style(size: Int, line: Int, weight: FontWeight, letterSpacing: Double = 0.0) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = line.sp,
        letterSpacing = letterSpacing.sp,
    )
    return Typography(
        displayLarge = style(57, 60, FontWeight.Black),
        displayMedium = style(45, 48, FontWeight.Black),
        displaySmall = style(36, 40, FontWeight.Black),
        headlineLarge = style(32, 38, FontWeight.Bold),
        headlineMedium = style(28, 34, FontWeight.Bold),
        headlineSmall = style(24, 30, FontWeight.SemiBold),
        titleLarge = style(22, 28, FontWeight.SemiBold),
        titleMedium = style(16, 24, FontWeight.SemiBold, 0.15),
        titleSmall = style(14, 20, FontWeight.SemiBold, 0.1),
        bodyLarge = style(16, 24, FontWeight.Normal, 0.15),
        bodyMedium = style(14, 20, FontWeight.Normal, 0.25),
        bodySmall = style(13, 18, FontWeight.Normal, 0.2),
        labelLarge = style(15, 20, FontWeight.SemiBold, 0.1),
        labelMedium = style(12, 16, FontWeight.SemiBold, 0.5),
        labelSmall = style(11, 16, FontWeight.Black, 0.5), // "etiqueta": Black, para chips en mayúscula
    )
}

/** Formas redondeadas (radius-sm/md/lg): nada de esquinas filosas. Botones y chips quedan en píldora. */
private val ManaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ManaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) ManaDarkColors else ManaLightColors,
        typography = manaTypography(),
        shapes = ManaShapes,
        content = content,
    )
}
