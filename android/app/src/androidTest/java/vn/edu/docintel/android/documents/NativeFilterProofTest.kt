package vn.edu.docintel.android.documents

import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.session.SessionJson

/** Android TCP and real auth/SQLite; explicitly seeded statuses and reviews, no OCR. */
class NativeFilterProofTest {
    private val endpoint = BackendEndpoint(libraryProofBase, "http://localhost:5173", true)
    private fun client() = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
    @Test fun globalCombinedQueryFindsTheOnlySuccessBeyondTheUnfilteredFirstPage(): Unit = runBlocking {
        val client = client()
        try {
            client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            val before = libraryProofStats()
            val gateway = androidLibraryGateway(endpoint, client)
            val first = gateway.page(PageRequest())
            assertFalse(first.items.any { it.documentId == "a".repeat(32) })
            val filters = DocumentFilters(LibraryDocumentType.INVOICE, LibraryStatus.SUCCEEDED)
            val found = gateway.page(PageRequest(filters = filters))
            assertEquals(1, found.total); assertEquals("a".repeat(32), found.items.single().documentId)
            assertEquals(0, found.request.offset); assertNull(found.next)
            val empty = gateway.page(PageRequest(filters = filters.copy(type = LibraryDocumentType.APPLICATION)))
            assertEquals(0, empty.total); assertTrue(empty.items.isEmpty()); assertNull(empty.next)
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { client.logout(CallCancellation()) }
    }
    @Test fun everyStatusAndBothTypesUseServerTotalsWithoutAnyDocumentWrite(): Unit = runBlocking {
        val client = client()
        try {
            client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            val before = libraryProofStats(); val gateway = androidLibraryGateway(endpoint, client)
            val totals = mapOf(LibraryStatus.QUEUED to 3, LibraryStatus.RUNNING to 3,
                LibraryStatus.SUCCEEDED to 1, LibraryStatus.FAILED to 2, LibraryStatus.UNAVAILABLE to 2)
            for ((status, total) in totals) {
                val page = gateway.page(PageRequest(filters = DocumentFilters(status = status)))
                assertEquals(total, page.total); assertTrue(page.items.all { it.status == status.wire })
            }
            for ((type, total) in listOf(LibraryDocumentType.INVOICE to 6, LibraryDocumentType.APPLICATION to 5)) {
                val page = gateway.page(PageRequest(filters = DocumentFilters(type = type)))
                assertEquals(total, page.total); assertTrue(page.items.all { it.documentType == type.wire })
            }
            assertEquals(before.toString(), libraryProofStats().toString())
        } finally { client.logout(CallCancellation()) }
    }
}
