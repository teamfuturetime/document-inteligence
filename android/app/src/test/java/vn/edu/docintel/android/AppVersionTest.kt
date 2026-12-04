package vn.edu.docintel.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppVersionTest {
    @Test fun displaysBothNameAndCodeForSupport() {
        assertEquals("0.1.0 (1)", AppVersion("0.1.0", 1).display)
        assertEquals("0.2.0-debug (17)", AppVersion("0.2.0-debug", 17).display)
    }

    @Test fun rejectsBlankNameRatherThanShowingAnUnknownBuild() {
        for (name in listOf("", " ", "\n")) {
            assertThrows(IllegalArgumentException::class.java) { AppVersion(name, 1) }
        }
    }

    @Test fun rejectsNonPositiveVersionCodes() {
        for (code in listOf(0, -1)) {
            assertThrows(IllegalArgumentException::class.java) { AppVersion("0.1.0", code) }
        }
    }
}
