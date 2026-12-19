package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.documents.libraryNavigationBlock
import vn.edu.docintel.android.review.ReviewUiState
import vn.edu.docintel.android.upload.ProductDocument

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReprocessIntegrationGuardTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun uncertainOperationLocksReviewReadsAndNavigationBeforeResumeEffectsButOnlyForItsContext() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = object : ReprocessFake() { override suspend fun submit(ticket: ReprocessTicket): ProductDocument { posts++; throw IOException("Controlled unknown ACK") } }
        val model = ReprocessViewModel(); val source = ReprocessTarget.fromDocument(reprocessDocument())
        model.bind(reprocessOwner, reprocessDocument(), port); model.prepare(); runCurrent(); model.confirm(); advanceUntilIdle()
        model.pause()
        assertTrue(reprocessLocksContext(model, reprocessOwner, source))
        assertFalse(reprocessLocksContext(model, reprocessOwner.copy(revision = 2), source))
        assertFalse(reprocessLocksContext(model, reprocessOwner, source.copy(runId = "e".repeat(32))))
        assertEquals(LibraryNavigationBlock.REPROCESS_PENDING, libraryNavigationBlock(ReviewUiState(), false,
            reprocessPending = reprocessLocksContext(model, reprocessOwner, source)))
        assertEquals(1, port.posts); model.clear()
    }
    @Test fun pendingExportAndExistingReviewGuardsKeepPrecedenceAndOldCallersRemainUnlocked() {
        assertNull(libraryNavigationBlock(ReviewUiState(), false))
        assertEquals(LibraryNavigationBlock.EXPORT_PENDING, libraryNavigationBlock(ReviewUiState(), true, reprocessPending = true))
        assertEquals(LibraryNavigationBlock.COMPARISON_REQUIRED,
            libraryNavigationBlock(ReviewUiState(needsComparison = true), false, reprocessPending = true))
    }
}
