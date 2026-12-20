package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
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
    @Test fun v1ReloadKeepsDraftUntilExplicitServerAdoption() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port=ReviewFake();val model=ReviewViewModel()
        model.bind("owner",port.value.target,port);advanceUntilIdle()
        model.edit("seller_name","Local draft")
        val original=model.state.snapshot
        port.value=port.value.copy(revision=2,effective=port.value.effective+("seller_name" to DocumentValue.Text("Server")))
        model.reload();advanceUntilIdle()
        assertEquals(original,model.state.snapshot)
        assertEquals(DocumentValue.Text("Local draft"),model.state.draft.getValue("seller_name").value)
        assertTrue(model.state.needsComparison)
        model.useServerAfterComparison()
        assertEquals(port.value,model.state.snapshot);assertFalse(model.state.dirty)
        assertEquals(0,port.saves+port.confirms+port.exports)
    }
    @Test fun lateV2ReloadCannotReplaceAnotherOwnersSnapshot() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release=CompletableDeferred<Unit>()
        var held=false
        val port=object:ReviewFake(reviewFixture().copy(invoice=invoice())) {
            override suspend fun load():ReviewSnapshot {
                val result=value
                if(held)withContext(NonCancellable){release.await()}
                return result
            }
        }
        val model=ReviewViewModel();model.bind("old",port.value.target,port);advanceUntilIdle()
        port.value=port.value.copy(revision=2);held=true
        model.reload();runCurrent()
        val next=ReviewFake(reviewFixture().copy(target=port.value.target.copy(documentId="d".repeat(32))))
        model.bind("new",next.value.target,next);runCurrent()
        release.complete(Unit);advanceUntilIdle()
        assertEquals(next.value,model.state.snapshot);assertFalse(model.state.needsComparison)
        assertEquals(0,port.saves+port.confirms+port.exports+next.saves+next.confirms+next.exports)
    }
}
