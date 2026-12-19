package vn.edu.docintel.android.documents

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductDocument

internal fun libraryDetail(row: LibrarySummary = LibrarySummary.fromWire(summaryWire())) = ProductDocument(
    row.documentId, row.runId, row.documentType, row.dataOrigin, row.inputSha256, row.status, emptyList(), null, emptyMap(),
)

class LibraryRepositoryTest {
    @Test fun fetchAndParseRunOffCallerThreadAndWipeTheirWireBytes(): Unit = runBlocking {
        val caller = Thread.currentThread(); val bytes = byteArrayOf(1, 2, 3); var checks = 0
        val row = LibrarySummary.fromWire(summaryWire())
        val repo = LibraryRepository({ checks++ }, { _, _ -> assertNotSame(caller, Thread.currentThread()); bytes },
            { _, _ -> throw AssertionError("No detail call") },
            { raw, request -> assertArrayEquals(byteArrayOf(1, 2, 3), raw); LibraryPage(request, 1, listOf(row)) })
        assertEquals(row, repo.page(PageRequest()).items.single())
        assertTrue(checks >= 3); assertArrayEquals(ByteArray(3), bytes)
    }
    @Test fun detailMayAdvanceItsRunButCannotChangeDocumentOrInputIdentity(): Unit = runBlocking {
        val row = LibrarySummary.fromWire(summaryWire())
        var value = libraryDetail(row).copy(runId = "f".repeat(32))
        val bytes = byteArrayOf(1)
        val repo = LibraryRepository({}, { _, _ -> throw AssertionError("No page call") }, { id, _ ->
            assertEquals(row.documentId, id); bytes[0] = 1; bytes
        }, decodeDocument = { value })
        assertEquals("f".repeat(32), repo.document(row).runId)
        for (invalid in listOf(value.copy(documentId = "e".repeat(32)), value.copy(sha256 = "0".repeat(64)),
            value.copy(documentType = "don_de_nghi"), value.copy(status = "confirmed"))) {
            value = invalid
            try { repo.document(row); fail("Invalid detail identity") } catch (_: IOException) { }
            assertArrayEquals(byteArrayOf(0), bytes)
        }
    }
    @Test fun decoderFailureStillWipesBytes(): Unit = runBlocking {
        val bytes = byteArrayOf(7)
        val repo = LibraryRepository({}, { _, _ -> bytes }, { _, _ -> bytes },
            decodePage = { _, _ -> throw IOException("Controlled parser rejection") })
        try { repo.page(PageRequest()); fail("Expected parse rejection") } catch (_: IOException) { }
        assertArrayEquals(byteArrayOf(0), bytes)
    }
}
