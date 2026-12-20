package vn.edu.docintel.android.source

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.docintel.client.BackendEndpoint
import org.docintel.client.CallCancellation
import org.docintel.client.HttpUrlConnectionTransport
import org.docintel.client.SessionClient
import vn.edu.docintel.android.session.SessionJson
import vn.edu.docintel.android.upload.ProductHttp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.SourceImageViewer
import vn.edu.docintel.android.ui.SourceViewportModel

class SourceViewerComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fitYieldsToVerticalScrollAndPinchEnablesBoundedPan() {
        val frame = SourceFrame(120, 200)
        val image = BitmapSourceImage(Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }, frame)
        var viewport by mutableStateOf(SourceViewport())
        lateinit var scroll: androidx.compose.foundation.ScrollState
        compose.setContent {
            val state = rememberScrollState()
            SideEffect { scroll = state }
            DocumentIntelligenceTheme {
                Column(Modifier.height(440.dp).verticalScroll(state)) {
                    SourceImageViewer(SourceUiState(SourcePhase.READY, image = image), viewport, { viewport = it }, {})
                }
            }
        }
        val canvas = compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ")
        canvas.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue("Parent must scroll at fit", scroll.value > 0); assertEquals(SourceViewport(), viewport) }
        canvas.performTouchInput {
            val midpoint = center
            pinch(start0 = midpoint - Offset(25f, 0f), start1 = midpoint + Offset(25f, 0f),
                end0 = midpoint - Offset(150f, 0f), end1 = midpoint + Offset(150f, 0f))
        }
        compose.runOnIdle { assertTrue("Pinch must magnify the frame, zoom=${viewport.zoom}", viewport.zoom > 1f); assertTrue(viewport.zoom <= MAX_SOURCE_ZOOM) }
        canvas.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue(viewport.panY < 0f) }
        val fit = compose.onNodeWithText("Vừa khung")
        fit.performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        fit.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(SourceViewport(), viewport) }
    }

    @Test fun controlsWorkAndScopeViewportToContext() {
        val model = SourceViewportModel()
        var key by mutableStateOf("same-context")
        val image = BitmapSourceImage(Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888), SourceFrame(200, 120))
        compose.setContent {
            val context = key
            SideEffect { model.bind(context) }
            DocumentIntelligenceTheme {
                SourceImageViewer(SourceUiState(SourcePhase.READY, image = image), model.current(context),
                    { model.update(context, it) }, {})
            }
        }
        compose.onNodeWithText("Phóng to").performClick()
        compose.runOnIdle { assertEquals(1.5f, model.current(key).zoom, .01f) }
        compose.onNodeWithText("Thu nhỏ").performClick()
        compose.runOnIdle { assertEquals(SourceViewport(), model.current(key)) }
        compose.onNodeWithText("Phóng to").performClick()
        compose.runOnIdle { key = "new-context" }
        compose.onNodeWithText("Vừa khung").assertIsNotEnabled()
        compose.runOnIdle {
            model.update("same-context", SourceViewport(4f))
            assertEquals(SourceViewport(), model.current(key))
        }
    }

    @Test fun loadingAndErrorsDoNotShowPriorFrameAndRetryIsExplicit() {
        var state by mutableStateOf(SourceUiState(SourcePhase.LOADING))
        var reads = 0
        compose.setContent { DocumentIntelligenceTheme { SourceImageViewer(state, SourceViewport(), {}, { reads++ }) } }
        compose.onNodeWithText("Đang tải ảnh nguồn…").assertExists()
        compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ").assertDoesNotExist()
        compose.runOnIdle { state = SourceUiState(SourcePhase.ERROR, issue = SourceIssue.TIMEOUT, canRetry = true) }
        compose.onNodeWithText("Đã hết thời gian tải ảnh nguồn.").assertExists()
        compose.runOnIdle { assertEquals(0, reads) }
        compose.onNodeWithText("Thử tải lại ảnh").performClick()
        compose.runOnIdle {
            assertEquals(1, reads)
            state = SourceUiState(SourcePhase.ERROR, issue = SourceIssue.AUTHENTICATION)
        }
        compose.onNodeWithText("Thử tải lại ảnh").assertDoesNotExist()
    }

    @Test fun authenticatedLandscapeSourceCanZoomAndFit() {
        val base = InstrumentationRegistry.getArguments().getString("sourceProofBaseUrl") ?: "http://10.0.2.2:18185"
        val endpoint = BackendEndpoint(base, "http://localhost:5173", true)
        val client = SessionClient(endpoint, HttpUrlConnectionTransport(endpoint), SessionJson())
        try {
            client.login("alpha", "synthetic-passphrase-96".toCharArray(), CallCancellation())
            val http = ProductHttp(endpoint, client)
            val initial = http.document(client.lease(), "a".repeat(32), CallCancellation())
            val evidence = SourceEvidence.fromProduct(initial)
            val image = runBlocking { androidSourceGateway(endpoint, client).load(evidence) } as BitmapSourceImage
            try {
                assertEquals(SourceFrame(120, 80), image.frame)
                assertEquals(Color.RED, image.bitmap.getPixel(0, 0))
                var viewport by mutableStateOf(SourceViewport())
                compose.setContent {
                    DocumentIntelligenceTheme {
                        SourceImageViewer(SourceUiState(SourcePhase.READY, evidence, image), viewport, { viewport = it }, {})
                    }
                }
                val bounds = compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ").fetchSemanticsNode().boundsInRoot
                assertTrue(bounds.width > bounds.height)
                compose.onNodeWithText("Phóng to").performClick()
                compose.runOnIdle { assertEquals(1.5f, viewport.zoom, .01f) }
                compose.onNodeWithText("Vừa khung").performClick().assertIsNotEnabled()
                val after = http.document(client.lease(), initial.documentId, CallCancellation())
                assertEquals(initial.payload, after.payload)
            } finally { image.close() }
        } finally { client.logout(CallCancellation()) }
    }
}
