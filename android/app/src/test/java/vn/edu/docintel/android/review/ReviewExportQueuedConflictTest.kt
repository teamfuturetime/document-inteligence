package vn.edu.docintel.android.review

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Main-dispatcher race controls, separate from native HTTP evidence. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportQueuedConflictTest {
    @After fun reset() = Dispatchers.resetMain()
    private val forbidden = object : ExportDestination {
        override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("409 cannot open destination") }
    }
    private fun port(release: CompletableDeferred<Unit>) = object : ReviewFake(invoiceExportFixture()) {
        override suspend fun export(base: ReviewSnapshot): ByteArray {
            exports++
            return withContext(NonCancellable) { release.await(); throw ReviewHttpException(409) }
        }
    }
    @Test fun queued409AfterPauseOrClearCannotTriggerRecoveryOrOverwriteState() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (clear in listOf(false, true)) {
            val release = CompletableDeferred<Unit>(); val port = port(release); val model = ReviewViewModel()
            try {
                model.bind("A", port.value.target, port); runCurrent()
                model.prepareExport(); model.exportTo(forbidden); runCurrent()
                assertEquals(1, port.exports)
                if (clear) model.clear() else model.pause()
                val before = model.state; val reads = port.reads
                release.complete(Unit); advanceUntilIdle()
                assertEquals(before, model.state); assertEquals(reads, port.reads)
                assertNull(model.state.comparison); assertNull(model.state.exported)
                if (!clear) {
                    model.bind("A", port.value.target, port); advanceUntilIdle()
                    assertEquals(reads + 1, port.reads); assertEquals(1, port.exports)
                    assertTrue(model.state.canExport)
                }
            } finally { release.complete(Unit); model.clear() }
        }
    }
    @Test fun queued409AfterIdentityRebindingCannotTouchTheNewSnapshotOrIssueGet() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (change in listOf("owner", "backend", "document", "run", "input")) {
            val release = CompletableDeferred<Unit>(); val port = port(release); val model = ReviewViewModel()
            try {
                model.bind("A", port.value.target, port); runCurrent()
                model.prepareExport(); model.exportTo(forbidden); runCurrent()
                val target = port.value.target
                port.value = port.value.copy(target = when (change) {
                    "document" -> target.copy(documentId = "f".repeat(32))
                    "run" -> target.copy(runId = "f".repeat(32))
                    "input" -> target.copy(inputSha256 = "f".repeat(64))
                    else -> target
                })
                model.bind("B-$change", port.value.target, port); runCurrent()
                val before = model.state; val reads = port.reads
                release.complete(Unit); advanceUntilIdle()
                assertEquals(change, before, model.state); assertEquals(change, reads, port.reads)
                assertTrue(model.isBoundTo("B-$change")); assertTrue(model.state.canExport)
                assertNull(model.state.comparison); assertNull(model.state.exported)
                assertEquals(1, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
            } finally { release.complete(Unit); model.clear() }
        }
    }
    @Test fun stillCurrentQueued409PerformsExactlyOneManualComparisonGetWithoutReplay() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val release = CompletableDeferred<Unit>(); val port = port(release); val model = ReviewViewModel()
        try {
            model.bind("A", port.value.target, port); runCurrent()
            model.prepareExport(); model.exportTo(forbidden); runCurrent()
            port.value = port.value.copy(revision = 2)
            release.complete(Unit); advanceUntilIdle()
            assertEquals(2, port.reads); assertEquals(1, port.exports)
            assertTrue(model.state.needsComparison); assertEquals(2L, model.state.comparison?.latest?.revision)
            model.useServerAfterComparison(); advanceUntilIdle()
            assertEquals(2L, model.state.snapshot?.revision); assertEquals(1, port.exports)
            assertNull(model.state.exported); assertEquals(0, port.saves); assertEquals(0, port.confirms)
        } finally { release.complete(Unit); model.clear() }
    }
}
