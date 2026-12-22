package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.InvoiceAddress

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceRevisionConfirmTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: InvoiceRevisionFake): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun confirmUsesSavedRevisionAndDoesNotClearDirtyValuesImplicitly() = runTest {
        val port = InvoiceRevisionFake(); val model = model(port)
        model.editInvoice(InvoiceAddress("buyer_name"), "Saved buyer")
        model.confirm(); advanceUntilIdle(); assertEquals(0, port.invoiceConfirms)
        model.save(); advanceUntilIdle()
        assertTrue(model.state.canConfirm)
        model.confirm(); model.confirm(); advanceUntilIdle()
        assertEquals(1, port.invoiceConfirms); assertEquals(0, port.confirms)
        assertEquals(2L, model.state.snapshot!!.revision); assertTrue(model.state.snapshot!!.confirmed)
        assertEquals(ReviewNotice.CONFIRMED, model.state.notice)
        assertFalse(model.state.canConfirm); assertTrue(model.state.canExport)
        assertFalse(model.state.snapshot!!.supportsLegacyActions)
        assertEquals(0, port.exports)
    }
    @Test fun invoiceAndFlatErrorsBlockButWarningsDoNotBlockConfirmation() = runTest {
        val base = invoiceRevisionFixture()
        for (invalid in listOf(base.copy(validation = listOf(ReviewValidation("seller_name", "REQUIRED", "Required"))),
            base.copy(invoice = base.invoice!!.copy(errors = listOf("Invalid quantity"))),
            base.copy(invoice = base.invoice!!.copy(validationKnown = false)))) {
            val port = InvoiceRevisionFake(invalid); val model = model(port)
            assertFalse(model.state.canConfirm); model.confirm(); advanceUntilIdle()
            assertEquals(0, port.invoiceConfirms); model.clear()
        }
        val port = InvoiceRevisionFake(base.copy(invoice = base.invoice!!.copy(warnings = listOf("Arithmetic warning"))))
        val model = model(port); assertTrue(model.state.canConfirm)
        model.confirm(); advanceUntilIdle(); assertEquals(1, port.invoiceConfirms)
    }
    @Test fun changedConfirmationAckRequiresRecoveryInsteadOfReportingSuccess() = runTest {
        val port = object : InvoiceRevisionFake() {
            override suspend fun confirmInvoice(base: ReviewSnapshot) = super.confirmInvoice(base).copy(revision = base.revision + 1)
        }
        val model = model(port); model.confirm(); advanceUntilIdle()
        assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue)
        assertTrue(model.state.needsComparison); assertFalse(model.state.snapshot!!.confirmed)
        assertNull(model.state.notice); assertEquals(1, port.invoiceConfirms)
    }
}
