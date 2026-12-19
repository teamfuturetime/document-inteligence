package vn.edu.docintel.android.reprocess

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReprocessRepositoryTest {
    private val target = ReprocessTarget.fromDocument(reprocessDocument())
    @Test fun preparationReadsAdmissionThenLatestOffMainAndDiscardsWireBytes(): Unit = runBlocking {
        val caller = Thread.currentThread(); val order = mutableListOf<String>(); val raw = byteArrayOf(1, 2)
        val repo = ReprocessRepository({}, { assertNotSame(caller, Thread.currentThread()); order.add("probe"); reprocessReady() },
            { _, _ -> order.add("latest"); raw }, { _, _ -> fail("Prepare sent POST"); raw },
            { assertNotSame(caller, Thread.currentThread()); order.add("parse"); reprocessDocument() })
        assertEquals(target.runId, repo.prepare(target).runId)
        assertEquals(listOf("probe", "latest", "parse"), order); assertArrayEquals(ByteArray(2), raw)
    }
    @Test fun submissionRechecksAdmissionAndAChangedProviderNeverSendsPost(): Unit = runBlocking {
        var sends = 0
        val repo = ReprocessRepository({}, { reprocessReady().copy(ready = false) }, { _, _ -> byteArrayOf() },
            { _, _ -> sends++; byteArrayOf() }, { reprocessDocument(run = "d".repeat(32), status = "queued") })
        try { repo.submit(ReprocessTicket.fromLatest(reprocessDocument())); fail("Unready POST allowed") } catch (_: ReprocessNotReadyException) { }
        assertEquals(0, sends)
    }
    @Test fun recoveryGetNeedsNoProviderAndAcceptedResponseMustAdvanceTheRun(): Unit = runBlocking {
        val raw = byteArrayOf(1)
        val recovery = ReprocessRepository({}, { fail("Recovery probed provider"); reprocessReady() }, { _, _ -> raw },
            { _, _ -> fail("Recovery sent POST"); raw }, { reprocessDocument() })
        assertEquals(target.runId, recovery.latest(target).runId); assertArrayEquals(byteArrayOf(0), raw)
        val badAck = byteArrayOf(2)
        val submit = ReprocessRepository({}, { reprocessReady() }, { _, _ -> byteArrayOf() }, { _, _ -> badAck }, { reprocessDocument() })
        try { submit.submit(ReprocessTicket.fromLatest(reprocessDocument())); fail("Same run accepted") } catch (_: IOException) { }
        assertArrayEquals(byteArrayOf(0), badAck)
    }
    @Test fun parserAndIdentityFailuresAlwaysEraseEncodedResponses(): Unit = runBlocking {
        for (value in listOf(null, reprocessDocument(id = "d".repeat(32)))) {
            val raw = byteArrayOf(3)
            val repo = ReprocessRepository({}, { reprocessReady() }, { _, _ -> raw }, { _, _ -> raw },
                { value ?: throw IOException("Controlled parser rejection") })
            try { repo.latest(target); fail("Invalid result published") } catch (_: IOException) { }
            assertArrayEquals(byteArrayOf(0), raw)
        }
    }
}
