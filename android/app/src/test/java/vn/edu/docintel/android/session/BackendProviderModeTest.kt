package vn.edu.docintel.android.session

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.reprocess.ReprocessAdmission

class BackendProviderModeTest {
    @Test fun preservesAllCurrentContractNamesWithoutRenamingTheProfile() {
        for (mode in listOf("unconfigured", "fixture", "tesseract", "paddleocr")) {
            assertEquals(mode, BackendProviderMode.decode(mode))
        }
    }

    @Test fun unknownOrNoncanonicalNamesFailClosedWithoutEchoingInput() {
        for (mode in listOf("", "auto", "PaddleOCR", "paddle", "paddleocr ", " paddleocr", "paddleocr\n", "secret-canary")) {
            val failure = assertThrows(IOException::class.java) { BackendProviderMode.decode(mode) }
            assertEquals("Invalid backend provider mode", failure.message)
        }
    }

    @Test fun decodedPaddleUsesItsOwnCapabilitiesWithoutRelabelingTheProfile() {
        val mode = BackendProviderMode.decode("paddleocr")
        for (ready in listOf(false, true)) for (ocrReady in listOf(false, true)) {
            val status = BackendStatus(ready, ocrReady, "session", providerMode = mode,
                supportedSchemas = setOf("hoa_don@1.0.0", "hoa_don@2.0.0", "don_de_nghi@1.0.0"),
                features = mapOf("ocr" to "implemented", "extraction" to "implemented", "persistence" to "implemented"),
                geminiModel = "configured-model", googleMetadataComplete = true)
            for (type in listOf("hoa_don", "don_de_nghi")) {
                val invoice = type == "hoa_don"
                assertEquals(ProviderReadiness(local = ready && ocrReady && invoice, google = ready && invoice), status.providersFor(type))
                assertEquals(ready && ocrReady && invoice, ReprocessAdmission.ready(status, type))
            }
            assertEquals("paddleocr", status.providerMode)
        }
    }

    @Test fun existingTesseractAndGoogleOnlyAvailabilityAreUnchanged() {
        val tesseract = BackendStatus(true, true, "session", providerMode = BackendProviderMode.decode("tesseract"),
            supportedSchemas = setOf("hoa_don@1.0.0", "don_de_nghi@1.0.0"),
            features = listOf("ocr", "extraction", "persistence").associateWith { "implemented" })
        assertEquals(ProviderReadiness(local = true), tesseract.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(local = true), tesseract.providersFor("don_de_nghi"))
        val google = tesseract.copy(providerMode = BackendProviderMode.decode("unconfigured"), ocrReady = false,
            supportedSchemas = setOf("hoa_don@2.0.0"), geminiModel = "configured-model", googleMetadataComplete = true)
        assertEquals(ProviderReadiness(google = true), google.providersFor("hoa_don"))
        assertEquals(ProviderReadiness(), google.providersFor("don_de_nghi"))
        assertEquals(ProviderReadiness(), tesseract.copy(providerMode = BackendProviderMode.decode("fixture")).providersFor("hoa_don"))
    }
}
