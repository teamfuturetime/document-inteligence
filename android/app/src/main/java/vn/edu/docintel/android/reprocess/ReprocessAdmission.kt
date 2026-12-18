package vn.edu.docintel.android.reprocess

import java.io.IOException
import vn.edu.docintel.android.session.BackendStatus

/** Existing persisted input: capability/schema/provider gates apply, picker/upload size gates do not. */
object ReprocessAdmission {
    fun ready(status: BackendStatus?, type: String): Boolean = status != null &&
        type in setOf("hoa_don", "don_de_nghi") && status.ready && status.ocrReady &&
        status.authMode == "session" && status.providerMode == "tesseract" &&
        "$type@1.0.0" in status.supportedSchemas &&
        listOf("ocr", "extraction", "persistence").all { status.features[it] == "implemented" }
    fun requireReady(status: BackendStatus, type: String) { if (!ready(status, type)) throw ReprocessNotReadyException() }
}
class ReprocessNotReadyException : IOException("Backend cannot admit reprocess")
