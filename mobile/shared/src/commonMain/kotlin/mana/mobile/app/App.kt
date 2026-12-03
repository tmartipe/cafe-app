package mana.mobile.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import mana.mobile.app.data.auth.rememberGoogleSignIn
import mana.mobile.app.presentation.card.MemberCardViewModel
import mana.mobile.app.presentation.login.LoginViewModel
import mana.mobile.app.presentation.register.RegisterViewModel
import mana.mobile.app.presentation.reset.PasswordResetViewModel
import mana.mobile.app.presentation.root.RootUiState
import mana.mobile.app.presentation.root.RootViewModel
import mana.mobile.app.presentation.root.WelcomeOptions
import mana.mobile.app.presentation.verify.VerifyEmailViewModel
import mana.mobile.app.presentation.welcome.GoogleLoginMessage
import mana.mobile.app.presentation.welcome.GoogleLoginViewModel
import mana.mobile.app.resources.Res
import mana.mobile.app.resources.account_disabled
import mana.mobile.app.resources.coming_soon
import mana.mobile.app.resources.error_network
import mana.mobile.app.resources.google_no_accounts
import mana.mobile.app.resources.google_rejected
import mana.mobile.app.resources.register_terms_outdated
import mana.mobile.app.resources.reset_done
import mana.mobile.app.resources.verify_done
import mana.mobile.app.ui.card.MemberCardScreen
import mana.mobile.app.ui.home.ProvisionalHomeScreen
import mana.mobile.app.ui.login.LoginActions
import mana.mobile.app.ui.login.LoginScreen
import mana.mobile.app.ui.register.RegisterActions
import mana.mobile.app.ui.register.RegisterScreen
import mana.mobile.app.ui.reset.PasswordResetActions
import mana.mobile.app.ui.reset.PasswordResetScreen
import mana.mobile.app.ui.startup.ForceUpdateScreen
import mana.mobile.app.ui.startup.SplashScreen
import mana.mobile.app.ui.theme.ManaTheme
import mana.mobile.app.ui.verify.VerifyEmailActions
import mana.mobile.app.ui.verify.VerifyEmailScreen
import mana.mobile.app.ui.welcome.WelcomeActions
import mana.mobile.app.ui.welcome.WelcomeScreen
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Rutas de navegación. */
private object Routes {
    const val WELCOME = "welcome"
    const val REGISTER = "register"
    const val LOGIN = "login"
    const val RESET_PASSWORD = "reset-password"
    const val VERIFY_EMAIL = "verify-email"
    const val HOME = "home"
    const val CARD = "card"
}

/**
 * Raíz de la UI compartida por Android e iOS. Muestra el splash hasta resolver `app-config` y la sesión
 * guardada. Después hay dos grafos de navegación: sin sesión (bienvenida → registro o login) y con sesión
 * (home, y "Ingresá el código" recién registrado). Al iniciar o cerrar sesión se cambia de grafo, así el
 * "volver" nunca lleva de un lado al otro.
 */
@Composable
fun App() {
    ManaTheme {
        val root: RootViewModel = koinViewModel()
        val state by root.state.collectAsStateWithLifecycle()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        // Estable: los grafos de navegación no deben capturar lambdas que cambian en cada recomposición.
        val showMessage: (suspend () -> String) -> Unit = remember(scope, snackbar) {
            { text -> scope.launch { snackbar.showSnackbar(text()) } }
        }

        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            val modifier = Modifier.fillMaxSize().padding(padding)
            when (val current = state) {
                RootUiState.Loading -> SplashScreen(modifier)
                is RootUiState.UpdateRequired -> ForceUpdateScreen(current.storeUrl, modifier)
                is RootUiState.Welcome, is RootUiState.Home -> key(current is RootUiState.Home) {
                    if (current is RootUiState.Home) {
                        LoggedInNavigation(root, current.promptEmailVerification, showMessage, modifier)
                    } else {
                        LoggedOutNavigation(root, showMessage, modifier)
                    }
                }
            }
        }
    }
}

/**
 * Sin sesión. Las pantallas leen el estado del [root] adentro de cada destino: si el grafo capturara
 * valores que cambian, `NavHost` lo reconstruiría y perdería la pila.
 */
@Composable
private fun LoggedOutNavigation(root: RootViewModel, showMessage: (suspend () -> String) -> Unit, modifier: Modifier) {
    val nav = rememberNavController()
    val comingSoon: () -> Unit = remember(showMessage) { { showMessage { getString(Res.string.coming_soon) } } }
    NavHost(nav, startDestination = Routes.WELCOME, modifier = modifier) {
        composable(Routes.WELCOME) {
            val googleViewModel: GoogleLoginViewModel = koinViewModel()
            val googleState by googleViewModel.state.collectAsStateWithLifecycle()
            val google = rememberGoogleSignIn(koinInject<AppConfig>().googleWebClientId)
            val options = root.welcomeOptions()
            LaunchedEffect(googleState.message) {
                googleState.message?.let { message ->
                    showMessage { getString(message.text()) }
                    googleViewModel.messageShown()
                }
            }
            WelcomeScreen(
                options = options.copy(showGoogle = options.showGoogle && google.isAvailable),
                actions = WelcomeActions(
                    onGoogle = { googleViewModel.signIn(google, options.termsVersion, onTermsOutdated = root::reloadConfig) },
                    onApple = comingSoon,
                    onRegister = { nav.navigate(Routes.REGISTER) },
                    onLogin = { nav.navigate(Routes.LOGIN) },
                ),
                googleInProgress = googleState.inProgress,
            )
        }
        composable(Routes.REGISTER) {
            val viewModel: RegisterViewModel = koinViewModel()
            val form by viewModel.state.collectAsStateWithLifecycle()
            val options = root.welcomeOptions()
            RegisterScreen(
                state = form,
                options = options,
                actions = RegisterActions(
                    onFirstNameChange = viewModel::onFirstNameChange,
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onAcceptedTermsChange = viewModel::onAcceptedTermsChange,
                    onSubmit = { viewModel.submit(options.termsVersion, onTermsOutdated = root::reloadConfig) },
                    onBack = { nav.popBackStack() },
                ),
            )
        }
        composable(Routes.LOGIN) {
            val viewModel: LoginViewModel = koinViewModel()
            val form by viewModel.state.collectAsStateWithLifecycle()
            LoginScreen(
                state = form,
                actions = LoginActions(
                    onEmailChange = viewModel::onEmailChange,
                    onPasswordChange = viewModel::onPasswordChange,
                    onSubmit = viewModel::submit,
                    onForgotPassword = { nav.navigate(Routes.RESET_PASSWORD) },
                    onRegister = { nav.navigate(Routes.REGISTER) { popUpTo(Routes.WELCOME) } },
                    onBack = { nav.popBackStack() },
                ),
            )
        }
        composable(Routes.RESET_PASSWORD) {
            val viewModel: PasswordResetViewModel = koinViewModel()
            val reset by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(reset.done) {
                if (reset.done) {
                    showMessage { getString(Res.string.reset_done) }
                    nav.popBackStack() // vuelve al login
                }
            }
            PasswordResetScreen(
                state = reset,
                actions = PasswordResetActions(
                    onEmailChange = viewModel::onEmailChange,
                    onCodeChange = viewModel::onCodeChange,
                    onNewPasswordChange = viewModel::onNewPasswordChange,
                    onRequestCode = viewModel::requestCode,
                    onSubmitCode = viewModel::submitCode,
                    onSubmitNewPassword = viewModel::submitNewPassword,
                    onBack = { if (!viewModel.back()) nav.popBackStack() },
                ),
            )
        }
    }
}

/** Con sesión: home, y "Ingresá el código" como primera pantalla si recién se registró (AUTH-R2). */
@Composable
private fun LoggedInNavigation(
    root: RootViewModel,
    promptEmailVerification: Boolean,
    showMessage: (suspend () -> String) -> Unit,
    modifier: Modifier,
) {
    val nav = rememberNavController()
    val start = remember { if (promptEmailVerification) Routes.VERIFY_EMAIL else Routes.HOME }
    NavHost(nav, startDestination = start, modifier = modifier) {
        composable(Routes.HOME) {
            val state by root.state.collectAsStateWithLifecycle()
            val user = (state as? RootUiState.Home)?.user ?: return@composable
            ProvisionalHomeScreen(
                user = user,
                onVerifyEmail = { nav.navigate(Routes.VERIFY_EMAIL) },
                onOpenCard = { nav.navigate(Routes.CARD) },
                onSignOut = root::signOut,
            )
        }
        composable(Routes.CARD) {
            val viewModel: MemberCardViewModel = koinViewModel()
            val card by viewModel.state.collectAsStateWithLifecycle()
            MemberCardScreen(state = card, onBack = { nav.popBackStack() })
        }
        composable(Routes.VERIFY_EMAIL) {
            val viewModel: VerifyEmailViewModel = koinViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.verified) {
                if (state.verified) {
                    showMessage { getString(Res.string.verify_done) }
                    nav.goHome()
                }
            }
            VerifyEmailScreen(
                state = state,
                actions = VerifyEmailActions(
                    onCodeChange = viewModel::onCodeChange,
                    onSubmit = viewModel::submit,
                    onResend = viewModel::resend,
                    onLater = { nav.goHome() },
                ),
            )
        }
    }
}

/** Vuelve al home sacando "Ingresá el código" de la pila (venga del registro o del banner). */
private fun NavHostController.goHome() {
    if (!popBackStack(Routes.HOME, inclusive = false)) {
        navigate(Routes.HOME) { popUpTo(Routes.VERIFY_EMAIL) { inclusive = true } }
    }
}

private fun GoogleLoginMessage.text(): StringResource = when (this) {
    GoogleLoginMessage.NO_ACCOUNTS -> Res.string.google_no_accounts
    GoogleLoginMessage.TERMS_OUTDATED -> Res.string.register_terms_outdated
    GoogleLoginMessage.REJECTED -> Res.string.google_rejected
    GoogleLoginMessage.ACCOUNT_DISABLED -> Res.string.account_disabled
    GoogleLoginMessage.FAILED -> Res.string.error_network
}

/** Opciones de bienvenida vigentes; se actualizan si se vuelve a pedir `app-config`. */
@Composable
private fun RootViewModel.welcomeOptions(): WelcomeOptions {
    val state by state.collectAsStateWithLifecycle()
    return (state as? RootUiState.Welcome)?.options ?: WelcomeOptions(false, false, null, null)
}
