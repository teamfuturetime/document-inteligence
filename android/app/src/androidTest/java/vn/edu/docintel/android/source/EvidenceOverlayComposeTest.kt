package vn.edu.docintel.android.source

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.review.ReviewTarget
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.SourceImageViewer

class EvidenceOverlayComposeTest {
    @get:Rule val compose = createComposeRule()
    private val frame = SourceFrame(120, 80)
    private val source = BitmapSourceImage(Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888), frame)
    private val box = frame.box(45.0, 30.0, 70.0, 50.0)
    private val evidence = SourceEvidence(
        SourceTarget(ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"), frame),
        mapOf("s" to SourceSpan("s", box)),
        listOf(SourceFieldEvidence("one", "One", listOf("s")), SourceFieldEvidence("two", "Two", listOf("s")),
            SourceFieldEvidence("none", "None", emptyList())).associateBy { it.id },
    )

    @Test fun tapsTrackFitAndZoomAndDoNotSelectOnDrag() {
        var viewport by mutableStateOf(SourceViewport())
        var taps = 0
        var active by mutableStateOf<String?>(null)
        compose.setContent {
            DocumentIntelligenceTheme {
                SourceImageViewer(SourceUiState(SourcePhase.READY, evidence, source), viewport, { viewport = it }, {},
                    overlayVisible = true, activeField = active, chooseField = { taps++; active = it })
            }
        }
        val canvas = compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ")
        for (zoom in listOf(1f, 1.5f, 2f)) {
            compose.runOnIdle { viewport = SourceViewport(zoom) }
            canvas.performTouchInput {
                val transform = SourceTransform(frame, width.toFloat(), height.toFloat(), SourceViewport(zoom))
                val point = Offset(transform.viewportX(55f), transform.viewportY(40f))
                down(point)
                moveTo(point + Offset(1f, 1f))
                up()
            }
        }
        compose.runOnIdle { assertEquals(3, taps); assertEquals("one", active) }
        canvas.performTouchInput { swipe(center, center - Offset(width * .20f, height * .1f)) }
        compose.runOnIdle { assertEquals(3, taps); assertTrue(viewport.panX < 0f) }
        val panned = compose.runOnIdle { viewport }
        canvas.performTouchInput {
            val transform = SourceTransform(frame, width.toFloat(), height.toFloat(), panned)
            click(Offset(transform.viewportX(55f), transform.viewportY(40f)))
        }
        compose.runOnIdle { assertEquals(4, taps) }
    }

    @Test fun menuCanSelectSharedOrMissingFieldAndToggleStopsTap() {
        var active by mutableStateOf<String?>(null)
        var visible by mutableStateOf(true)
        compose.setContent {
            DocumentIntelligenceTheme {
                Column(Modifier.height(580.dp).verticalScroll(rememberScrollState())) {
                    SourceImageViewer(SourceUiState(SourcePhase.READY, evidence, source), SourceViewport(), {}, {},
                        overlayVisible = visible, activeField = active, toggleOverlay = { visible = !visible },
                        chooseField = { active = it })
                }
            }
        }
        fun choose(id: String) {
            compose.onNodeWithTag("evidence-field-menu").performScrollTo().performClick()
            compose.onNodeWithTag("evidence-choose-$id").performClick()
        }
        choose("two")
        compose.onNodeWithTag("evidence-status").assertTextContains("Two", substring = true)
        val canvas = compose.onNodeWithContentDescription("Ảnh nguồn từ máy chủ")
        canvas.performScrollTo().performTouchInput { click(center) }
        compose.runOnIdle { assertEquals("two", active) }
        choose("none")
        compose.onNodeWithTag("evidence-status").assertTextEquals("None không có vùng bằng chứng.")
        compose.onNodeWithTag("evidence-toggle").performScrollTo().assertIsSelected().performClick().assertIsNotSelected()
        compose.onNodeWithTag("evidence-status").assertDoesNotExist()
        canvas.performScrollTo().performTouchInput { click(center) }
        compose.runOnIdle { assertEquals("none", active) }
    }
}
