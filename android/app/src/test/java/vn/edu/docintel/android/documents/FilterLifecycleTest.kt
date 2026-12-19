package vn.edu.docintel.android.documents

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FilterLifecycleTest {
    private val owner = LibraryOwner(1, "http://127.0.0.1:8000")
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun sameOwnerResumeKeepsFiltersButOwnerAndBackendChangesResetThem() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = FilteredLibraryFake(); val model = LibraryViewModel()
        val filter = DocumentFilters(LibraryDocumentType.APPLICATION, LibraryStatus.RUNNING)
        model.bind(owner, port); advanceUntilIdle(); model.changeFilters(filter); advanceUntilIdle()
        model.next(); advanceUntilIdle(); assertEquals(10, model.state.request.offset)
        model.pause(); assertNull(model.state.page)
        assertFalse(visibleLibraryState(model, owner, false, false).request.filters.active)
        model.bind(owner, port); advanceUntilIdle()
        assertEquals(filter, model.state.request.filters); assertEquals(10, model.state.request.offset)
        model.bind(owner.copy(revision = 2), port); advanceUntilIdle()
        assertFalse(model.state.request.filters.active); assertEquals(0, model.state.request.offset)
        model.changeFilters(filter); advanceUntilIdle()
        model.bind(owner.copy(revision = 2, backend = "http://127.0.0.1:9999"), port); advanceUntilIdle()
        assertFalse(model.state.request.filters.active); model.clear()
    }
    @Test fun aLateFailureFromAnOldFilteredReadCannotEraseTheNewOwnersSelection() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val old = object : FilteredLibraryFake() {
            override suspend fun page(request: PageRequest): LibraryPage = if (request.filters.active)
                withContext(NonCancellable) { release.await(); throw IOException("Controlled old-owner read failure") }
                else super.page(request)
        }
        val model = LibraryViewModel(); model.bind(owner, old); advanceUntilIdle()
        model.changeFilters(DocumentFilters(status = LibraryStatus.QUEUED)); runCurrent()
        model.bind(owner.copy(revision = 2), FilteredLibraryFake()); runCurrent()
        val next = DocumentFilters(status = LibraryStatus.SUCCEEDED)
        model.changeFilters(next); runCurrent(); release.complete(Unit); advanceUntilIdle()
        assertEquals(next, model.state.request.filters); assertEquals(1, model.state.page!!.total)
        assertNull(model.state.issue); model.clear()
    }
}
