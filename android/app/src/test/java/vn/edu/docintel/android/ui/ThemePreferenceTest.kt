package vn.edu.docintel.android.ui

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ThemePreferenceTest {
    private class Storage : ThemePreferenceStorage {
        var value: String? = null
        var readFailure = false
        var writeFailure = false
        val writes = mutableListOf<String>()
        val unrelated = "KEEP"
        override fun read(): String? { if (readFailure) throw IOException("read"); return value }
        override fun write(value: String) {
            if (writeFailure) throw IOException("write")
            this.value = value; writes += value
        }
    }

    @Test fun allSixModeAndSystemCombinations() {
        assertFalse(ThemePreference.LIGHT.isDark(false)); assertFalse(ThemePreference.LIGHT.isDark(true))
        assertTrue(ThemePreference.DARK.isDark(false)); assertTrue(ThemePreference.DARK.isDark(true))
        assertFalse(ThemePreference.SYSTEM.isDark(false)); assertTrue(ThemePreference.SYSTEM.isDark(true))
    }

    @Test fun absentInvalidLegacyAndWrongEncodedTypeFallBackToSystem() {
        for (value in listOf(null, "", "0", "1", "DARK", "null", "true", "{mode:dark}", "dark\n")) {
            val storage = Storage().apply { this.value = value }
            val result = ThemePreferenceRepository(storage).load()
            assertEquals(ThemePreference.SYSTEM, result.preference)
            assertEquals(if (value == null) null else ThemePreferenceIssue.INVALID_VALUE, result.issue)
            assertTrue(storage.writes.isEmpty())
        }
    }

    @Test fun eachStableIdentifierLoadsWithoutRewriting() {
        for (mode in ThemePreference.entries) {
            val storage = Storage().apply { value = mode.storageValue }
            assertEquals(ThemePreferenceRead(mode), ThemePreferenceRepository(storage).load())
            assertTrue(storage.writes.isEmpty())
        }
    }

    @Test fun readFailureIsVisibleSafeSystem() {
        val result = ThemePreferenceRepository(Storage().apply { readFailure = true }).load()
        assertEquals(ThemePreferenceRead(ThemePreference.SYSTEM, ThemePreferenceIssue.READ), result)
    }

    @Test fun failedWriteIsNotReportedAsPersistentSuccess() {
        val storage = Storage().apply { value = "light"; writeFailure = true }
        assertFalse(ThemePreferenceRepository(storage).save(ThemePreference.DARK))
        assertEquals("light", storage.value); assertTrue(storage.writes.isEmpty())
        assertEquals("KEEP", storage.unrelated)
    }

    @Test fun sequentialRoundTripsAndNewInstancesPreserveOnlyChosenMode() {
        val storage = Storage()
        for (mode in listOf(ThemePreference.LIGHT, ThemePreference.DARK, ThemePreference.SYSTEM, ThemePreference.DARK)) {
            assertTrue(ThemePreferenceRepository(storage).save(mode))
            assertEquals(ThemePreferenceRead(mode), ThemePreferenceRepository(storage).load())
        }
        assertEquals(listOf("light", "dark", "system", "dark"), storage.writes)
        assertEquals("KEEP", storage.unrelated)
    }
}
