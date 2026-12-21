package vn.edu.docintel.android.review

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceEdits

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceQueuedCallbackTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun queuedConflictCannotStartComparisonAfterPauseClearOrContextReplacement() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (action in listOf("pause", "clear", "owner", "backend", "document", "run")) {
            val release = CompletableDeferred<Unit>()
            val port = object : InvoiceRevisionFake() {
                override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                    invoiceSaves++
                    withContext(NonCancellable) { release.await() }
                    throw ReviewHttpException(409)
                }
            }
            val model = ReviewViewModel(); model.bind("owner", port.value.target, port); runCurrent()
            model.addInvoiceRow(); model.save(); runCurrent()
            assertEquals(1, port.invoiceSaves)
            release.complete(Unit) // Queued on Main; deliberately not dispatched yet.
            val next = InvoiceRevisionFake(port.value.copy(target = port.value.target.copy(
                documentId = if (action == "document") "f".repeat(32) else port.value.target.documentId,
                runId = if (action == "run") "f".repeat(32) else port.value.target.runId)))
            when (action) {
                "pause" -> model.pause()
                "clear" -> model.clear()
                else -> model.bind("new-$action", next.value.target, next)
            }
            advanceUntilIdle()
            assertEquals(action, 1, port.reads)
            assertNull(action, model.state.comparison)
            when (action) {
                "pause" -> { assertFalse(model.state.accessVerified); assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue) }
                "clear" -> assertNull(model.state.snapshot)
                else -> { assertEquals(next.value, model.state.snapshot); assertFalse(model.state.dirty); assertNull(model.state.issue) }
            }
            assertEquals(0, next.invoiceSaves + next.invoiceConfirms + next.exports)
            model.clear()
        }
    }
}
