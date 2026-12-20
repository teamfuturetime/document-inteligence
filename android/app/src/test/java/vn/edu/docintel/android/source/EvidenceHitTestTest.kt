package vn.edu.docintel.android.source

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.ReviewTarget

class EvidenceHitTestTest {
    @Test fun hitUsesSameCoordinatesAfterFitZoomAndPanForBothOrientations() {
        for (frame in listOf(SourceFrame(100, 200), SourceFrame(200, 100))) {
            val target = SourceTarget(ReviewTarget("a".repeat(32), "b".repeat(32), "c".repeat(64), "hoa_don"), frame)
            val spans = listOf(
                SourceSpan("outer", frame.box(10.0, 10.0, 80.0, 80.0)),
                SourceSpan("inner", frame.box(40.5, 41.5, 60.5, 61.5)),
            ).associateBy { it.id }
            val index = EvidenceIndex(SourceEvidence(target, spans, listOf(
                SourceFieldEvidence("outerField", "Outer", listOf("outer")),
                SourceFieldEvidence("innerField", "Inner", listOf("inner")),
            ).associateBy { it.id }))
            for ((width, height) in listOf(300f to 200f, 200f to 300f)) {
                for (zoom in listOf(1f, 1.5f, 2f, 4f)) {
                    val transform = SourceTransform(frame, width, height, SourceViewport(zoom, .1f, -.1f))
                    val x = transform.viewportX(50f)
                    val y = transform.viewportY(50f)
                    assertEquals("innerField", index.fieldAt(transform, x, y, "outerField"))
                    assertEquals("outerField", index.fieldAt(transform, transform.viewportX(20f), transform.viewportY(20f), null))
                    assertNull(index.fieldAt(transform, transform.left - 1, transform.top - 1, null))
                }
            }
        }
    }
}
