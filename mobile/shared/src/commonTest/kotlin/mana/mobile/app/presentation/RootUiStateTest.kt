package mana.mobile.app.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import mana.mobile.app.Platform
import mana.mobile.app.data.local.SessionUser
import mana.mobile.app.data.remote.dto.AppConfigDto
import mana.mobile.app.data.remote.dto.FeaturesDto
import mana.mobile.app.data.remote.dto.TermsDto
import mana.mobile.app.data.session.SessionState
import mana.mobile.app.domain.StartupDecision
import mana.mobile.app.presentation.root.RootUiState
import mana.mobile.app.presentation.root.WelcomeOptions

/** AUTH-R0: qué ve el usuario al abrir la app. */
class RootUiStateTest {

    private val user = SessionUser("0193", 10234, "Ana", emailVerified = true)

    private fun config(google: Boolean, apple: Boolean) = AppConfigDto(
        minSupportedVersion = "0.1.0",
        latestVersion = "0.1.0",
        storeUrl = "https://store.example",
        terms = TermsDto("2026-11", "https://mana.example/terminos", "https://mana.example/privacidad"),
        features = FeaturesDto(googleSignIn = google, appleSignIn = apple),
    )

    private fun continueWith(config: AppConfigDto?) = StartupDecision.Continue(config, updateAvailable = false)

    @Test
    fun splashUntilAppConfigAndSessionAreResolved() {
        assertEquals(RootUiState.Loading, RootUiState.from(null, SessionState.LoggedIn(user), Platform.ANDROID))
        assertEquals(RootUiState.Loading, RootUiState.from(continueWith(null), SessionState.Unknown, Platform.ANDROID))
    }

    @Test
    fun updateRequiredWinsEvenWithASession() {
        val state = RootUiState.from(StartupDecision.UpdateRequired("https://store.example"), SessionState.LoggedIn(user), Platform.IOS)

        assertEquals(RootUiState.UpdateRequired("https://store.example"), state)
    }

    @Test
    fun validSessionGoesStraightHome() {
        assertEquals(RootUiState.Home(user), RootUiState.from(continueWith(null), SessionState.LoggedIn(user), Platform.ANDROID))
    }

    @Test
    fun welcomeShowsSocialButtonsFromFeatures() {
        val android = RootUiState.from(continueWith(config(google = true, apple = true)), SessionState.LoggedOut, Platform.ANDROID)
        val ios = RootUiState.from(continueWith(config(google = false, apple = true)), SessionState.LoggedOut, Platform.IOS)

        assertEquals(
            RootUiState.Welcome(WelcomeOptions(true, false, "https://mana.example/terminos", "https://mana.example/privacidad", "2026-11")),
            android,
            "Apple solo en iOS",
        )
        assertEquals(
            RootUiState.Welcome(WelcomeOptions(false, true, "https://mana.example/terminos", "https://mana.example/privacidad", "2026-11")),
            ios,
        )
    }

    @Test
    fun justRegisteredAsksForTheCodeFirst() {
        val state = RootUiState.from(continueWith(null), SessionState.LoggedIn(user, promptEmailVerification = true), Platform.ANDROID)

        assertEquals(RootUiState.Home(user, promptEmailVerification = true), state)
    }

    @Test
    fun withoutAppConfigOnlyEmailIsOffered() {
        val state = RootUiState.from(continueWith(null), SessionState.LoggedOut, Platform.IOS)

        assertEquals(RootUiState.Welcome(WelcomeOptions(false, false, null, null)), state)
    }
}
