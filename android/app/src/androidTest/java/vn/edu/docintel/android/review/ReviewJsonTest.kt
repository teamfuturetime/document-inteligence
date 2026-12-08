package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.DocumentValue

class ReviewJsonTest {
    private val expected = ReviewSnapshot(ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"), 2, "confirmed", emptyList(), emptyMap(), emptyMap(),
        mapOf("total_amount" to DocumentValue.Integer(0)), emptyList())
    private val json = """{"document_type":"hoa_don","schema_version":"1.0.0","document_id":"${"a".repeat(32)}","run_id":"${"b".repeat(32)}","revision":2,"data":{"total_amount":0},"review_status":"confirmed","provenance":{"data_origin":"synthetic","prediction_source":"model"},"exported_at":"2026-12-05T00:00:00Z"}"""
    @Test fun parsesIntegerZeroWithoutCoercingNullOrString() {
        ReviewJson.export(json.toByteArray(), expected)
        for (value in listOf("null", "\"0\"", "0.0")) assertThrows(IOException::class.java) {
            ReviewJson.export(json.replace("\"total_amount\":0", "\"total_amount\":$value").toByteArray(), expected)
        }
    }
    @Test fun rejectsDuplicateKeysMalformedUtf8TrailingJsonAndTruncation() {
        for (bytes in listOf(json.replace("\"revision\":2", "\"revision\":2,\"revision\":2").toByteArray(),
            (json + "{}").toByteArray(), json.dropLast(2).toByteArray(), byteArrayOf(0xc3.toByte(), 0x28))) {
            assertThrows(IOException::class.java) { ReviewJson.export(bytes, expected) }
        }
    }
    @Test fun rejectsOversizeAndExcessivelyNestedResponses() {
        assertThrows(IOException::class.java) { ReviewJson.export(ByteArray(ReviewJson.MAX_RESPONSE_BYTES + 1), expected) }
        val nested = "{\"data\":" + "[".repeat(60) + "0" + "]".repeat(60) + "}"
        assertThrows(IOException::class.java) { ReviewJson.export(nested.toByteArray(), expected) }
    }
}
