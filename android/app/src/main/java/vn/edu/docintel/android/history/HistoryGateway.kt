package vn.edu.docintel.android.history

import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewIo

interface HistoryGateway {
    fun verify()
    suspend fun read(target: HistoryTarget): HistorySnapshot
}

/** Fetch/parse stay off main in the shared bounded pool; raw bytes are always wiped. */
class HistoryRepository(private val verifyOwner: () -> Unit,
    private val fetch: (HistoryTarget, CallCancellation) -> ByteArray,
    private val decode: (ByteArray, HistoryTarget) -> HistorySnapshot = HistoryJson::decode) : HistoryGateway {
    override fun verify() = verifyOwner()
    override suspend fun read(target: HistoryTarget): HistorySnapshot {
        verify()
        val cancellation = CallCancellation()
        return ReviewIo.run(cancel = cancellation::cancel) {
            var raw: ByteArray? = null
            try {
                cancellation.check(); verify()
                raw = fetch(target, cancellation)
                cancellation.check(); verify()
                val result = decode(raw, target)
                cancellation.check(); verify(); historyCheck(result.target == target)
                result
            } finally { raw?.fill(0) }
        }
    }
}

fun androidHistoryGateway(endpoint: BackendEndpoint, client: SessionClient): HistoryGateway {
    val http = HistoryHttp(endpoint, client, client.lease())
    return HistoryRepository(http::verify, http::read)
}
