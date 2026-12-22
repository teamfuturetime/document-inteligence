package vn.edu.docintel.android.session

import java.util.Collections

private val diagnosticVersionPattern = Regex("[0-9]{1,4}\\.[0-9]{1,4}\\.[0-9]{1,4}")
internal fun diagnosticVersion(value: String?): String? = value?.takeIf {
    it.length <= 14 && diagnosticVersionPattern.matches(it)
}

/** Allowlisted operational values only. Never accepts identity, endpoints, files or exception text. */
enum class DiagnosticProfile { UNCONFIGURED, FIXTURE, TESSERACT, PADDLEOCR, UNKNOWN }
enum class DiagnosticSchema(val wire: String?) {
    INVOICE_V1("hoa_don@1.0.0"), INVOICE_V2("hoa_don@2.0.0"), APPLICATION_V1("don_de_nghi@1.0.0"), UNKNOWN(null)
}
enum class DiagnosticMedia(val wire: String?) { PNG("image/png"), JPEG("image/jpeg"), PDF("application/pdf"), UNKNOWN(null) }

class ConnectionDiagnostics private constructor(
    val backendVersion: String?,
    val profile: DiagnosticProfile,
    val ready: Boolean,
    val ocrReady: Boolean,
    val schemas: Set<DiagnosticSchema>,
    val media: Set<DiagnosticMedia>,
    val maxUploadBytes: Long?,
) {
    companion object {
        fun from(status: BackendStatus): ConnectionDiagnostics = ConnectionDiagnostics(
            // Server strings are not a support-log channel. Unknown version formats
            // are withheld rather than reflecting arbitrary text into this screen.
            diagnosticVersion(status.appVersion),
            when (status.providerMode) {
                "unconfigured" -> DiagnosticProfile.UNCONFIGURED
                "fixture" -> DiagnosticProfile.FIXTURE
                "tesseract" -> DiagnosticProfile.TESSERACT
                "paddleocr" -> DiagnosticProfile.PADDLEOCR
                else -> DiagnosticProfile.UNKNOWN
            },
            status.ready, status.ocrReady,
            Collections.unmodifiableSet(status.supportedSchemas.mapTo(linkedSetOf()) { value ->
                DiagnosticSchema.entries.firstOrNull { it.wire == value } ?: DiagnosticSchema.UNKNOWN
            }),
            Collections.unmodifiableSet(status.uploadMediaTypes.mapTo(linkedSetOf()) { value ->
                DiagnosticMedia.entries.firstOrNull { it.wire == value } ?: DiagnosticMedia.UNKNOWN
            }),
            status.maxUploadBytes.takeIf { it > 0 },
        )
    }
    override fun toString() = "ConnectionDiagnostics[operational values only]"
}

/** Even a retained value must never look current while verification is pending or absent. */
fun SessionUiState.verifiedDiagnostics(): ConnectionDiagnostics? =
    diagnostics.takeIf { configured && verified && !busy }
