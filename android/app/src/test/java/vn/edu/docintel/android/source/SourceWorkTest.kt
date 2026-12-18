package vn.edu.docintel.android.source

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class SourceWorkTest {
    @Test fun heldCleanupStillOwnsCapacityAndNewWorkFailsWithoutQueueing() {
        val gate = SourceWork(1); val started = CountDownLatch(1); val release = CountDownLatch(1)
        val finished = CountDownLatch(1); val actions = AtomicInteger()
        val worker = Thread {
            try { gate.execute { actions.incrementAndGet(); started.countDown(); check(release.await(5, TimeUnit.SECONDS)) } }
            finally { finished.countDown() }
        }
        worker.start()
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            assertThrows(SourceBusyException::class.java) { gate.execute { actions.incrementAndGet() } }
            assertEquals(1, actions.get())
        } finally { release.countDown(); assertTrue(finished.await(5, TimeUnit.SECONDS)); worker.join(5000) }
        assertEquals(2, gate.execute { actions.incrementAndGet() })
    }
    @Test fun exceptionalWorkRetiresItsSlotExactlyOnce() {
        val gate = SourceWork(1)
        assertThrows(IOException::class.java) { gate.execute<Unit> { throw IOException("Controlled") } }
        assertEquals("next", gate.execute { "next" })
        assertThrows(IllegalArgumentException::class.java) { SourceWork(0) }
        assertThrows(IllegalArgumentException::class.java) { SourceWork(3) }
    }
    @Test fun cancellationCleanupRetainsItsSlotAfterTheWorkerFinishes() {
        val gate = SourceWork(1)
        val work = gate.acquire()
        val cancel = checkNotNull(work.retain())
        work.close(); work.close()
        assertThrows(SourceBusyException::class.java) { gate.acquire() }
        cancel.close(); cancel.close()
        assertNull(work.retain())
        gate.acquire().close()
    }
}
