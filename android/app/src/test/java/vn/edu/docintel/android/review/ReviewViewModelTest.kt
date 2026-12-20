package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

internal open class ReviewFake(var value: ReviewSnapshot = reviewFixture()) : ReviewGateway {
    var active = true; var reads = 0; var saves = 0; var confirms = 0; var exports = 0
    override fun verify() { if (!active) throw ReviewContextException() }
    override suspend fun load(): ReviewSnapshot { reads++; return value }
    override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot {
        saves++
        if (value.revision != base.revision || value.status != base.status) throw ReviewHttpException(409)
        val effective = value.effective.toMutableMap()
        changed.forEach { (id, field) -> effective[id] = if (field.isReviewed) field.value else value.machine.getValue(id) }
        value = value.copy(revision = base.revision + 1, status = "draft", decisions = value.decisions + changed, effective = effective,
            validation = if (effective.values.any { it == DocumentValue.Missing }) listOf(ReviewValidation("seller_name", "MISSING_REQUIRED", "Required")) else emptyList())
        return value
    }
    override suspend fun confirm(base: ReviewSnapshot): ReviewSnapshot {
        confirms++
        if (base.revision != value.revision || base.status != value.status) throw ReviewHttpException(409)
        value = value.copy(status = "confirmed"); return value
    }
    override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; return "server-json".toByteArray() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.model(port: ReviewFake = ReviewFake()): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel().also { it.bind("owner-a", port.value.target, port); advanceUntilIdle() }
    }
    @Test fun editDeleteDiscardAndPersistDoNotChangeMachinePrediction() = runTest {
        val port = ReviewFake(); val model = model(port)
        model.delete("seller_name"); assertEquals(DocumentValue.Missing, model.state.draft.getValue("seller_name").value)
        assertEquals(DocumentValue.Text("Machine"), model.state.snapshot!!.machine["seller_name"])
        model.discard(); assertFalse(model.state.dirty)
        model.edit("total_amount", "0"); model.save(); assertTrue(model.state.busy); advanceUntilIdle()
        assertEquals(2L, model.state.snapshot!!.revision); assertFalse(model.state.dirty)
        assertEquals(DocumentValue.Integer(0), model.state.snapshot!!.effective["total_amount"])
        model.reload(); advanceUntilIdle(); assertEquals(1, port.saves)
    }
    @Test fun supplementaryEditUsesBackendCodepointLimitWithoutSendingRequests() = runTest {
        val port=ReviewFake();val model=model(port)
        val value=String(Character.toChars(0x20000)).repeat(16000)
        model.edit("seller_name",value)
        assertNull(model.state.issue)
        assertEquals(DocumentValue.Text(value),model.state.draft.getValue("seller_name").value)
        model.edit("seller_name",value+"A")
        assertEquals(ReviewIssue.INVALID_EDIT,model.state.issue)
        assertEquals(DocumentValue.Text(value),model.state.draft.getValue("seller_name").value)
        assertEquals(0,port.saves);assertEquals(0,port.confirms);assertEquals(0,port.exports)
    }
    @Test fun conflictRequiresManualComparisonAndNeverAutoWrites() = runTest {
        val port = ReviewFake(); val model = model(port)
        model.edit("seller_name", "Local")
        port.value = port.value.copy(revision = 2, decisions = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Text("Other"))))
        model.save(); advanceUntilIdle()
        assertEquals(1, port.saves); assertTrue(model.state.needsComparison); assertFalse(model.state.canSave)
        val compare = model.state.comparison!!
        assertEquals(1L, compare.original.revision); assertEquals(2L, compare.latest.revision)
        assertEquals(DocumentValue.Text("Local"), compare.local.getValue("seller_name").value)
        model.keepLocalAfterComparison(); assertEquals(1, port.saves)
        port.value = port.value.copy(revision = 3)
        model.save(); advanceUntilIdle(); assertEquals(2, port.saves); assertEquals(3L, model.state.comparison!!.latest.revision)
        model.useServerAfterComparison(); assertFalse(model.state.dirty); assertEquals(2, port.saves)
    }
    @Test fun unknownAckBlocksWritesUntilReadOnlyComparison() = runTest {
        val port = object : ReviewFake() {
            override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>): ReviewSnapshot {
                super.save(base, changed); throw IOException("Synthetic ACK loss")
            }
        }
        val model = model(port); model.edit("seller_name", "Saved despite lost ACK"); model.save(); advanceUntilIdle()
        assertEquals(ReviewIssue.UNKNOWN_WRITE, model.state.issue); assertFalse(model.state.canSave); assertTrue(model.state.dirty)
        model.save(); advanceUntilIdle(); assertEquals(1, port.saves)
        model.reload(); advanceUntilIdle(); assertEquals(2L, model.state.comparison!!.latest.revision); assertEquals(1, port.saves)
        model.useServerAfterComparison(); assertFalse(model.state.dirty)
    }
    @Test fun confirmRequiresCleanValidPersistedRevisionAndExplicitReopening() = runTest {
        val port = ReviewFake(); val model = model(port)
        model.edit("seller_name", "Changed"); model.confirm(); assertEquals(0, port.confirms)
        model.save(); advanceUntilIdle(); model.confirm(); advanceUntilIdle()
        assertEquals(1, port.confirms); assertTrue(model.state.canExport)
        model.edit("seller_name", "Reopen"); model.save(); advanceUntilIdle(); assertEquals(1, port.saves)
        model.save(reopenConfirmed = true); advanceUntilIdle(); assertEquals(2, port.saves); assertFalse(model.state.snapshot!!.confirmed)
        model.delete("seller_name"); model.save(); advanceUntilIdle(); assertFalse(model.state.canConfirm)
    }
    @Test fun crossRunConflictCannotApplyLocalEditsToNewRun() = runTest {
        val port = ReviewFake(); val model = model(port)
        model.edit("seller_name", "Old run draft")
        port.value = port.value.copy(target = port.value.target.copy(runId = "e".repeat(32)), revision = 2)
        model.save(); advanceUntilIdle(); assertFalse(model.state.comparison!!.sameRun)
        model.keepLocalAfterComparison(); assertTrue(model.state.needsComparison)
        model.useServerAfterComparison(); assertEquals("e".repeat(32), model.state.snapshot!!.target.runId); assertFalse(model.state.dirty)
    }
    @Test fun oldOwnerOrDocumentCompletionCannotRepopulateNewContext() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>(); val settled = CompletableDeferred<Unit>()
        val old = object : ReviewFake() {
            override suspend fun load() = withContext(NonCancellable) { release.await(); settled.complete(Unit); value }
        }
        val model = ReviewViewModel(); model.bind("A", old.value.target, old); runCurrent()
        val next = ReviewFake(reviewFixture().copy(target = reviewFixture().target.copy(documentId = "d".repeat(32))))
        old.active = false; model.bind("B", next.value.target, next); runCurrent()
        release.complete(Unit); advanceUntilIdle(); settled.await()
        assertEquals(next.value.target, model.state.snapshot!!.target); assertFalse(model.state.dirty)
    }
}
