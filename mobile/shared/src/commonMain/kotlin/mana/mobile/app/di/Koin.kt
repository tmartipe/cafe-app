package mana.mobile.app.di

import mana.mobile.app.AppConfig
import mana.mobile.app.data.network.createHttpClient
import mana.mobile.app.data.remote.AppConfigApi
import mana.mobile.app.presentation.startup.StartupViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Punto de entrada de la inyección de dependencias. Lo llama cada plataforma una sola vez al arrancar. */
fun initKoin(config: AppConfig, platformDeclaration: KoinAppDeclaration = {}) {
    startKoin {
        platformDeclaration()
        modules(coreModule(config), startupModule)
    }
}

internal fun coreModule(config: AppConfig) = module {
    single { config }
    single { createHttpClient(get()) }
}

internal val startupModule = module {
    single { AppConfigApi(get()) }
    viewModelOf(::StartupViewModel)
}
