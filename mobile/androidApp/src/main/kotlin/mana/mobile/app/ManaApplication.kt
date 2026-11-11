package mana.mobile.app

import android.app.Application
import mana.mobile.app.di.initKoin
import org.koin.android.ext.koin.androidContext

class ManaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin(
            androidAppConfig(
                apiBaseUrl = BuildConfig.API_BASE_URL,
                appVersion = BuildConfig.VERSION_NAME,
            ),
        ) {
            androidContext(this@ManaApplication)
        }
    }
}
