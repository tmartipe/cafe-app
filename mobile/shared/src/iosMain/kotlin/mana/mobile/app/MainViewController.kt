package mana.mobile.app

import androidx.compose.ui.window.ComposeUIViewController
import mana.mobile.app.di.initKoin
import platform.UIKit.UIViewController

/** Llamar una vez desde Swift al iniciar la app (iOSApp.init). */
fun startKoinIos(apiBaseUrl: String, appVersion: String) {
    initKoin(AppConfig(apiBaseUrl = apiBaseUrl, appVersion = appVersion, platform = Platform.IOS))
}

/** Controlador que hospeda la UI de Compose dentro de SwiftUI. */
fun MainViewController(): UIViewController = ComposeUIViewController { App() }
