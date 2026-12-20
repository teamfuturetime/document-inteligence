package vn.edu.docintel.android.upload

import vn.edu.docintel.android.session.BackendStatus
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.session.providersFor

/** Shared capability/input policy. The gateway must separately verify its session lease. */
object UploadAdmission {
    fun ready(status: BackendStatus?, documentType: String, provider: RecognitionProvider,
        sizeBytes: Long, mimeType: String): Boolean = status != null &&
        status.providersFor(documentType).allows(provider) &&
        sizeBytes > 0 && sizeBytes <= status.maxUploadBytes && mimeType in status.uploadMediaTypes
}
