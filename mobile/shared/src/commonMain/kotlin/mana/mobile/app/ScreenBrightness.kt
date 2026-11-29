package mana.mobile.app

import androidx.compose.runtime.Composable

/**
 * PTS-R2: mientras esta composable esté en pantalla, el brillo queda al máximo (para que el lector lea el QR) y al
 * salir se restaura el anterior.
 */
@Composable
expect fun KeepScreenBright()
