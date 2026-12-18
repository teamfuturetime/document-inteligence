package vn.edu.docintel.android.source

import java.io.IOException
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean

class SourceBusyException : IOException("Source reader capacity is occupied")

/** No waiting queue: a slot belongs to actual IO/decode work and every cleanup participant. */
class SourceWork(private val capacity: Int = 2) {
    init { require(capacity in 1..2) }
    private val slots = Semaphore(capacity)

    fun acquire(): Scope {
        if (!slots.tryAcquire()) throw SourceBusyException()
        return Scope { slots.release() }
    }

    fun <T> execute(action: () -> T): T = acquire().use { action() }

    class Scope internal constructor(private val retired: () -> Unit) : AutoCloseable {
        private var participants = 1
        private val ownerClosed = AtomicBoolean()

        /** A cancellation callback cannot resurrect a worker that has already retired. */
        @Synchronized fun retain(): AutoCloseable? {
            if (participants == 0) return null
            participants++
            val closed = AtomicBoolean()
            return AutoCloseable { if (closed.compareAndSet(false, true)) release() }
        }

        @Synchronized private fun release() {
            check(participants > 0)
            if (--participants == 0) retired()
        }

        override fun close() { if (ownerClosed.compareAndSet(false, true)) release() }
    }

    companion object { val shared = SourceWork() }
}
