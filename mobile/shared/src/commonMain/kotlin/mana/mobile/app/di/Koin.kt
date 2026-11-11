package mana.mobile.app.di

import mana.mobile.app.AppConfig
import mana.mobile.app.data.network.createHttpClient
import org.koin.core.context.startKoin
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/** Punto de entrada de la inyección de dependencias. Lo llama cada plataforma una sola vez al arrancar. */
fun initKoin(config: AppConfig, platformDeclaration: KoinAppDeclaration = {}) {
    startKoin {
        platformDeclaration()
        modules(coreModule(config))
    }
}

internal fun coreModule(config: AppConfig) = module {
    single { config }
    single { createHttpClient(get()) }
}
