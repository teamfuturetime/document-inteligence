package vn.edu.docintel.android.documents

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryUiGateTest {
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun hiddenUiCannotReadRowsOrDetailBeforeEffectsClearThePreviousOwner() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = LibraryOwner(1, "http://127.0.0.1:8000")
        val model = LibraryViewModel(); model.bind(owner, LibraryFake()); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); advanceUntilIdle()
        assertNotNull(visibleLibraryState(model, owner, true, true).selected)
        for (next in listOf(owner.copy(revision = 2), owner.copy(backend = "http://127.0.0.1:9999"))) {
            val hidden = visibleLibraryState(model, next, true, true)
            assertNull(hidden.page); assertNull(hidden.selected); assertNull(retainedLibraryDocument(model, next))
        }
        assertNull(visibleLibraryState(model, owner, false, true).selected)
        assertNull(visibleLibraryState(model, owner, true, false).page)
        model.pause()
        assertNotNull(retainedLibraryDocument(model, owner)) // ReviewWorkspace pauses its draft/export ticket.
        assertNull(visibleLibraryState(model, owner, true, false).selected)
        model.clear(); assertNull(retainedLibraryDocument(model, owner))
    }
}
