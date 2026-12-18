package vn.edu.docintel.android.source

import java.io.IOException
import java.util.concurrent.Semaphore

class SourceBusyException : IOException("Source reader capacity is occupied")

/** No waiting queue: a slot belongs to actual IO/decode work until its finally block runs. */
class SourceWork(private val capacity: Int = 2) {
    init { require(capacity in 1..2) }
    private val slots = Semaphore(capacity)

    fun <T> execute(action: () -> T): T {
        if (!slots.tryAcquire()) throw SourceBusyException()
        return try { action() } finally { slots.release() }
    }

    companion object { val shared = SourceWork() }
}
