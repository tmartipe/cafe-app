import SwiftUI
import Shared

@main
struct iOSApp: App {
    init() {
        let info = Bundle.main.infoDictionary
        let apiBaseUrl = info?["API_BASE_URL"] as? String ?? "http://localhost:8080"
        let appVersion = info?["CFBundleShortVersionString"] as? String ?? "0.0.0"
        MainViewControllerKt.startKoinIos(apiBaseUrl: apiBaseUrl, appVersion: appVersion)
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
