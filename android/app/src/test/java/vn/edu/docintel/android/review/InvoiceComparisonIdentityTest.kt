package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceComparisonIdentityTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun earlierOwnersComparisonCallbacksCannotAdoptOrRebaseANewComparison() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val model = ReviewViewModel()
        fun bind(port: InvoiceRevisionFake, owner: String) { model.bind(owner, port.value.target, port) }
        val first = InvoiceRevisionFake(); bind(first, "first"); advanceUntilIdle()
        model.addInvoiceRow(); first.value = first.value.copy(revision = 2)
        model.save(); advanceUntilIdle(); val stale = model.state.comparison!!
        val second = InvoiceRevisionFake(); bind(second, "second"); advanceUntilIdle()
        model.addInvoiceRow(); second.value = second.value.copy(revision = 2)
        model.save(); advanceUntilIdle(); val before = model.state
        model.keepLocalAfterComparison(stale); model.useServerAfterComparison(stale)
        assertSame(before, model.state)
        assertEquals(1, first.invoiceSaves); assertEquals(1, second.invoiceSaves)
        val current = model.state.comparison!!
        model.useServerAfterComparison(current); val adopted = model.state
        model.keepLocalAfterComparison(current); model.useServerAfterComparison(current)
        assertSame(adopted, model.state); assertFalse(model.state.dirty)
        assertEquals(2L, model.state.snapshot!!.revision)
    }
}
