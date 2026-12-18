package vn.edu.docintel.android.documents

import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.SessionClient
import vn.edu.docintel.android.review.ReviewIo
import vn.edu.docintel.android.upload.ProductDocument
import vn.edu.docintel.android.upload.ProductJson

interface LibraryGateway {
    fun verify()
    suspend fun page(request: PageRequest): LibraryPage
    suspend fun document(summary: LibrarySummary): ProductDocument
}

/** Fetch and parse both run away from main. Encoded bytes are wiped on every completion path. */
class LibraryRepository(
    private val verifyOwner: () -> Unit,
    private val fetchPage: (PageRequest, CallCancellation) -> ByteArray,
    private val fetchDocument: (String, CallCancellation) -> ByteArray,
    private val decodePage: (ByteArray, PageRequest) -> LibraryPage = LibraryJson::page,
    private val decodeDocument: (ByteArray) -> ProductDocument = ProductJson::decode,
) : LibraryGateway {
    override fun verify() = verifyOwner()
    private suspend fun <T> read(fetch: (CallCancellation) -> ByteArray, decode: (ByteArray) -> T): T {
        verify()
        val cancellation = CallCancellation()
        return ReviewIo.run(cancel = cancellation::cancel) {
            var raw: ByteArray? = null
            try {
                cancellation.check(); verify()
                raw = fetch(cancellation)
                cancellation.check(); verify()
                val value = decode(raw)
                cancellation.check(); verify()
                value
            } finally { raw?.fill(0) }
        }
    }

    override suspend fun page(request: PageRequest): LibraryPage = read({ fetchPage(request, it) }) {
        decodePage(it, request).also { page -> libraryCheck(page.request == request) }
    }

    override suspend fun document(summary: LibrarySummary): ProductDocument = read({ fetchDocument(summary.documentId, it) }) {
        decodeDocument(it).also { detail ->
            libraryCheck(detail.documentId == summary.documentId && detail.sha256 == summary.inputSha256 &&
                detail.documentType == summary.documentType && detail.dataOrigin == summary.dataOrigin && detail.status in states)
            // latest_run_id may advance between list and detail; the detail parser verifies its latest run.
        }
    }
}

fun androidLibraryGateway(endpoint: BackendEndpoint, client: SessionClient): LibraryGateway {
    val http = LibraryHttp(endpoint, client, client.lease())
    return LibraryRepository(http::verify, http::page, http::document)
}
