package vn.edu.docintel.android.source

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class SourceEvidenceTest {
    private val p = sourceProduct()
    private val run get() = p.payload["run"] as Map<*, *>
    private val field get() = (run["fields"] as List<*>).first() as Map<*, *>
    private fun fields(items: List<*>) = SourceEvidence.fromProduct(p.copy(payload = p.payload + ("run" to (run + ("fields" to items)))))

    @Test fun mapsLabelsAndSharedSpansButDoesNotInventEvidenceForMissingPredictions() {
        val definitions = (p.payload["definitions"] as List<*>) + mapOf("field_id" to "currency", "label" to "Tiền tệ")
        val doc = p.copy(payload = p.payload + ("definitions" to definitions))
        val evidence = SourceEvidence.fromProduct(doc)
        assertEquals(listOf("s1"), evidence.fields.getValue("seller_name").spanIds)
        assertEquals("Đơn vị bán hàng", evidence.fields.getValue("seller_name").label)
        assertTrue(evidence.fields.getValue("currency").spanIds.isEmpty())
        val shared = doc.copy(payload = doc.payload + ("run" to (run + ("fields" to listOf(field, field + ("field_id" to "currency"))))))
        assertEquals(listOf("s1"), SourceEvidence.fromProduct(shared).fields.getValue("currency").spanIds)
    }
    @Test fun rejectsBrokenReferencesAndAmbiguousDefinitions() {
        for (item in listOf(field - "evidence_span_ids", field + ("evidence_span_ids" to listOf("missing")),
            field + ("evidence_span_ids" to listOf("s1", "s1")), field + ("field_id" to "not-defined"))) {
            assertThrows(IOException::class.java) { fields(listOf(item)) }
        }
        assertThrows(IOException::class.java) { fields(listOf(field, field)) }
        val definition = (p.payload["definitions"] as List<*>).first()
        assertThrows(IOException::class.java) { SourceEvidence.fromProduct(p.copy(payload = p.payload + ("definitions" to listOf(definition, definition)))) }
    }
    @Test fun indexesCannotBeMutatedAfterMapping() {
        val evidence = fields(listOf(field))
        assertThrows(UnsupportedOperationException::class.java) { (evidence.fields as MutableMap).clear() }
        assertThrows(UnsupportedOperationException::class.java) { (evidence.fields.getValue("seller_name").spanIds as MutableList).clear() }
    }
}
