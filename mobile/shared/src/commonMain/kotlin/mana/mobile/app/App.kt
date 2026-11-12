package mana.mobile.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import mana.mobile.app.presentation.root.RootUiState
import mana.mobile.app.presentation.root.RootViewModel
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.coming_soon
import mana.mobile.app.ui.home.ProvisionalHomeScreen
import mana.mobile.app.ui.startup.ForceUpdateScreen
import mana.mobile.app.ui.startup.SplashScreen
import mana.mobile.app.ui.theme.ManaTheme
import mana.mobile.app.ui.welcome.WelcomeActions
import mana.mobile.app.ui.welcome.WelcomeScreen
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel

/**
 * Raíz de la UI compartida por Android e iOS. Muestra el splash hasta resolver `app-config` y la sesión
 * guardada, y después sigue al estado de sesión: sin sesión, bienvenida; con sesión, home (AUTH-R0).
 * Las pantallas de registro y login (SCRUM-29, SCRUM-30) se suman como rutas de navegación.
 */
@Composable
fun App() {
    ManaTheme {
        val root: RootViewModel = koinViewModel()
        val state by root.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val comingSoon: () -> Unit = {
            scope.launch { snackbar.showSnackbar(getString(Res.string.coming_soon)) }
        }

        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            val modifier = Modifier.fillMaxSize().padding(padding)
            when (val current = state) {
                RootUiState.Loading -> SplashScreen(modifier)
                is RootUiState.UpdateRequired -> ForceUpdateScreen(current.storeUrl, modifier)
                is RootUiState.Welcome -> WelcomeScreen(
                    options = current.options,
                    actions = WelcomeActions(
                        onGoogle = comingSoon,
                        onApple = comingSoon,
                        onRegister = comingSoon,
                        onLogin = comingSoon,
                    ),
                    modifier = modifier,
                )
                is RootUiState.Home -> ProvisionalHomeScreen(
                    user = current.user,
                    onVerifyEmail = comingSoon,
                    onSignOut = root::signOut,
                    modifier = modifier,
                )
            }
        }
    }
}
