package vn.edu.docintel.android.history

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HistoryRepositoryTest {
    @Test fun fetchAndParseAreOffCallerAndRawBytesAreWipedAfterPublishingMetadata(): Unit = runBlocking {
        val caller = Thread.currentThread(); val bytes = byteArrayOf(1, 2); var verifies = 0
        val repo = HistoryRepository({ verifies++ }, { target, _ ->
            assertEquals(historyTarget, target); assertNotSame(caller, Thread.currentThread()); bytes
        }, { raw, target -> assertNotSame(caller, Thread.currentThread()); assertArrayEquals(byteArrayOf(1, 2), raw); historySnapshot(target) })
        assertEquals(historyTarget, repo.read(historyTarget).target)
        assertTrue(verifies >= 4); assertArrayEquals(ByteArray(2), bytes)
    }
    @Test fun parseFailureAndWrongTargetCannotPublishOrKeepEncodedBytes(): Unit = runBlocking {
        for (wrong in listOf(false, true)) {
            val bytes = byteArrayOf(8)
            val repo = HistoryRepository({}, { _, _ -> bytes }, { _, _ ->
                if (!wrong) throw IOException("Controlled parse failure")
                historySnapshot(historyTarget.copy(documentId = "d".repeat(32)))
            })
            try { repo.read(historyTarget); fail("Invalid history published") } catch (_: IOException) { }
            assertArrayEquals(byteArrayOf(0), bytes)
        }
    }
    @Test fun aSessionChangeDuringFetchRejectsItsResultBeforeDecodingAndStillWipesBytes(): Unit = runBlocking {
        var current = true; val bytes = byteArrayOf(7)
        val repo = HistoryRepository({ if (!current) throw IOException("Controlled stale owner") },
            { _, _ -> current = false; bytes }, { _, _ -> fail("Stale data decoded"); historySnapshot() })
        try { repo.read(historyTarget); fail("Stale data published") } catch (_: IOException) { }
        assertArrayEquals(byteArrayOf(0), bytes)
    }
}
