package vn.edu.docintel.android.session

enum class RecognitionProvider { LOCAL, GOOGLE }

/** Availability only: selecting a provider or consenting to a send belongs to the caller. */
data class ProviderReadiness(val local: Boolean = false, val google: Boolean = false) {
    fun allows(provider: RecognitionProvider): Boolean = when (provider) {
        RecognitionProvider.LOCAL -> local
        RecognitionProvider.GOOGLE -> google
    }
}

/** Operational capabilities are public; this does not establish authenticated ownership. */
fun BackendStatus.providersFor(documentType: String): ProviderReadiness {
    if (!ready || authMode != "session" || providerMode !in setOf("tesseract", "paddleocr", "unconfigured") ||
        documentType !in setOf("hoa_don", "don_de_nghi")) return ProviderReadiness()
    return ProviderReadiness(
        local = ocrReady && "$documentType@1.0.0" in supportedSchemas &&
            (providerMode == "tesseract" || (providerMode == "paddleocr" && documentType == "hoa_don")) &&
            listOf("ocr", "extraction", "persistence").all { features[it] == "implemented" },
        google = googleMetadataComplete && documentType == "hoa_don" && !geminiModel.isNullOrBlank() && geminiError == null &&
            "hoa_don@2.0.0" in supportedSchemas,
    )
}

/** UI must use current session state so a cached capability never survives an access gate. */
fun SessionUiState.providersFor(documentType: String): ProviderReadiness =
    if (configured && verified && ownerId != null && !busy && issue == null)
        backend?.providersFor(documentType) ?: ProviderReadiness()
    else ProviderReadiness()
