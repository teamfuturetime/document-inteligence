package vn.edu.docintel.android.documents

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibrarySelectionTest {
    private val owner = LibraryOwner(1, "http://127.0.0.1:8000")
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun openingIsGetOnlyAndPagingOrSameOwnerResumeKeepsTheReviewTarget() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = LibraryFake(); val model = LibraryViewModel()
        model.bind(owner, port); advanceUntilIdle()
        val first = model.state.page!!.items.first()
        model.open(first); advanceUntilIdle(); assertEquals(first.documentId, model.state.selected!!.documentId)
        model.next(); advanceUntilIdle(); assertEquals(first.documentId, model.state.selected!!.documentId)
        model.pause(); assertEquals(first.documentId, model.state.selected!!.documentId)
        model.bind(owner, port); advanceUntilIdle(); assertEquals(first.documentId, model.state.selected!!.documentId)
        model.bind(owner.copy(revision = 2), port); advanceUntilIdle(); assertNull(model.state.selected)
        model.clear()
    }
    @Test fun guardIsCheckedBothBeforeStartingAndAfterALateRead() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var allowed = false; var reads = 0; val release = CompletableDeferred<Unit>()
        val port = object : LibraryFake() {
            override suspend fun document(summary: LibrarySummary) = withContext(NonCancellable) { reads++; release.await(); super.document(summary) }
        }
        val model = LibraryViewModel(); model.bind(owner, port); advanceUntilIdle()
        val first = model.state.page!!.items.first()
        model.open(first) { allowed }; runCurrent(); assertEquals(0, reads)
        assertEquals(LibraryIssue.NAVIGATION_BLOCKED, model.state.issue)
        allowed = true; model.open(first) { allowed }; runCurrent(); assertTrue(model.state.opening)
        allowed = false; release.complete(Unit); advanceUntilIdle()
        assertNull(model.state.selected); assertEquals(LibraryIssue.NAVIGATION_BLOCKED, model.state.issue)
        model.clear()
    }
    @Test fun lateDetailFromThePreviousOwnerNeverReappears() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>()
        val port = object : LibraryFake() { override suspend fun document(summary: LibrarySummary) = withContext(NonCancellable) { release.await(); super.document(summary) } }
        val model = LibraryViewModel(); model.bind(owner, port); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); runCurrent()
        model.bind(owner.copy(revision = 2), LibraryFake()); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertNull(model.state.selected); assertFalse(model.state.opening); model.clear()
    }
    @Test fun leavingLibraryRequiresTheSameGuardAndDoesNotSendAnyRequest() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = LibraryViewModel(); val port = LibraryFake()
        model.bind(owner, port); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); advanceUntilIdle()
        model.closeSelected { false }; assertNotNull(model.state.selected)
        assertEquals(LibraryIssue.NAVIGATION_BLOCKED, model.state.issue)
        model.closeSelected { true }; assertNull(model.state.selected)
        assertNotNull(model.state.page); assertEquals(1, port.requests.size)
        model.clear()
    }
    @Test fun explicitReloadCanAdvanceStatusWithoutRelyingOnTheCurrentlyDisplayedPage() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var reads = 0
        val port = object : LibraryFake() {
            override suspend fun document(summary: LibrarySummary) = libraryDetail(summary).copy(
                status = if (++reads == 1) "running" else "succeeded", payload = summaryWire(1))
        }
        val model = LibraryViewModel(); model.bind(owner, port); advanceUntilIdle()
        model.open(model.state.page!!.items.first()); advanceUntilIdle(); assertEquals("running", model.state.selected!!.status)
        model.next(); advanceUntilIdle()
        model.reloadSelected { false }; advanceUntilIdle(); assertEquals(1, reads)
        model.reloadSelected { true }; advanceUntilIdle(); assertEquals(2, reads)
        assertEquals("succeeded", model.state.selected!!.status); model.clear()
    }
}
