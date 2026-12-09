package vn.edu.docintel.android.review

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewLifecycleTest {
    @After fun reset() = Dispatchers.resetMain()
    @Test fun cancelBeforeSaveLaunchRequiresReadOnlyComparisonAfterResume() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(); val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        model.edit("seller_name", "Draft"); model.save(); model.pause(); advanceUntilIdle()
        assertEquals(0, port.saves); assertFalse(model.state.accessVerified); assertTrue(model.state.dirty)
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertNotNull(model.state.comparison); assertEquals(0, port.saves)
        model.keepLocalAfterComparison(); model.save(); advanceUntilIdle(); assertEquals(1, port.saves)
    }
    @Test fun staleSaveAndConfirmAcksCannotReachNewOwner() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (confirm in listOf(false, true)) {
            val release = CompletableDeferred<Unit>()
            val old = object : ReviewFake() {
                override suspend fun save(base: ReviewSnapshot, changed: Map<String, ReviewDecision>) = withContext(NonCancellable) { release.await(); super.save(base, changed) }
                override suspend fun confirm(base: ReviewSnapshot) = withContext(NonCancellable) { release.await(); super.confirm(base) }
            }
            val model = ReviewViewModel(); model.bind("A", old.value.target, old); runCurrent()
            if (confirm) model.confirm() else { model.edit("seller_name", "A draft"); model.save() }
            runCurrent()
            val next = ReviewFake(); old.active = false; model.bind("B", next.value.target, next); runCurrent()
            release.complete(Unit); advanceUntilIdle()
            assertEquals(next.value, model.state.snapshot); assertNull(model.state.notice?.takeIf { it == ReviewNotice.SAVED || it == ReviewNotice.CONFIRMED })
            assertFalse(model.state.dirty); assertEquals(0, next.saves); assertEquals(0, next.confirms)
            model.clear()
        }
    }
    @Test fun exportWaitsForRevalidationAndWritesExactServerBytesOnce() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake(reviewFixture().copy(status = "confirmed")); val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertNotNull(model.prepareExport()); model.pause()
        var received: ByteArray? = null; var writes = 0
        model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { verify(); received = bytes.clone(); writes++ } })
        advanceUntilIdle(); assertEquals(0, port.exports)
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertArrayEquals("server-json".toByteArray(), received); assertEquals(1, writes); assertEquals(1, port.exports)
        assertEquals(ReviewNotice.EXPORTED, model.state.notice); assertNotNull(model.state.exported)
        model.reload(); advanceUntilIdle(); assertEquals(1, writes)
    }
    @Test fun changedRevisionOrOwnerRejectsOldExportDestination() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        for (ownerChange in listOf(false, true)) {
            val port = ReviewFake(reviewFixture().copy(status = "confirmed")); val model = ReviewViewModel()
            model.bind("A", port.value.target, port); advanceUntilIdle(); model.prepareExport(); model.pause()
            port.value = port.value.copy(revision = 2)
            if (ownerChange) model.bind("B", port.value.target, port) else model.bind("A", port.value.target, port)
            model.exportTo(object : ExportDestination { override suspend fun write(bytes: ByteArray, verify: () -> Unit) { fail("Stale export must not open destination") } })
            advanceUntilIdle(); assertEquals(0, port.exports)
            if (!ownerChange) assertTrue(model.state.needsComparison)
            model.clear()
        }
    }
}
