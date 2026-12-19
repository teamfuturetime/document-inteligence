package vn.edu.docintel.android.source

import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.ProductDocument

/** Controlled retained document/image; actual Compose seam, no viewer or native OCR claim. */
class SourceUnconfiguredComposeTest {
    @get:Rule val compose = createComposeRule()
    private fun document(): ProductDocument {
        val run = mapOf("run_id" to "b".repeat(32), "spans" to emptyList<Any>(), "fields" to emptyList<Any>())
        val root = mapOf("document_id" to "a".repeat(32), "input_sha256" to "c".repeat(64), "image_width" to 120L,
            "image_height" to 80L, "run" to run, "definitions" to listOf(mapOf("field_id" to "seller_name", "label" to "Seller")))
        return ProductDocument("a".repeat(32), "b".repeat(32), "hoa_don", "synthetic", "c".repeat(64), "succeeded", emptyList(), null, root)
    }
    @Test fun blankBackendClearsARetainedImageWithoutRequestOrCompositionException() {
        val product = document(); val evidence = SourceEvidence.fromProduct(product)
        val model = SourceViewModel(); var closes = 0; var loads = 0
        val image = object : SourceImage {
            override val frame = evidence.target.frame; override val width = 120; override val height = 80
            override fun close() { closes++ }
        }
        val port = object : SourceGateway {
            override fun verify() { }
            override suspend fun load(evidence: SourceEvidence): SourceImage { loads++; return image }
        }
        runBlocking(Dispatchers.Main) { model.bind(SourceContext(1, "http://127.0.0.1:8000", evidence.target), evidence, port) }
        compose.waitUntil(5000) { model.state.phase == SourcePhase.READY }
        val session = SessionViewModel(createGateway = { fail("Unconfigured source opened session gateway"); throw AssertionError() }, debug = false)
        compose.setContent { Text(rememberSourceState(session, product, model).phase.name) }
        compose.onNodeWithText("EMPTY").assertExists()
        compose.waitUntil(5000) { model.state.image == null && closes == 1 }
        assertEquals(1, loads); assertNull(model.state.evidence)
    }
    @Test fun retainedDocumentAndReleaseDefaultsStayEmptyAcrossInvalidConfiguration() {
        val model = SourceViewModel()
        val session = SessionViewModel(createGateway = { fail("Blank backend attempted gateway"); throw AssertionError() }, debug = false)
        compose.setContent { Text(rememberSourceState(session, document(), model).phase.name) }
        compose.onNodeWithText("EMPTY").assertExists()
        compose.runOnIdle { session.configure(ConnectionSettings("", "")) }
        compose.onNodeWithText("EMPTY").assertExists()
        assertNull(model.state.image); assertNull(model.state.evidence)
    }
}
