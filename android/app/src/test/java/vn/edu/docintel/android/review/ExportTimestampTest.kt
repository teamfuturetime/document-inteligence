package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ExportTimestampTest {
    private val snapshot = reviewFixture(3, "confirmed")
    private fun artifact(time: Any?) = mapOf(
        "document_type" to "hoa_don", "schema_version" to "1.0.0", "document_id" to snapshot.target.documentId,
        "run_id" to snapshot.target.runId, "revision" to 3L, "review_status" to "confirmed",
        "data" to mapOf("seller_name" to "Machine", "total_amount" to 10L),
        "provenance" to mapOf("data_origin" to "synthetic", "prediction_source" to "model"), "exported_at" to time,
    )
    @Test fun acceptsExplicitOffsetsAndSubsecondPrecisionWithoutChangingBytes() {
        for (time in listOf("2026-12-21T00:00:00Z", "2026-12-21T07:00:00.123456+07:00", "2024-02-29T23:59:59-05:30", "1500-03-01T00:00:00Z")) {
            ReviewExports.verify(artifact(time), snapshot)
        }
    }
    @Test fun rejectsBlankImpossibleOrTimezoneFreeTimestamps() {
        for (time in listOf(null, 123L, "", "yesterday", "2026-12-21T00:00:00", "2026-02-29T00:00:00Z",
            "2026-12-21T24:00:00Z", "2026-12-21T00:00:00+25:00", "2026-12-21T00:00:00Zextra", "1500-02-29T00:00:00Z")) {
            assertThrows(IOException::class.java) { ReviewExports.verify(artifact(time), snapshot) }
        }
    }
}
