package vn.edu.docintel.android.reprocess

import java.io.IOException
import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.session.providersFor

/** Existing persisted input: capability/schema/provider gates apply, picker/upload size gates do not. */
object ReprocessAdmission {
    fun ready(status: BackendStatus?, type: String, provider: RecognitionProvider = RecognitionProvider.LOCAL): Boolean {
        if (provider == RecognitionProvider.GOOGLE) return status != null && status.providersFor(type).google &&
            listOf("extraction", "persistence").all { status.features[it] == "implemented" }
        return status != null &&
        type in setOf("hoa_don", "don_de_nghi") && status.ready && status.ocrReady &&
        status.authMode == "session" && status.providerMode == "tesseract" &&
        "$type@1.0.0" in status.supportedSchemas &&
        listOf("ocr", "extraction", "persistence").all { status.features[it] == "implemented" }
    }
    fun requireReady(status: BackendStatus, type: String, provider: RecognitionProvider = RecognitionProvider.LOCAL) { if (!ready(status, type, provider)) throw ReprocessNotReadyException() }
}
class ReprocessNotReadyException : IOException("Backend cannot admit reprocess")
