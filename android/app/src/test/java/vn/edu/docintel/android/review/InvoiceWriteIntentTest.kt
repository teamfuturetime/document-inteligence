package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceWriteIntentTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun delayedWriteIntentCannotAuthorizeAnotherOwnerOrNewSnapshot() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val first = InvoiceRevisionFake(); val model = ReviewViewModel()
        model.bind("first", first.value.target, first); advanceUntilIdle()
        val stale = model.state.snapshot!!
        val next = InvoiceRevisionFake(); model.bind("next", next.value.target, next); advanceUntilIdle()
        model.confirm(stale); advanceUntilIdle()
        assertEquals(0, next.invoiceConfirms)
        model.addInvoiceRow(); val draft = model.state.invoiceDraft
        model.save(true, stale); advanceUntilIdle()
        assertEquals(0, next.invoiceSaves); assertEquals(draft, model.state.invoiceDraft)
        val current = model.state.snapshot!!
        model.save(expected = current); advanceUntilIdle()
        assertEquals(1, next.invoiceSaves)
        model.confirm(current); advanceUntilIdle(); assertEquals(0, next.invoiceConfirms)
        model.confirm(model.state.snapshot); advanceUntilIdle(); assertEquals(1, next.invoiceConfirms)
    }
}
