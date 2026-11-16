package mana.mobile.app.di

import mana.mobile.app.data.local.IosSecureStore
import mana.mobile.app.data.local.SecureStore
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformModule(): Module = module {
    single<SecureStore> { IosSecureStore() }
}
