package vn.edu.docintel.android.selection

import android.net.Uri

/** PROPOSED #98 handoff: a validated snapshot, not a durable URI grant or upload. */
@ConsistentCopyVisibility
data class SelectedImage internal constructor(
    val uri: Uri,
    val mimeType: String,
    val displayName: String?,
    val sizeBytes: Long,
    val sha256: String,
) {
    // Provider names/URIs may be private. Do not expose them in diagnostic strings.
    override fun toString() = "SelectedImage(mimeType=$mimeType, sizeBytes=$sizeBytes)"
}
