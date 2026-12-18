package vn.edu.docintel.android.reprocess

import java.net.HttpURLConnection
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewHttp

/** A fixed JSON CAS POST202 and latest GET200. No upload bytes/key or automatic retries. */
class ReprocessHttp(endpoint: BackendEndpoint, client: SessionClient, lease: SessionClient.Lease,
    open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection }) {
    private val http = ReviewHttp(endpoint, client, lease, open)
    fun verify() = http.verify()
    fun latest(target: ReprocessTarget, cancellation: CallCancellation): ByteArray =
        http.exchange("GET", http.uri("/api/v1/documents/${target.documentId}"), byteArrayOf(), cancellation)
    fun submit(ticket: ReprocessTicket, cancellation: CallCancellation): ByteArray {
        val body = ticket.body()
        return try {
            http.exchange("POST", http.uri("/api/v1/documents/${ticket.target.documentId}/runs"), body, cancellation, expectedStatus = 202)
        } finally { body.fill(0) }
    }
}
