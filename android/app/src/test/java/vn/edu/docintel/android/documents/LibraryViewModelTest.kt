package vn.edu.docintel.android.documents

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

internal open class LibraryFake : LibraryGateway {
    val requests = mutableListOf<PageRequest>()
    var total = 11
    override fun verify() { }
    override suspend fun page(request: PageRequest): LibraryPage {
        requests.add(request)
        val items = (request.offset until minOf(total, request.offset + request.limit)).map { LibrarySummary.fromWire(summaryWire(it + 1)) }
        return LibraryPage(request, total, items)
    }
    override suspend fun document(summary: LibrarySummary) = libraryDetail(summary)
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val owner = LibraryOwner(1, "http://127.0.0.1:8000")
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun pagingAndRefreshReadTheRequestedPageWithoutConcurrentDuplicates() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = LibraryFake(); val model = LibraryViewModel()
        model.bind(owner, port); model.next(); advanceUntilIdle()
        assertEquals(1, port.requests.size); assertEquals(10, model.state.page!!.items.size)
        model.next(); model.next(); advanceUntilIdle()
        assertEquals(10, model.state.request.offset); assertEquals(1, model.state.page!!.items.size)
        model.previous(); advanceUntilIdle(); assertEquals(0, model.state.request.offset)
        model.refresh(); advanceUntilIdle(); assertEquals(4, port.requests.size)
        model.clear()
    }
    @Test fun lateNoncooperativePageCannotCrossOwnerAndPauseHidesAllRows() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val old = object : LibraryFake() { override suspend fun page(request: PageRequest) = withContext(NonCancellable) { release.await(); super.page(request) } }
        val next = LibraryFake().apply { total = 1 }; val model = LibraryViewModel()
        model.bind(owner, old); runCurrent(); model.bind(owner.copy(revision = 2), next); runCurrent()
        release.complete(Unit); advanceUntilIdle(); assertEquals(1, model.state.page!!.total)
        model.pause(); assertNull(model.state.page); assertEquals(LibraryPhase.PAUSED, model.state.phase)
        model.refresh(); advanceUntilIdle(); assertEquals(1, next.requests.size)
        model.bind(owner.copy(revision = 2), next); advanceUntilIdle(); assertEquals(2, next.requests.size)
        model.clear()
    }
    @Test fun failedReadsStayManualAndTimeoutDropsUnpublishedRows() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var failing = true
        val port = object : LibraryFake() { override suspend fun page(request: PageRequest): LibraryPage { if (failing) throw IOException("Controlled"); return super.page(request) } }
        val model = LibraryViewModel(timeoutMillis = 50)
        model.bind(owner, port); advanceUntilIdle(); assertEquals(LibraryPhase.ERROR, model.state.phase)
        failing = false; model.bind(owner, port); advanceUntilIdle(); assertNull(model.state.page)
        model.refresh(); advanceUntilIdle(); assertNotNull(model.state.page)
        model.clear()
        val slow = object : LibraryFake() { override suspend fun page(request: PageRequest): LibraryPage { delay(100); return super.page(request) } }
        model.bind(owner, slow); advanceUntilIdle(); assertEquals(LibraryIssue.TIMEOUT, model.state.issue)
        assertNull(model.state.page); model.clear()
    }
}
