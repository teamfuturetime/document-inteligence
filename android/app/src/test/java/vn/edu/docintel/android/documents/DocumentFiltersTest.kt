package vn.edu.docintel.android.documents

import org.junit.Assert.*
import org.junit.Test

class DocumentFiltersTest {
    @Test fun allAndCombinedSelectionsUseOnlyTheExistingBackendParameters() {
        assertFalse(DocumentFilters().active)
        assertEquals(DocumentFilters(), DocumentFilters.fromWire("", null))
        val combined = DocumentFilters.fromWire("hoa_don", "succeeded")
        assertTrue(combined.active)
        assertEquals(listOf("document_type" to "hoa_don", "status" to "succeeded"), combined.parameters)
        assertTrue(combined.matches(LibrarySummary.fromWire(summaryWire())))
        assertFalse(combined.matches(LibrarySummary.fromWire(summaryWire() + ("status" to "queued"))))
        for (status in LibraryStatus.entries) assertEquals(status, DocumentFilters.fromWire(null, status.wire).status)
    }
    @Test fun unknownWhitespaceAndQueryInjectionCannotBecomeFilterValues() {
        for (value in listOf("confirmed", " ", "queued&offset=90", "../private")) {
            assertThrows(IllegalArgumentException::class.java) { DocumentFilters.fromWire(null, value) }
            assertThrows(IllegalArgumentException::class.java) { DocumentFilters.fromWire(value, null) }
        }
    }
}
