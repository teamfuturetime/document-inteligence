package vn.edu.docintel.android.review

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Controlled result-before-resume ordering; separate from actual DocumentsUI evidence. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewExportResultTest {
    @After fun reset() = Dispatchers.resetMain()

    @Test fun resultBeforeResumeDoesNotLoseDestinationDuringSessionReverification() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(reviewFixture().copy(status = "confirmed"))
        val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertNotNull(model.prepareExport())
        var writes = 0
        var received: ByteArray? = null
        val destination = object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) {
                verify(); writes++; received = bytes.clone()
            }
        }

        // A chooser can return after PAUSE without STOP. Its result precedes ON_RESUME.
        var refreshes = 0
        model.acceptExportResult(model.exportRequest?.id ?: "consumed", destination) { refreshes++ }
        assertEquals(1, refreshes)
        // Coordinator observes the session's synchronous unverified state after result delivery.
        model.pause()
        advanceUntilIdle()
        assertEquals(0, port.exports)
        assertEquals(0, writes)

        // Only a fresh verified same-owner read may consume the original user request.
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertEquals("The chooser result must survive resume verification", 1, writes)
        assertArrayEquals("server-json".toByteArray(), received)
        assertNotNull(model.state.exported)
        assertEquals(0, port.saves); assertEquals(0, port.confirms)
        model.reload(); advanceUntilIdle()
        assertEquals(1, writes); assertEquals(1, port.exports)
    }

    @Test fun resultAfterStopStillWaitsForFreshReadAndNeverReplays() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(reviewFixture().copy(status = "confirmed"))
        val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.prepareExport(); model.pause()
        var writes = 0
        val destination = object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); writes++ }
        }
        model.acceptExportResult(model.exportRequest?.id ?: "consumed", destination) {}
        advanceUntilIdle(); assertEquals(0, port.exports)
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertEquals(1, writes); assertEquals(3, port.reads) // initial, RESUME verification, post-write verification
        model.acceptExportResult(model.exportRequest?.id ?: "consumed", destination) {}
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertEquals(1, writes); assertEquals(1, port.exports)
    }

    @Test fun cancellationDiscardsTicketWithoutExportOrWrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(reviewFixture().copy(status = "confirmed"))
        val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle(); model.prepareExport()
        model.acceptExportResult(model.exportRequest?.id ?: "consumed", null) {}
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.exportTo(object : ExportDestination {
            override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("Cancelled ticket cannot write") }
        })
        advanceUntilIdle()
        assertEquals(0, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
    }

    @Test fun changedOwnerOrRevisionCannotUseReturnedDestination() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (changedOwner in listOf(false, true)) {
            val port = ReviewFake(reviewFixture().copy(status = "confirmed"))
            val model = ReviewViewModel()
            model.bind("A", port.value.target, port); advanceUntilIdle(); model.prepareExport()
            model.acceptExportResult(model.exportRequest?.id ?: "consumed", object : ExportDestination {
                override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("Stale ticket cannot write") }
            }) {
                if (changedOwner) model.clear() else port.value = port.value.copy(revision = 2)
            }
            advanceUntilIdle(); assertEquals(0, port.exports)
            model.bind(if (changedOwner) "B" else "A", port.value.target, port); advanceUntilIdle()
            assertEquals(0, port.exports); assertEquals(0, port.saves); assertEquals(0, port.confirms)
            if (!changedOwner) assertTrue(model.state.needsComparison)
            model.clear()
        }
    }
}
