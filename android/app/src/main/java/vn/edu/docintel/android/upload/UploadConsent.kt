package vn.edu.docintel.android.upload

import org.docintel.client.SessionClient
import vn.edu.docintel.android.selection.SelectedImage
import vn.edu.docintel.android.session.RecognitionProvider

/** No image, credential, or decision is serialized. Replacing a context revokes its approval. */
data class ConsentContext(val owner: Long, val selection: Long, val kind: String, val origin: String,
    val provider: RecognitionProvider, val model: String?)

class UploadConsent(val context: ConsentContext) {
    @Volatile var rights = false
    @Volatile var send = false
    @Volatile private var active = true
    fun approve(): Boolean = active && rights && send && context.kind == "hoa_don" &&
        context.provider == RecognitionProvider.GOOGLE && !context.model.isNullOrBlank()
    fun revoke() { active = false; rights = false; send = false }
    override fun toString() = "UploadConsent[redacted]"
}

/** Prepared UI handoff; only an explicit Send transfers this approval into transport. */
class GoogleUploadIntent(val lease: SessionClient.Lease, val image: SelectedImage,
    val consent: UploadConsent) {
    init { require(consent.approve()) }
    fun verify(client: SessionClient, currentImage: SelectedImage, context: ConsentContext) {
        client.verify(lease, 200)
        require(consent.approve() && image === currentImage && consent.context == context)
    }
    fun revoke() = consent.revoke()
    override fun toString() = "GoogleUploadIntent[redacted]"
}
