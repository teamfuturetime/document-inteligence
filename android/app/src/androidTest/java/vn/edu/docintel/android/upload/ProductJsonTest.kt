package vn.edu.docintel.android.upload

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ProductJsonTest {
    private fun document(value: String = "null", review: String = "null"): String = """{
        "document_id":"${"a".repeat(32)}","latest_run_id":"${"b".repeat(32)}",
        "document_type":"hoa_don","data_origin":"synthetic","input_sha256":"${"c".repeat(64)}",
        "status":"succeeded","is_latest_run":true,"definitions":[{"field_id":"total_amount"}],
        "run":{"run_id":"${"b".repeat(32)}","status":"succeeded","fields":[
          {"field_id":"total_amount","normalized_value":$value,"observation":"found"}]},"review":$review} """

    @Test fun nullZeroAndReviewedDeletionStayDistinct() {
        assertEquals(DocumentValue.Missing, ProductJson.decode(document().toByteArray()).machineFields.single().value)
        val review = """{"revision":2,"fields":{"total_amount":{"is_reviewed":true,"reviewed_value":null}}}"""
        val result = ProductJson.decode(document("0", review).toByteArray())
        assertEquals(DocumentValue.Integer(0), result.machineFields.single().value)
        assertNotNull(result.review); assertTrue(result.terminal)
        assertFalse(result.toString().contains("reviewed_value"))
    }

    @Test fun rejectsBooleanValuesDuplicateKeysAndMismatchedRun() {
        for (invalid in listOf(document("true"), document().replace("\"status\":\"succeeded\",\"is_latest_run\"", "\"status\":\"failed\",\"is_latest_run\""),
            document().replace("\"data_origin\":\"synthetic\"", "\"data_origin\":\"synthetic\",\"data_origin\":\"sample\""))) {
            assertThrows(IOException::class.java) { ProductJson.decode(invalid.toByteArray()) }
        }
    }
}
