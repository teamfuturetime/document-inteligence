package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceWriteFailureTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: InvoiceRevisionFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun rejectedSaveKeepsDraftEditableAndWaitsForExplicitRetry() = runTest {
        var reject = true
        val port = object : InvoiceRevisionFake() {
            override suspend fun saveInvoice(base: ReviewSnapshot, changed: Map<String, ReviewDecision>, edits: InvoiceEdits?): ReviewSnapshot {
                if (reject) { invoiceSaves++; throw ReviewHttpException(422) }
                return super.saveInvoice(base, changed, edits)
            }
        }
        val model = model(port); model.addInvoiceRow(); val draft = model.state.invoiceDraft
        model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.REJECTED, model.state.issue)
        assertEquals(draft, model.state.invoiceDraft); assertTrue(model.state.canSave)
        assertFalse(model.state.needsComparison); assertEquals(1, port.invoiceSaves)
        reject = false; advanceUntilIdle(); assertEquals(1, port.invoiceSaves)
        model.save(); advanceUntilIdle()
        assertEquals(2, port.invoiceSaves); assertEquals(2L, model.state.snapshot!!.revision)
    }
    @Test fun lostConfirmationAckRequiresManualGetAndNeverPostsAgain() = runTest {
        val port = object : InvoiceRevisionFake() {
            override suspend fun confirmInvoice(base: ReviewSnapshot): ReviewSnapshot {
                super.confirmInvoice(base)
                throw IOException("Controlled confirmation ACK delivery loss")
            }
        }
        val model = model(port); model.confirm(); advanceUntilIdle()
        assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue)
        assertFalse(model.state.snapshot!!.confirmed); assertTrue(port.value.confirmed)
        model.confirm(); model.save(); advanceUntilIdle(); assertEquals(1, port.invoiceConfirms)
        model.reload(); advanceUntilIdle()
        assertFalse(model.state.snapshot!!.confirmed); assertNotNull(model.state.comparison)
        assertEquals(1L, model.state.comparison!!.latest.revision)
        model.useServerAfterComparison()
        assertTrue(model.state.snapshot!!.confirmed); assertFalse(model.state.dirty)
        assertEquals(1, port.invoiceConfirms); assertEquals(0, port.invoiceSaves)
    }
    @Test fun confirmationConflictDoesOneGetAndRetainsUnconfirmedSnapshotUntilChoice() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        port.value = invoiceRevisionFixture(revision = 2)
        model.confirm(); advanceUntilIdle()
        assertEquals(1, port.invoiceConfirms); assertEquals(2, port.reads)
        assertEquals(1L, model.state.snapshot!!.revision); assertFalse(model.state.canConfirm)
        model.useServerAfterComparison()
        assertEquals(2L, model.state.snapshot!!.revision)
        assertEquals(1, port.invoiceConfirms); assertTrue(model.state.canConfirm)
    }
}
