package mana.mobile.app.di

import android.content.Context
import mana.mobile.app.data.local.AndroidSecureStore
import mana.mobile.app.data.local.SecureStore
import org.koin.core.module.Module
import org.koin.dsl.module

/** El `Context` lo registra `androidContext(...)` en `ManaApplication`. */
internal actual fun platformModule(): Module = module {
    single<SecureStore> { AndroidSecureStore(get<Context>()) }
}
