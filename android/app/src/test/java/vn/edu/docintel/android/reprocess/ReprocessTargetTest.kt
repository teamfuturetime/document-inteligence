package vn.edu.docintel.android.reprocess

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.ProductDocument

internal fun reprocessDocument(id: String = "a".repeat(32), run: String = "b".repeat(32), status: String = "succeeded") =
    ProductDocument(id, run, "hoa_don", "synthetic", "c".repeat(64), status, emptyList(), null,
        mapOf("is_latest_run" to true, "latest_run_id" to run))
class ReprocessTargetTest {
    @Test fun ticketContainsExactlyTheLatestExpectedRunAndNoUploadIdempotencyIdentity() {
        val document = reprocessDocument(); val ticket = ReprocessTicket.fromLatest(document)
        assertEquals("{\"expected_run_id\":\"${document.runId}\"}", ticket.body().toString(Charsets.UTF_8))
        assertFalse(ticket.toString().contains(document.runId)); assertFalse(ticket.target.toString().contains(document.documentId))
        for (invalid in listOf(document.copy(status = "queued"), document.copy(payload = emptyMap()),
            document.copy(payload = mapOf("is_latest_run" to false, "latest_run_id" to document.runId)))) {
            assertThrows(IllegalArgumentException::class.java) { ReprocessTicket.fromLatest(invalid) }
        }
    }
    @Test fun resultsMayAdvanceRunsButNeverChangeDocumentInputTypeOrOrigin() {
        val original = reprocessDocument(); val target = ReprocessTarget.fromDocument(original)
        target.verifyIdentity(reprocessDocument(run = "d".repeat(32), status = "queued"))
        for (invalid in listOf(original.copy(documentId = "d".repeat(32)), original.copy(sha256 = "e".repeat(64)),
            original.copy(documentType = "don_de_nghi"), original.copy(dataOrigin = "sample"), original.copy(runId = "../runs"))) {
            assertThrows(IOException::class.java) { target.verifyIdentity(invalid) }
        }
        assertThrows(IllegalArgumentException::class.java) { target.copy(documentId = "../private") }
    }
}
