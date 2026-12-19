package vn.edu.docintel.android.documents

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FilteredRefreshTest {
    private val owner = LibraryOwner(1, "http://127.0.0.1:8000")
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun refreshingAShrunkenFilteredLastPageKeepsFiltersAndMovesToARealOffset() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = FilteredLibraryFake(); val model = LibraryViewModel()
        model.bind(owner, port); advanceUntilIdle()
        val filter = DocumentFilters(status = LibraryStatus.QUEUED)
        model.changeFilters(filter); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); advanceUntilIdle(); val selected = model.state.selected
        model.next(); advanceUntilIdle(); assertEquals(10, model.state.request.offset)
        port.rows = port.rows.filter(filter::matches).take(1)
        val before = port.requests.size
        model.refresh(); advanceUntilIdle()
        assertEquals(2, port.requests.size - before)
        assertEquals(0, model.state.request.offset); assertEquals(filter, model.state.request.filters)
        assertEquals(1, model.state.page!!.total); assertSame(selected, model.state.selected)
        assertTrue(port.requests.takeLast(2).all { it.filters == filter })
        model.clear()
    }
    @Test fun repeatedConcurrentShrinkStopsAfterOneCorrectionAndRequiresManualRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var shrinking = false; var corrections = 0
        val port = object : FilteredLibraryFake() {
            override suspend fun page(request: PageRequest): LibraryPage {
                if (shrinking && corrections < 2) {
                    requests.add(request); corrections++
                    return LibraryPage(request, if (corrections == 1) 15 else 1, emptyList())
                }
                return super.page(request)
            }
        }
        val model = LibraryViewModel(); model.bind(owner, port); advanceUntilIdle()
        model.next(); advanceUntilIdle(); model.next(); advanceUntilIdle()
        assertEquals(20, model.state.request.offset)
        shrinking = true; model.refresh(); advanceUntilIdle()
        assertEquals(2, corrections); assertEquals(LibraryIssue.LIST_CHANGED, model.state.issue)
        assertEquals(0, model.state.request.offset); assertNull(model.state.page)
        val calls = port.requests.size; advanceUntilIdle(); assertEquals(calls, port.requests.size)
        port.rows = port.rows.take(1); model.refresh(); advanceUntilIdle()
        assertEquals(1, model.state.page!!.total); assertEquals(LibraryPhase.READY, model.state.phase)
        model.clear()
    }
}
