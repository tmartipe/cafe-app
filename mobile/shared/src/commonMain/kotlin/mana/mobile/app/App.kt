package mana.mobile.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.serialization.Serializable
import mana.mobile.app.ui.home.SkeletonHomeScreen
import mana.mobile.app.ui.theme.ManaTheme

/** Rutas tipadas de Navigation Compose. */
@Serializable
data object HomeRoute

/** Raíz de la UI compartida por Android e iOS. */
@Composable
fun App() {
    ManaTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val navController = rememberNavController()
            NavHost(navController = navController, startDestination = HomeRoute) {
                composable<HomeRoute> { SkeletonHomeScreen() }
            }
        }
    }
}
