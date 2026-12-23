package vn.edu.docintel.android.upload

import java.io.IOException
import java.util.UUID
import org.docintel.client.SessionClient
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.RecognitionProvider

/** Process-memory operation identity; a manual retry reuses the key and original lease. */
class UploadOperation(
    val lease: SessionClient.Lease,
    val image: SelectedImage,
    val documentType: String,
    val dataOrigin: String,
    val key: String = UUID.randomUUID().toString(),
    val provider: RecognitionProvider = RecognitionProvider.LOCAL,
    private val googleConsent: GoogleUploadConsent? = null,
) {
    init {
        require(documentType in setOf("hoa_don", "don_de_nghi"))
        require(dataOrigin in setOf("synthetic", "sample"))
        require(key.matches(Regex("[A-Za-z0-9_-]{1,96}")))
        requireConsent()
    }

    val googleModel get() = googleConsent?.model

    fun requireConsent() {
        if (provider == RecognitionProvider.GOOGLE) (googleConsent ?: throw GoogleConsentException()).verify(this)
        else require(googleConsent == null)
    }

    fun verify(result: ProductDocument, previous: ProductDocument? = null) {
        if (result.documentType != documentType || result.dataOrigin != dataOrigin || result.sha256 != image.sha256
            || (previous != null && (result.documentId != previous.documentId || result.runId != previous.runId))) {
            throw IOException("Product result no longer matches the upload operation")
        }
    }
    override fun toString() = "UploadOperation[owner/input/credentials redacted]"
}
