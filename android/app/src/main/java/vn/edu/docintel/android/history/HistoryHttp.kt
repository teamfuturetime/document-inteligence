package vn.edu.docintel.android.history

import java.net.HttpURLConnection
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewHttp

/** GET-only surface; session lease, canonical endpoint, bounded JSON, no cache/redirect/retry. */
class HistoryHttp(endpoint: BackendEndpoint, client: SessionClient, lease: SessionClient.Lease,
    open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection }) {
    private val http = ReviewHttp(endpoint, client, lease, open)
    fun verify() = http.verify()
    fun read(target: HistoryTarget, cancellation: CallCancellation): ByteArray =
        http.exchange("GET", http.uri("/api/v1/documents/${target.documentId}/history"), byteArrayOf(), cancellation)
}
