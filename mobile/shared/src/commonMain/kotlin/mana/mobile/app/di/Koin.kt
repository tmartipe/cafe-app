package mana.mobile.app.di

import mana.mobile.app.AppConfig
import mana.mobile.app.data.auth.AuthRepository
import mana.mobile.app.data.local.InstallationIdProvider
import mana.mobile.app.data.local.SessionStore
import mana.mobile.app.data.network.createAuthenticatedHttpClient
import mana.mobile.app.data.network.createHttpClient
import mana.mobile.app.data.remote.AccountApi
import mana.mobile.app.data.remote.AppConfigApi
import mana.mobile.app.data.remote.AuthApi
import mana.mobile.app.data.session.SessionRepository
import mana.mobile.app.presentation.card.MemberCardViewModel
import mana.mobile.app.presentation.login.LoginViewModel
import mana.mobile.app.presentation.register.RegisterViewModel
import mana.mobile.app.presentation.reset.PasswordResetViewModel
import mana.mobile.app.presentation.root.RootViewModel
import mana.mobile.app.presentation.verify.VerifyEmailViewModel
import mana.mobile.app.presentation.welcome.GoogleLoginViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Cliente con bearer y refresh. El cliente sin calificador es el público. */
val AuthenticatedClient = named("authenticated")

/** Punto de entrada de la inyección de dependencias. Lo llama cada plataforma una sola vez al arrancar. */
fun initKoin(config: AppConfig, platformDeclaration: KoinAppDeclaration = {}) {
    startKoin {
        platformDeclaration()
        modules(platformModule(), coreModule(config), sessionModule, startupModule, authModule)
    }
}

/** Lo que cambia por plataforma: hoy, el [mana.mobile.app.data.local.SecureStore]. */
internal expect fun platformModule(): Module

internal fun coreModule(config: AppConfig) = module {
    single { config }
    single { createHttpClient(get()) }
}

internal val sessionModule = module {
    single { SessionStore(get()) }
    single { InstallationIdProvider(get()) }
    single { AuthApi(get()) }
    single { SessionRepository(get(), get()) }
    single(AuthenticatedClient) { createAuthenticatedHttpClient(get(), get()) }
}

internal val startupModule = module {
    single { AppConfigApi(get()) }
    viewModelOf(::RootViewModel)
}

/** Registro y verificación del email (SCRUM-42, SCRUM-43). */
internal val authModule = module {
    single { AccountApi(get(AuthenticatedClient)) }
    single { AuthRepository(get(), get(), get(), get(), get()) }
    viewModelOf(::RegisterViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::PasswordResetViewModel)
    viewModel { MemberCardViewModel(get()) }
    viewModelOf(::VerifyEmailViewModel)
    viewModelOf(::GoogleLoginViewModel)
}
