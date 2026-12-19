package vn.edu.docintel.android.documents

import java.net.HttpURLConnection
import java.net.URL
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test

class FilteredLibraryHttpTest {
    @Test fun everyStatusAndCombinedTypeAreSentToTheServerWithoutChangingGetSemantics() {
        val client = libraryClient(); val seen = mutableListOf<String>()
        val http = LibraryHttp(libraryEndpoint, client, client.lease()) { uri ->
            seen.add(uri.rawQuery)
            LibraryConnection().also { connection -> assertEquals("127.0.0.1", uri.host); assertNull(uri.rawFragment) }
        }
        for (status in LibraryStatus.entries) {
            val request = PageRequest(10, 20, DocumentFilters(LibraryDocumentType.APPLICATION, status))
            http.page(request, CallCancellation())
            assertEquals("limit=10&offset=20&document_type=don_de_nghi&status=${status.wire}", seen.last())
        }
        assertEquals(5, seen.size)
    }
    @Test fun aLateUnauthorizedFilteredResponseCannotInvalidateANewerLogin() {
        val client = libraryClient(); val old = client.lease()
        var closed = false
        val connection = object : HttpURLConnection(URL("http://127.0.0.1:8000")) {
            override fun connect() { }
            override fun usingProxy() = false
            override fun disconnect() { closed = true }
            override fun getResponseCode(): Int {
                client.login("next", "synthetic-test-password".toCharArray(), CallCancellation())
                return 401
            }
        }
        val http = LibraryHttp(libraryEndpoint, client, old) { connection }
        assertThrows(SessionClient.StaleSessionException::class.java) {
            http.page(PageRequest(filters = DocumentFilters(status = LibraryStatus.QUEUED)), CallCancellation())
        }
        assertNotNull(client.ownerId()); client.verify(client.lease(), 0); assertTrue(closed)
    }
}
