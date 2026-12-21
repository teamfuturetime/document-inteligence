package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ExportEnvelopeTest {
    private val snapshot = reviewFixture(3, "confirmed")
    private fun envelope(base: ReviewSnapshot = snapshot) = mapOf<String, Any?>(
        "document_type" to base.target.documentType, "schema_version" to ExportSchema.forSnapshot(base).wire,
        "document_id" to base.target.documentId, "run_id" to base.target.runId, "revision" to base.revision,
        "data" to emptyMap<String, Any?>(), "review_status" to "confirmed", "provenance" to emptyMap<String, Any?>(),
        "exported_at" to "2026-12-21T00:00:00Z",
    )
    @Test fun requiresEveryEnvelopeKeyAndRejectsUnknownKeys() {
        val valid = envelope()
        assertEquals(ExportSchema.V1, ExportEnvelope.verify(valid, snapshot))
        for (key in valid.keys) assertThrows(IOException::class.java) { ExportEnvelope.verify(valid - key, snapshot) }
        assertThrows(IOException::class.java) { ExportEnvelope.verify(valid + ("owner" to "other"), snapshot) }
    }
    @Test fun rejectsCrossDocumentRunRevisionStatusAndWrongWireTypes() {
        for ((key, value) in listOf("document_type" to "don_de_nghi", "document_id" to "f".repeat(32),
            "run_id" to "f".repeat(32), "revision" to 4L, "revision" to 3.0, "revision" to "3", "review_status" to "draft")) {
            assertThrows(IOException::class.java) { ExportEnvelope.verify(envelope() + (key to value), snapshot) }
        }
    }
    @Test fun versionMustMatchPersistedShapeNotProvider() {
        val v2 = invoiceRevisionFixture(status = "confirmed")
        assertEquals(ExportSchema.INVOICE_V2, ExportEnvelope.verify(envelope(v2), v2))
        for (version in listOf("1.0.0", "future", null, 2L)) {
            assertThrows(IOException::class.java) { ExportEnvelope.verify(envelope(v2) + ("schema_version" to version), v2) }
        }
        assertThrows(IOException::class.java) { ExportEnvelope.verify(envelope() + ("schema_version" to "2.0.0"), snapshot) }
    }
    @Test fun unconfirmedInvalidAndHistoricalSnapshotsCannotAuthorizeExport() {
        for (base in listOf(snapshot.copy(status = "draft"), snapshot.copy(validation = listOf(ReviewValidation("total_amount", "required", "Required"))),
            snapshot.copy(historical = true))) {
            assertThrows(IOException::class.java) { ExportEnvelope.verify(envelope(), base) }
        }
    }
}
