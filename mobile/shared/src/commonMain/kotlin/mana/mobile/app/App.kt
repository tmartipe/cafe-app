package mana.mobile.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.serialization.Serializable
import mana.mobile.app.domain.StartupDecision
import mana.mobile.app.presentation.startup.StartupUiState
import mana.mobile.app.presentation.startup.StartupViewModel
import mana.mobile.app.ui.home.SkeletonHomeScreen
import mana.mobile.app.ui.startup.ForceUpdateScreen
import mana.mobile.app.ui.startup.SplashScreen
import mana.mobile.app.ui.theme.ManaTheme
import org.koin.compose.viewmodel.koinViewModel

/** Rutas tipadas de Navigation Compose. */
@Serializable
data object HomeRoute

/** Raíz de la UI compartida por Android e iOS. */
@Composable
fun App() {
    ManaTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val startup: StartupViewModel = koinViewModel()
            val state by startup.state.collectAsStateWithLifecycle()
            when (val current = state) {
                StartupUiState.Loading -> SplashScreen()
                is StartupUiState.Ready -> when (val decision = current.decision) {
                    is StartupDecision.UpdateRequired -> ForceUpdateScreen(decision.storeUrl)
                    is StartupDecision.Continue -> MainNavHost()
                }
            }
        }
    }
}

@Composable
private fun MainNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = HomeRoute) {
        composable<HomeRoute> { SkeletonHomeScreen() }
    }
}
