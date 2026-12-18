package vn.edu.docintel.android.ui

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeViewModelTest {
    @Test fun loadingWriteFailureFallbackAndExplicitRecoveryDoNotClaimSuccess() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var value = "light"
            var fail = true
            val storage = object : ThemePreferenceStorage {
                override fun read() = value
                override fun write(value: String) { if (fail) throw IOException("controlled"); update(value) }
                fun update(next: String) { value = next }
            }
            val model = ThemeViewModel(ThemePreferenceRepository(storage), dispatcher)
            assertFalse(model.state.loaded)
            testScheduler.advanceUntilIdle()
            assertEquals(ThemePreference.LIGHT, model.state.preference)
            model.select(ThemePreference.DARK)
            assertTrue(model.state.saving)
            model.select(ThemePreference.LIGHT) // ignored while the one IO operation is active
            testScheduler.advanceUntilIdle()
            assertEquals("light", value)
            assertEquals(ThemePreference.SYSTEM, model.state.preference)
            assertEquals(ThemePreferenceIssue.WRITE, model.state.issue)
            fail = false
            model.select(ThemePreference.DARK); testScheduler.advanceUntilIdle()
            assertEquals("dark", value); assertEquals(ThemePreference.DARK, model.state.preference)
            assertNull(model.state.issue)
            val fresh = ThemeViewModel(ThemePreferenceRepository(storage), dispatcher)
            testScheduler.advanceUntilIdle(); assertEquals(ThemePreference.DARK, fresh.state.preference)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun readFailureCompletesLoadingWithVisibleSystemFallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler); Dispatchers.setMain(dispatcher)
        try {
            val storage = object : ThemePreferenceStorage {
                override fun read(): String? = throw IOException("controlled")
                override fun write(value: String) = error("not called")
            }
            val model = ThemeViewModel(ThemePreferenceRepository(storage), dispatcher)
            testScheduler.advanceUntilIdle()
            assertTrue(model.state.loaded); assertFalse(model.state.saving)
            assertEquals(ThemePreference.SYSTEM, model.state.preference)
            assertEquals(ThemePreferenceIssue.READ, model.state.issue)
        } finally { Dispatchers.resetMain() }
    }
}
