package vn.edu.docintel.android.history

import java.io.IOException
import java.net.URI
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.LibraryConnection
import vn.edu.docintel.android.documents.libraryClient
import vn.edu.docintel.android.documents.libraryEndpoint

class HistoryHttpTest {
    @Test fun canonicalHistoryReadUsesCurrentCookieAndNeverCarriesAWriteBodyOrCsrfHeaders() {
        val client = libraryClient(); var destination: URI? = null; val connection = LibraryConnection()
        val http = HistoryHttp(libraryEndpoint, client, client.lease()) { destination = it; connection }
        http.read(historyTarget, CallCancellation())
        assertEquals("/api/v1/documents/${historyTarget.documentId}/history", destination!!.path)
        assertNull(destination!!.query); assertEquals("GET", connection.requestMethod)
        assertFalse(connection.doOutput); assertFalse(connection.useCaches); assertFalse(connection.instanceFollowRedirects)
        assertNull(connection.getRequestProperty("Origin")); assertNull(connection.getRequestProperty("X-CSRF-Token"))
        assertTrue(connection.getRequestProperty("Cookie").contains("docintel_session=synthetic")); assertTrue(connection.closed)
    }
    @Test fun canceledOrStaleReadsDoNotOpenConnectionsAndCurrent401RevokesTheSession() {
        val client = libraryClient()
        val current = HistoryHttp(libraryEndpoint, client, client.lease()) { LibraryConnection(401) }
        assertThrows(SessionClient.StatusException::class.java) { current.read(historyTarget, CallCancellation()) }
        assertNull(client.ownerId())
        val next = libraryClient(); val blocked = HistoryHttp(libraryEndpoint, next, next.lease()) { fail("Forbidden open"); LibraryConnection() }
        assertThrows(IOException::class.java) { blocked.read(historyTarget, CallCancellation().apply { cancel() }) }
        next.forget()
        assertThrows(SessionClient.StaleSessionException::class.java) { blocked.read(historyTarget, CallCancellation()) }
    }
}
