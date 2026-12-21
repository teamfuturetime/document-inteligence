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
        return status != null && status.providersFor(type).local
    }
    fun requireReady(status: BackendStatus, type: String, provider: RecognitionProvider = RecognitionProvider.LOCAL) { if (!ready(status, type, provider)) throw ReprocessNotReadyException() }
}
class ReprocessNotReadyException : IOException("Backend cannot admit reprocess")
