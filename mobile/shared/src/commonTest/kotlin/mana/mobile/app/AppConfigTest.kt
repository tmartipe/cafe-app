package mana.mobile.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AppConfigTest {

    @Test
    fun acceptsHttpAndHttpsUrls() {
        val config = AppConfig("http://10.0.2.2:8080", "0.1.0", Platform.ANDROID)
        assertEquals("android", config.platform.headerValue)
        AppConfig("https://api.example.com", "0.1.0", Platform.IOS)
    }

    @Test
    fun rejectsInvalidBaseUrl() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig("10.0.2.2:8080", "0.1.0", Platform.ANDROID)
        }
    }

    @Test
    fun rejectsBlankVersion() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig("http://localhost:8080", " ", Platform.IOS)
        }
    }
}
