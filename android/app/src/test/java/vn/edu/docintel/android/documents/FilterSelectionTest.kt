package vn.edu.docintel.android.documents

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FilterSelectionTest {
    private val owner = LibraryOwner(1, "http://127.0.0.1:8000")
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun changingFiltersQueriesAllDocumentsAndResetsThePreviousOffset() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = FilteredLibraryFake(); val model = LibraryViewModel()
        model.bind(owner, port); advanceUntilIdle(); model.next(); advanceUntilIdle()
        assertEquals(10, model.state.request.offset)
        val filter = DocumentFilters(status = LibraryStatus.SUCCEEDED)
        model.changeFilters(filter); assertEquals(0, model.state.request.offset); assertNull(model.state.page)
        advanceUntilIdle()
        assertEquals(1, model.state.page!!.total)
        assertEquals(25.toString(16).padStart(32, '0'), model.state.page!!.items.single().documentId)
        assertEquals(filter, port.requests.last().filters)
        val calls = port.requests.size; model.changeFilters(filter); advanceUntilIdle(); assertEquals(calls, port.requests.size)
        model.clear()
    }
    @Test fun changingListFiltersDoesNotDiscardTheOpenedReviewTarget() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = FilteredLibraryFake(); val model = LibraryViewModel()
        model.bind(owner, port); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); advanceUntilIdle(); val selected = model.state.selected
        model.changeFilters(DocumentFilters(LibraryDocumentType.APPLICATION)); advanceUntilIdle()
        assertSame(selected, model.state.selected)
        model.clearFilters(); advanceUntilIdle(); assertFalse(model.state.request.filters.active)
        assertSame(selected, model.state.selected); model.clear()
    }
    @Test fun lateNoncooperativeFilteredPageCannotReplaceTheNewerQueryOrItsTotal() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val port = object : FilteredLibraryFake() {
            override suspend fun page(request: PageRequest): LibraryPage = if (request.filters.status == LibraryStatus.QUEUED)
                withContext(NonCancellable) { release.await(); super.page(request) } else super.page(request)
        }
        val model = LibraryViewModel(); model.bind(owner, port); advanceUntilIdle()
        model.changeFilters(DocumentFilters(status = LibraryStatus.QUEUED)); runCurrent()
        model.changeFilters(DocumentFilters(status = LibraryStatus.SUCCEEDED)); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertEquals(LibraryStatus.SUCCEEDED, model.state.request.filters.status)
        assertEquals(1, model.state.page!!.total)
        assertEquals("succeeded", model.state.page!!.items.single().status)
        model.clear()
    }
}
