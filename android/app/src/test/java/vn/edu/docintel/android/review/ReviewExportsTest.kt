package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ReviewExportsTest {
    private val snapshot = reviewFixture(3, "confirmed")
    private fun artifact(): Map<String, Any?> = mapOf(
        "document_type" to snapshot.target.documentType, "schema_version" to "1.0.0", "document_id" to snapshot.target.documentId,
        "run_id" to snapshot.target.runId, "revision" to 3L, "review_status" to "confirmed",
        "data" to mapOf("seller_name" to "Machine", "total_amount" to 10L),
        "provenance" to mapOf("data_origin" to "synthetic", "prediction_source" to "model"), "exported_at" to "2026-12-05T00:00:00Z",
    )
    @Test fun acceptsExactPersistedReceipt() { ReviewExports.verify(artifact(), snapshot) }
    @Test fun rejectsWrongDocumentRunRevisionOrUnconfirmedData() {
        for ((key, value) in listOf("document_id" to "d".repeat(32), "run_id" to "e".repeat(32), "revision" to 2L, "review_status" to "draft", "schema_version" to "future")) {
            assertThrows(IOException::class.java) { ReviewExports.verify(artifact() + (key to value), snapshot) }
        }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact(), snapshot.copy(status = "draft")) }
    }
    @Test fun rejectsReconstructedDraftDifferentDataAndCrossOriginReceipt() {
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact() + ("data" to mapOf("seller_name" to "Unsaved", "total_amount" to 10L)), snapshot) }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact() + ("provenance" to mapOf("data_origin" to "sample", "prediction_source" to "model")), snapshot) }
        assertThrows(IOException::class.java) { ReviewExports.verify(artifact() - "revision", snapshot) }
    }
}
