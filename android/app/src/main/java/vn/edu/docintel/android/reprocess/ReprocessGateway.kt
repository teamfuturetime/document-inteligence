package vn.edu.docintel.android.reprocess

import java.io.IOException
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewIo
import vn.edu.docintel.android.session.BackendProbe
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.upload.ProductDocument
import vn.edu.docintel.android.upload.ProductJson

interface ReprocessGateway {
    fun verify()
    suspend fun prepare(target: ReprocessTarget): ProductDocument
    suspend fun submit(ticket: ReprocessTicket): ProductDocument
    suspend fun latest(target: ReprocessTarget): ProductDocument
}

/** Public admission and authenticated reads/write run in bounded IO with current-lease checks. */
class ReprocessRepository(private val verifyOwner: () -> Unit,
    private val probe: (CallCancellation) -> BackendStatus,
    private val fetch: (ReprocessTarget, CallCancellation) -> ByteArray,
    private val send: (ReprocessTicket, CallCancellation) -> ByteArray,
    private val decode: (ByteArray) -> ProductDocument = ProductJson::decode) : ReprocessGateway {
    override fun verify() = verifyOwner()
    private suspend fun call(action: (CallCancellation) -> ProductDocument): ProductDocument {
        verify()
        val cancel = CallCancellation()
        return ReviewIo.run(cancel = cancel::cancel) {
            cancel.check(); verify()
            action(cancel).also { cancel.check(); verify() }
        }
    }
    private fun document(target: ReprocessTarget, raw: ByteArray): ProductDocument = try {
        decode(raw).also { target.verifyIdentity(it) }
    } finally { raw.fill(0) }
    private fun admission(target: ReprocessTarget, cancel: CallCancellation) {
        ReprocessAdmission.requireReady(probe(cancel), target.type, target.provider)
        cancel.check(); verify()
    }
    override suspend fun prepare(target: ReprocessTarget): ProductDocument = call {
        admission(target, it)
        document(target, fetch(target, it))
    }
    override suspend fun submit(ticket: ReprocessTicket): ProductDocument = call {
        ticket.requireConsent()
        admission(ticket.target, it)
        document(ticket.target, send(ticket, it)).also { value ->
            if (value.runId == ticket.target.runId) throw IOException("Accepted response did not advance the run")
        }
    }
    /** Recovery must remain usable while OCR/readiness is unavailable; GET never replays POST. */
    override suspend fun latest(target: ReprocessTarget): ProductDocument = call { document(target, fetch(target, it)) }
}

fun androidReprocessGateway(endpoint: BackendEndpoint, client: SessionClient): ReprocessGateway {
    val http = ReprocessHttp(endpoint, client, client.lease())
    val probe = BackendProbe(HttpUrlConnectionTransport(endpoint))
    return ReprocessRepository(http::verify, probe::read, http::latest, http::submit)
}
