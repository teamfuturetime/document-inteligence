package vn.edu.docintel.android.documents

import org.junit.Assert.*
import org.junit.Test

class FilteredPageRequestTest {
    @Test fun filtersAreSentInEveryPageQueryAndChangingSelectionStartsAtZero() {
        val filters = DocumentFilters(LibraryDocumentType.INVOICE, LibraryStatus.SUCCEEDED)
        val first = PageRequest(filters = filters)
        assertEquals("limit=10&offset=0&document_type=hoa_don&status=succeeded", first.query)
        val next = first.next(11)!!
        assertEquals(filters, next.filters)
        assertEquals("limit=10&offset=10&document_type=hoa_don&status=succeeded", next.query)
        assertEquals(first, next.previous())
        assertEquals(PageRequest(), next.withFilters(DocumentFilters()))
    }
    @Test fun allExistingStatusesHaveCanonicalQueryValuesAndNoEmptyParameters() {
        assertEquals("limit=10&offset=0", PageRequest().query)
        for (status in LibraryStatus.entries) {
            val request = PageRequest(filters = DocumentFilters(status = status))
            assertEquals("limit=10&offset=0&status=${status.wire}", request.query)
            assertFalse(request.query.contains("document_type="))
        }
        assertEquals("limit=10&offset=0&document_type=don_de_nghi", PageRequest(filters = DocumentFilters(LibraryDocumentType.APPLICATION)).query)
    }
}
