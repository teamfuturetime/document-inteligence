package vn.edu.docintel.android.reprocess

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewHttpException

/** Real repository/ReviewIo workers; the exception is queued on Main before invalidation. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReprocessQueuedConflictTest {
    @Test fun cancelBeforeQueuedConflictIsDeliveredKeepsManualGetRecoveryUsable() = queuedConflict { race ->
        race.model.cancel()
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, race.model.state.phase)
        assertEquals(ReprocessIssue.CANCELED, race.model.state.issue)
        race.deliverStaleFailure()
        race.model.recover()
        race.main.until { race.model.state.phase == ReprocessPhase.COMPARISON }
        assertEquals(race.latest, race.model.state.comparison)
        assertEquals(2, race.fetches.get()); assertEquals(1, race.posts.get())
    }

    @Test fun pauseBeforeQueuedConflictIsDeliveredKeepsRecoveryUntilExplicitResumeAndRead() = queuedConflict { race ->
        race.model.pause()
        assertTrue(race.model.paused)
        assertEquals(ReprocessPhase.RECOVERY_REQUIRED, race.model.state.phase)
        race.deliverStaleFailure()
        race.model.recover(); race.main.drain()
        assertEquals(1, race.fetches.get())
        race.model.bind(reprocessOwner, race.original, race.repository)
        race.model.recover()
        race.main.until { race.model.state.phase == ReprocessPhase.COMPARISON }
        assertEquals(2, race.fetches.get()); assertEquals(1, race.posts.get())
    }

    @Test fun ownerChangeBeforeQueuedConflictIsDeliveredKeepsTheNewBindingIdle() = queuedConflict { race ->
        val owner = reprocessOwner.copy(revision = 2)
        val next = ReprocessFake()
        race.model.bind(owner, race.original, next)
        race.deliverStaleFailure()
        assertTrue(race.model.isBoundTo(owner, ReprocessTarget.fromDocument(race.original)))
        race.assertIdleWithoutCalls(next)
    }

    @Test fun backendChangeBeforeQueuedConflictIsDeliveredKeepsTheNewBindingIdle() = queuedConflict { race ->
        val owner = reprocessOwner.copy(backend = "http://127.0.0.1:9000")
        val next = ReprocessFake()
        race.model.bind(owner, race.original, next)
        race.deliverStaleFailure()
        assertTrue(race.model.isBoundTo(owner, ReprocessTarget.fromDocument(race.original)))
        race.assertIdleWithoutCalls(next)
    }

    @Test fun documentChangeBeforeQueuedConflictIsDeliveredKeepsTheNewTargetIdle() = queuedConflict { race ->
        val document = reprocessDocument(id = "e".repeat(32))
        val next = ReprocessFake()
        race.model.bind(reprocessOwner, document, next)
        race.deliverStaleFailure()
        assertEquals(ReprocessTarget.fromDocument(document), race.model.state.source)
        race.assertIdleWithoutCalls(next)
    }

    @Test fun clearBeforeQueuedConflictIsDeliveredKeepsTheModelEmpty() = queuedConflict { race ->
        race.model.clear()
        race.deliverStaleFailure()
        assertEquals(ReprocessUiState(), race.model.state)
    }

    @Test fun currentQueuedConflictStillReadsLatestExactlyOnceWithoutReposting() = queuedConflict { race ->
        race.failure.run()
        race.main.until { race.model.state.phase == ReprocessPhase.COMPARISON }
        assertEquals(ReprocessIssue.CONFLICT, race.model.state.issue)
        assertEquals(race.latest, race.model.state.comparison)
        assertNull(race.model.state.result); assertNull(race.model.state.ticket)
        assertEquals(2, race.fetches.get()); assertEquals(2, race.probes.get()); assertEquals(1, race.posts.get())
        race.model.prepare(); race.model.confirm(); race.main.drain()
        assertEquals(2, race.fetches.get()); assertEquals(1, race.posts.get())
    }

    private fun queuedConflict(check: (ConflictRace) -> Unit) {
        val main = QueuedMain()
        Dispatchers.setMain(main)
        val race = ConflictRace(main)
        try {
            race.model.bind(reprocessOwner, race.original, race.repository)
            race.model.prepare()
            main.until { race.model.state.phase == ReprocessPhase.CONFIRMING }
            race.model.confirm()
            main.take().run() // Suspend submit before letting its ReviewIo worker return the failure.
            assertTrue(race.submitted.await(5, TimeUnit.SECONDS))
            race.releaseFailure.countDown()
            race.failure = main.take() // Capture its Main callback without running it yet.
            assertEquals(ReprocessPhase.SUBMITTING, race.model.state.phase)
            assertEquals(1, race.fetches.get()); assertEquals(1, race.posts.get())
            check(race)
        } finally {
            race.releaseFailure.countDown()
            race.model.clear()
            main.drain()
            Dispatchers.resetMain()
        }
    }

    private class ConflictRace(val main: QueuedMain) {
        val original = reprocessDocument()
        val latest = reprocessDocument(run = "d".repeat(32))
        val fetches = AtomicInteger()
        val posts = AtomicInteger()
        val probes = AtomicInteger()
        val verifies = AtomicInteger()
        val submitted = CountDownLatch(1)
        val releaseFailure = CountDownLatch(1)
        val repository = ReprocessRepository({ verifies.incrementAndGet(); Unit },
            { probes.incrementAndGet(); reprocessReady() },
            { _, _ -> byteArrayOf(fetches.incrementAndGet().toByte()) },
            { _, _ ->
                posts.incrementAndGet(); submitted.countDown()
                check(releaseFailure.await(5, TimeUnit.SECONDS)) { "Submit failure was not released" }
                throw ReviewHttpException(409)
            },
            { if (it.single() == 1.toByte()) original else latest })
        val model = ReprocessViewModel()
        lateinit var failure: Runnable

        fun deliverStaleFailure() {
            val before = model.state
            val calls = verifies.get()
            failure.run(); main.drain()
            assertEquals(before, model.state)
            assertEquals(calls, verifies.get())
            assertEquals(1, fetches.get()); assertEquals(1, posts.get()); assertEquals(2, probes.get())
        }

        fun assertIdleWithoutCalls(next: ReprocessFake) {
            assertEquals(ReprocessPhase.IDLE, model.state.phase)
            assertFalse(model.state.locksContext)
            assertNull(model.state.result); assertNull(model.state.comparison); assertNull(model.state.issue)
            assertEquals(0, next.prepares); assertEquals(0, next.posts); assertEquals(0, next.gets)
        }
    }

    private class QueuedMain : CoroutineDispatcher() {
        private val queue = LinkedBlockingQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun take(): Runnable = checkNotNull(queue.poll(5, TimeUnit.SECONDS)) { "Expected a queued Main callback" }
        fun until(ready: () -> Boolean) {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (!ready()) {
                val task = checkNotNull(queue.poll((deadline - System.nanoTime()).coerceAtLeast(0), TimeUnit.NANOSECONDS)) {
                    "Expected a Main callback before the state deadline"
                }
                task.run()
            }
        }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }
}
