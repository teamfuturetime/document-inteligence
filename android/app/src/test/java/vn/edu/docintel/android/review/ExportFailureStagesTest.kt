package vn.edu.docintel.android.review

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExportFailureStagesTest {
    @After fun reset() = Dispatchers.resetMain()
    private fun TestScope.bound(port: ReviewFake, timeout: Long = 100): ReviewViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return ReviewViewModel(timeout).also { it.bind("A", port.value.target, port); advanceUntilIdle(); it.prepareExport() }
    }
    private fun assertFailure(model: ReviewViewModel, phase: ExportPhase, reason: ExportFailureReason) {
        assertEquals(ExportFailure(phase, reason, true), model.state.exportFailure)
        assertNull(model.state.exported); assertNotEquals(ReviewNotice.EXPORTED, model.state.notice)
        assertFalse(model.hasPendingExport)
    }
    @Test fun transportAndContractFailuresNeverOpenTheDestination() = runTest {
        for ((error, reason) in listOf(IOException("private canary") to ExportFailureReason.TRANSPORT,
            ReviewContractException() to ExportFailureReason.CONTRACT)) {
            val port = object : ReviewFake(invoiceExportFixture()) {
                override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; throw error }
            }
            val model = bound(port); var writes = 0
            model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { writes++ } })
            advanceUntilIdle(); assertFailure(model, ExportPhase.DOWNLOAD, reason)
            assertEquals(0, writes); assertEquals(1, port.exports)
            assertFalse(model.state.exportFailure.toString().contains("canary"))
            model.reload(); advanceUntilIdle(); assertEquals(1, port.exports); assertNull(model.state.exportFailure)
        }
    }
    @Test fun destinationDenialAndIoHaveTheirOwnReasonsAndWipeTheBuffer() = runTest {
        for ((error, reason) in listOf(SecurityException("content://private") to ExportFailureReason.PERMISSION,
            IOException("private destination") to ExportFailureReason.IO)) {
            val bytes = "server-json".toByteArray()
            val port = object : ReviewFake(invoiceExportFixture()) {
                override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; return bytes }
            }
            val model = bound(port)
            model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); throw error } })
            advanceUntilIdle(); assertFailure(model, ExportPhase.DESTINATION, reason)
            assertTrue(bytes.all { it == 0.toByte() }); assertEquals(1, port.exports)
            model.reload(); advanceUntilIdle(); assertEquals(1, port.exports)
        }
    }
    @Test fun destinationTimeoutKeepsTheExistingDeadlineAndCannotReportSuccess() = runTest {
        val port = ReviewFake(invoiceExportFixture()); val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { awaitCancellation() } })
        advanceUntilIdle(); assertFailure(model, ExportPhase.DESTINATION, ExportFailureReason.DEADLINE)
        assertEquals(1, port.exports); assertEquals(1, port.reads)
    }
    @Test fun postWriteSnapshotChangePreservesComparisonAndWarnsFileMayExist() = runTest {
        val port = ReviewFake(invoiceExportFixture()); val model = bound(port); var writes = 0
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
            verify(); writes++; port.value = port.value.copy(revision = port.value.revision + 1)
        } })
        advanceUntilIdle(); assertFailure(model, ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.SNAPSHOT)
        assertTrue(model.state.needsComparison); assertNotNull(model.state.comparison)
        assertEquals(1, writes); assertEquals(1, port.exports)
    }
    @Test fun failedPostWriteReadIsNotADestinationFailureOrExportedReceipt() = runTest {
        val port = object : ReviewFake(invoiceExportFixture()) {
            var written = false
            override suspend fun load(): ReviewSnapshot { if (written) throw IOException("private backend"); return super.load() }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); port.written = true } })
        advanceUntilIdle(); assertFailure(model, ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.TRANSPORT)
        assertEquals(1, port.exports)
    }
    @Test fun chooserFailureAndUserCancellationRemainDifferentAndCorrelated() = runTest {
        val port = ReviewFake(invoiceExportFixture()); val model = bound(port)
        val first = model.exportRequest!!.id; model.exportLaunchFailed(first)
        assertEquals(ExportFailure(ExportPhase.CHOOSER, ExportFailureReason.LAUNCH, false), model.state.exportFailure)
        model.prepareExport(); val next = model.exportRequest!!.id
        model.exportLaunchFailed(first); assertEquals(next, model.exportRequest?.id)
        model.acceptExportResult(next, null) { fail("Cancel must not revalidate") }
        assertNull(model.state.exportFailure); assertNull(model.state.issue); assertEquals(0, port.exports)
    }
    @Test fun sessionLostAfterWriteKeepsARedactedWarningOnlyForTheOriginalContext() = runTest {
        val port = ReviewFake(invoiceExportFixture()); val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
            verify(); port.active = false
        } })
        advanceUntilIdle()
        assertFailure(model, ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.SESSION)
        assertEquals(ReviewIssue.AUTHENTICATION, model.state.issue)
        assertNull(model.state.snapshot)
        assertNotNull(model.exportFailureFor("A")); assertNull(model.exportFailureFor("B"))
        val next = ReviewFake(invoiceExportFixture())
        model.bind("B", next.value.target, next); advanceUntilIdle()
        assertNull(model.state.exportFailure); assertNull(model.exportFailureFor("A"))
        assertEquals(1, port.exports); assertEquals(0, next.exports)
    }
    @Test fun oldDownloadFailureCannotAppearAfterBindingANewOwner() = runTest {
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        val port = object : ReviewFake(invoiceExportFixture()) {
            override suspend fun export(base: ReviewSnapshot): ByteArray {
                exports++
                return kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    release.await(); throw IOException("late private callback")
                }
            }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("Old destination write") } })
        runCurrent()
        val next = ReviewFake(invoiceExportFixture())
        model.bind("B", next.value.target, next); runCurrent()
        release.complete(Unit); advanceUntilIdle()
        assertNull(model.state.exportFailure); assertNull(model.state.issue); assertNull(model.state.exported)
        assertEquals(1, port.exports); assertEquals(0, next.exports)
    }
    @Test fun postWriteDeadlineIsNotMisreportedAsDestinationIo() = runTest {
        val port = object : ReviewFake(invoiceExportFixture()) {
            var written = false
            override suspend fun load(): ReviewSnapshot {
                if (written) awaitCancellation()
                return super.load()
            }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); port.written = true } })
        advanceUntilIdle(); assertFailure(model, ExportPhase.POST_WRITE_VERIFY, ExportFailureReason.DEADLINE)
        assertEquals(1, port.exports)
    }

    @Test fun invalidEditAfterExportFailureShowsTheNewInputIssue() = runTest {
        val port = object : ReviewFake(invoiceExportFixture()) {
            override suspend fun export(base: ReviewSnapshot): ByteArray { exports++; throw IOException("backend unavailable") }
        }
        val model = bound(port)
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("No write") } })
        advanceUntilIdle(); assertFailure(model, ExportPhase.DOWNLOAD, ExportFailureReason.TRANSPORT)
        model.editInvoice(vn.edu.docintel.android.invoice.InvoiceAddress("buyer_name"), "x".repeat(2049))
        assertEquals(ReviewIssue.INVALID_EDIT, model.state.issue)
        assertNull(model.state.exportFailure); assertNull(model.exportFailureFor("A"))
        assertEquals(1, port.exports); assertFalse(model.state.dirty)
    }

}
