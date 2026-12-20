package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.invoice.*
import vn.edu.docintel.android.upload.DocumentValue

@OptIn(ExperimentalCoroutinesApi::class)
class InvoiceReloadTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun invoice() = InvoiceSnapshot(InvoiceMachine(emptyMap(),emptyList()),null,emptyMap(),emptyList(),emptyList(),emptyList(),emptyList())
    @Test fun cleanV2ReceivesNewServerRevisionAndRunWithoutWrites() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val initial=reviewFixture().copy(invoice=invoice())
        val port=ReviewFake(initial);val model=ReviewViewModel()
        model.bind("owner",initial.target,port);advanceUntilIdle()
        port.value=initial.copy(revision=initial.revision+1,effective=initial.effective+("seller_name" to DocumentValue.Text("new")))
        model.reload();advanceUntilIdle()
        assertEquals(port.value,model.state.snapshot);assertFalse(model.state.needsComparison)
        port.value=port.value.copy(target=initial.target.copy(runId="f".repeat(32)),revision=1)
        model.reload();advanceUntilIdle()
        assertEquals(port.value,model.state.snapshot)
        assertEquals(0,port.saves+port.confirms+port.exports)
        assertFalse(model.state.canSave);assertFalse(model.state.canConfirm);assertNull(model.prepareExport())
    }
}
