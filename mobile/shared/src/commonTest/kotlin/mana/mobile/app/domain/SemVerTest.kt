package mana.mobile.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemVerTest {

    @Test
    fun parsesVersionsAndIgnoresSuffix() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("1.2.3"))
        assertEquals(SemVer(0, 1, 0), SemVer.parse("0.1.0-dev"))
        assertEquals(SemVer(2, 0, 10), SemVer.parse("2.0.10+build.7"))
    }

    @Test
    fun rejectsInvalidVersions() {
        assertNull(SemVer.parse("1.2"))
        assertNull(SemVer.parse("uno.dos.tres"))
        assertNull(SemVer.parse(""))
    }

    @Test
    fun comparesNumericallyNotAlphabetically() {
        assertTrue(SemVer(0, 10, 0) > SemVer(0, 9, 9))
        assertTrue(SemVer(1, 0, 0) > SemVer(0, 99, 99))
        assertEquals(0, SemVer(1, 2, 3).compareTo(SemVer(1, 2, 3)))
    }
}
