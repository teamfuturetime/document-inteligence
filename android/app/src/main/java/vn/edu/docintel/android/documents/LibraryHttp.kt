package vn.edu.docintel.android.documents

import java.net.HttpURLConnection
import java.net.URI
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewHttp

/** Read-only library surface reuses the reviewed JSON transport and the current session lease. */
class LibraryHttp(
    endpoint: BackendEndpoint, client: SessionClient, lease: SessionClient.Lease,
    open: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection },
) {
    private val http = ReviewHttp(endpoint, client, lease, open)
    fun verify() = http.verify()
    fun page(request: PageRequest, cancellation: CallCancellation): ByteArray {
        val uri = URI.create(http.uri("/api/v1/documents").toASCIIString() + "?" + request.query)
        return http.exchange("GET", uri, byteArrayOf(), cancellation)
    }
    fun document(id: String, cancellation: CallCancellation): ByteArray {
        require(hexId.matches(id))
        return http.exchange("GET", http.uri("/api/v1/documents/$id"), byteArrayOf(), cancellation)
    }
}
