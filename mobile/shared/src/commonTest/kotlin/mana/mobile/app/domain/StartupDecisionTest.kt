package mana.mobile.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import mana.mobile.app.data.remote.dto.AppConfigDto
import mana.mobile.app.data.remote.dto.FeaturesDto
import mana.mobile.app.data.remote.dto.TermsDto

class StartupDecisionTest {

    private fun config(min: String, latest: String = "1.0.0") = AppConfigDto(
        minSupportedVersion = min,
        latestVersion = latest,
        storeUrl = "https://play.google.com/store/apps/details?id=mana.mobile.app",
        terms = TermsDto("2026-11", "https://mana.example/terminos", "https://mana.example/privacidad"),
        features = FeaturesDto(googleSignIn = true, appleSignIn = false),
    )

    @Test
    fun requiresUpdateBelowMinimum() {
        val decision = StartupDecision.from("0.1.0", config(min = "0.2.0"))

        val update = assertIs<StartupDecision.UpdateRequired>(decision)
        assertEquals("https://play.google.com/store/apps/details?id=mana.mobile.app", update.storeUrl)
    }

    @Test
    fun continuesAtOrAboveMinimumAndFlagsAvailableUpdate() {
        val atMinimum = assertIs<StartupDecision.Continue>(StartupDecision.from("0.2.0", config(min = "0.2.0")))
        val latest = assertIs<StartupDecision.Continue>(StartupDecision.from("1.0.0", config(min = "0.2.0")))

        assertEquals(true, atMinimum.updateAvailable)
        assertEquals(false, latest.updateAvailable)
    }

    @Test
    fun devBuildsCountAsTheirBaseVersion() {
        assertIs<StartupDecision.Continue>(StartupDecision.from("0.2.0-dev", config(min = "0.2.0")))
    }

    @Test
    fun doesNotBlockWhenConfigIsUnavailableOrUnreadable() {
        assertIs<StartupDecision.Continue>(StartupDecision.from("0.1.0", null))
        assertIs<StartupDecision.Continue>(StartupDecision.from("0.1.0", config(min = "no-es-semver")))
    }
}
