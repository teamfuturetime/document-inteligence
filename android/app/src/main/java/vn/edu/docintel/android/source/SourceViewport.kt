package vn.edu.docintel.android.source

import kotlin.math.max
import kotlin.math.min

internal const val MAX_SOURCE_ZOOM = 4f

/** Pan is stored as a fraction of the rendered frame to survive viewport resizing. */
internal data class SourceViewport(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f)

internal class SourceTransform(
    private val frame: SourceFrame,
    private val viewportWidth: Float,
    private val viewportHeight: Float,
    viewport: SourceViewport,
) {
    private val fitScale = min(viewportWidth / frame.width, viewportHeight / frame.height)
    private val zoom = viewport.zoom.coerceIn(1f, MAX_SOURCE_ZOOM)
    val scale = fitScale * zoom
    val width = frame.width * scale
    val height = frame.height * scale
    private val offsetX = boundedOffset(viewport.panX * width, width, viewportWidth)
    private val offsetY = boundedOffset(viewport.panY * height, height, viewportHeight)
    val left = (viewportWidth - width) / 2 + offsetX
    val top = (viewportHeight - height) / 2 + offsetY

    fun viewportX(sourceX: Float) = left + sourceX * scale
    fun viewportY(sourceY: Float) = top + sourceY * scale
    fun sourceX(viewportX: Float) = (viewportX - left) / scale
    fun sourceY(viewportY: Float) = (viewportY - top) / scale

    /** Anchor the source point under the previous centroid to the current centroid. */
    fun move(
        zoomFactor: Float = 1f,
        anchorX: Float = viewportWidth / 2,
        anchorY: Float = viewportHeight / 2,
        deltaX: Float = 0f,
        deltaY: Float = 0f,
    ): SourceViewport {
        val nextZoom = (zoom * zoomFactor).coerceIn(1f, MAX_SOURCE_ZOOM)
        if (nextZoom == 1f) return SourceViewport()
        val nextScale = fitScale * nextZoom
        val nextWidth = frame.width * nextScale
        val nextHeight = frame.height * nextScale
        val x = anchorX + deltaX - viewportWidth / 2 - (sourceX(anchorX) - frame.width / 2f) * nextScale
        val y = anchorY + deltaY - viewportHeight / 2 - (sourceY(anchorY) - frame.height / 2f) * nextScale
        return SourceViewport(
            nextZoom,
            boundedOffset(x, nextWidth, viewportWidth) / nextWidth,
            boundedOffset(y, nextHeight, viewportHeight) / nextHeight,
        )
    }

    private fun boundedOffset(offset: Float, content: Float, viewport: Float): Float {
        val limit = max(0f, (content - viewport) / 2)
        return offset.coerceIn(-limit, limit)
    }
}
