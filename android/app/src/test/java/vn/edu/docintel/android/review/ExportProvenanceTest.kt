package vn.edu.docintel.android.review

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class ExportProvenanceTest {
    private val base = reviewFixture(status = "confirmed")
    @Test fun acceptsOnlyDeclaredOriginAndRecognizedPredictionKinds() {
        for (origin in listOf("synthetic", "sample")) for (source in listOf("model", "fixture")) {
            ExportProvenance.verify(mapOf("data_origin" to origin, "prediction_source" to source), base.copy(dataOrigin = origin))
        }
    }
    @Test fun rejectsMissingUnknownAndCrossOriginMetadata() {
        for (bad in listOf(null, "model", emptyMap<String, Any?>(), mapOf("data_origin" to "synthetic"),
            mapOf("data_origin" to "sample", "prediction_source" to "model"),
            mapOf("data_origin" to "synthetic", "prediction_source" to "future"),
            mapOf("data_origin" to "synthetic", "prediction_source" to "model", "api_key" to "not-allowed"))) {
            assertThrows(IOException::class.java) { ExportProvenance.verify(bad, base) }
        }
        assertThrows(IOException::class.java) {
            ExportProvenance.verify(mapOf("data_origin" to "private", "prediction_source" to "model"), base.copy(dataOrigin = "private"))
        }
    }
}
