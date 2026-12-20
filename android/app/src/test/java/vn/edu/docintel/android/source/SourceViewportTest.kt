package vn.edu.docintel.android.source

import org.junit.Assert.*
import org.junit.Test

class SourceViewportTest {
    @Test fun fitCentersNormalizedFrameForPortraitAndLandscape() {
        val portrait = SourceTransform(SourceFrame(400, 800), 300f, 300f, SourceViewport())
        val landscape = SourceTransform(SourceFrame(800, 400), 300f, 300f, SourceViewport())
        assertEquals(75f, portrait.left, .01f)
        assertEquals(0f, portrait.top, .01f)
        assertEquals(0f, landscape.left, .01f)
        assertEquals(75f, landscape.top, .01f)
        assertEquals(300f, landscape.viewportX(800f), .01f)
        assertEquals(150f, portrait.sourceY(portrait.viewportY(150f)), .01f)
    }

    @Test fun zoomAnchorsSourcePointAndBoundsPan() {
        val frame = SourceFrame(300, 300)
        val fit = SourceTransform(frame, 300f, 300f, SourceViewport())
        val zoomed = SourceTransform(frame, 300f, 300f, fit.move(2f, 100f, 120f, 12f, 5f))
        assertEquals(112f, zoomed.viewportX(100f), .01f)
        assertEquals(125f, zoomed.viewportY(120f), .01f)
        val bounded = SourceTransform(frame, 300f, 300f, zoomed.move(100f, deltaX = 10000f, deltaY = -10000f))
        assertEquals(1200f, bounded.width, .01f)
        assertEquals(0f, bounded.left, .01f)
        assertEquals(300f, bounded.top + bounded.height, .01f)
        assertEquals(SourceViewport(), bounded.move(.01f))
    }

    @Test fun rotationRetainsZoomAndKeepsFrameCoveringViewport() {
        val frame = SourceFrame(400, 800)
        val previous = SourceTransform(frame, 300f, 400f, SourceViewport(3f))
        val state = previous.move(deltaX = 100f, deltaY = -180f)
        val rotated = SourceTransform(frame, 400f, 300f, state)
        assertEquals(3f, state.zoom, .01f)
        assertTrue(rotated.left <= 0 && rotated.left + rotated.width >= 400f)
        assertTrue(rotated.top <= 0 && rotated.top + rotated.height >= 300f)
    }
}
