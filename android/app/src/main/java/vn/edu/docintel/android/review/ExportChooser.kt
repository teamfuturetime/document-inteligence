package vn.edu.docintel.android.review

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID

/** Only process-local chooser correlation; no URI, document data, cookie or disk persistence. */
data class ExportRequest(val id: String, val filename: String?, val launched: Boolean = false) {
    override fun toString() = "ExportRequest[launched=$launched,identity redacted]"
}

internal class ExportChooser {
    var pending by mutableStateOf<ExportRequest?>(null)
        private set

    fun begin(filename: String): ExportRequest? {
        if (pending != null) return null
        return ExportRequest(UUID.randomUUID().toString(), filename).also { pending = it }
    }
    fun launch(id: String): Boolean {
        val request = pending ?: return false
        if (request.id != id || request.launched || request.filename == null) return false
        pending = request.copy(launched = true)
        return true
    }
    fun consume(id: String): Boolean {
        if (pending?.id != id) return false
        pending = null
        return true
    }
    fun invalidate() {
        // Keep an opaque tombstone for an already open chooser so its delayed result
        // cannot be confused with a later owner's operation. Drop its filename.
        pending = pending?.takeIf { it.launched }?.copy(filename = null)
    }
}
