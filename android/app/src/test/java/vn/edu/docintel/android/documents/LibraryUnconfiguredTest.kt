package vn.edu.docintel.android.documents

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.ConnectionSettings

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LibraryUnconfiguredTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun freshReleaseDefaultsCreateAnUnboundKeyAndCannotStartAnyLibraryRead() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = LibraryOwner(0, ConnectionSettings.defaults(false).baseUrl)
        assertFalse(owner.configured)
        val model = LibraryViewModel(); val port = LibraryFake()
        model.bind(owner, port); model.refresh(); advanceUntilIdle()
        assertTrue(port.requests.isEmpty()); assertFalse(model.isBoundTo(owner))
        assertNull(visibleLibraryState(model, owner, true, true).page)
        assertNull(retainedLibraryDocument(model, owner)); model.clear()
    }
    @Test fun emptyOrWhitespaceBackendClearsRetainedDocumentAndCannotUseTheOldGateway() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (backend in listOf("", "   ")) {
            val model = LibraryViewModel(); val port = LibraryFake()
            val owner = LibraryOwner(1, "http://127.0.0.1:8000")
            model.bind(owner, port); advanceUntilIdle(); model.open(model.state.page!!.items.first()); advanceUntilIdle()
            assertNotNull(model.state.selected)
            val empty = owner.copy(revision = 2, backend = backend)
            assertNull(visibleLibraryState(model, empty, true, true).selected)
            assertNull(retainedLibraryDocument(model, empty))
            val rejected = LibraryFake(); model.bind(empty, rejected); model.refresh(); advanceUntilIdle()
            assertEquals(LibraryPhase.EMPTY, model.state.phase); assertNull(model.state.selected)
            assertTrue(rejected.requests.isEmpty()); model.clear()
        }
    }
}
