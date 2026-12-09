package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.upload.*

class ReviewMappingTest {
    private fun product(decision: Map<String, Any?> = mapOf("is_reviewed" to true, "reviewed_value" to null)): ProductDocument {
        val keys = listOf("invoice_number", "invoice_date", "seller_name", "total_amount", "currency")
        val definitions = keys.map { mapOf("field_id" to it, "label" to it, "value_type" to if (it == "total_amount") "integer" else "text", "required" to true) }
        val effective = keys.associateWith { if (it == "total_amount") 0L else null }
        val fields = keys.map { MachineField(it, DocumentValue.Text("machine"), "found") }
        val review = mapOf("revision" to 2L, "review_status" to "draft", "saved_at" to "2026-12-05T00:00:00Z", "fields" to mapOf("seller_name" to decision), "effective_data" to effective, "validation_issues" to emptyList<Any>())
        val run = mapOf("fields" to keys.map { mapOf("field_id" to it, "confidence" to mapOf("score" to 0.6, "method" to "heuristic")) })
        return ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64), "succeeded", fields, review, mapOf("definitions" to definitions, "run" to run))
    }
    @Test fun keepsMachineDeletionAbsentAndEffectiveZeroIndependent() {
        val value = ReviewMapping.fromProduct(product())
        assertEquals(DocumentValue.Text("machine"), value.machine["seller_name"])
        assertEquals(ReviewDecision(true, DocumentValue.Missing), value.decisions["seller_name"])
        assertNull(value.decisions["invoice_number"])
        assertEquals(DocumentValue.Integer(0), value.effective["total_amount"])
        assertEquals("heuristic", value.confidence.getValue("seller_name").method)
    }
    @Test fun emptyReviewedStringDoesNotBecomeNull() {
        assertEquals(DocumentValue.Text(""), ReviewMapping.fromProduct(product(mapOf("is_reviewed" to true, "reviewed_value" to ""))).decisions.getValue("seller_name").value)
    }
    @Test fun missingDecisionPropertyOrWrongFlagCannotMasqueradeAsDeletion() {
        for (decision in listOf(mapOf("is_reviewed" to true), mapOf("is_reviewed" to false, "reviewed_value" to "illegal"), mapOf("is_reviewed" to "true", "reviewed_value" to null))) {
            assertThrows(IOException::class.java) { ReviewMapping.fromProduct(product(decision)) }
        }
    }
    @Test fun refusesUnpersistedIncompleteOrInvalidRevision() {
        val p = product()
        assertThrows(IOException::class.java) { ReviewMapping.fromProduct(p.copy(review = null)) }
        assertThrows(IOException::class.java) { ReviewMapping.fromProduct(p.copy(status = "running")) }
        assertThrows(IOException::class.java) { ReviewMapping.fromProduct(p.copy(review = p.review!! + ("revision" to 0L))) }
        assertThrows(IOException::class.java) { ReviewMapping.fromProduct(p.copy(machineFields = p.machineFields.drop(1))) }
    }
}
