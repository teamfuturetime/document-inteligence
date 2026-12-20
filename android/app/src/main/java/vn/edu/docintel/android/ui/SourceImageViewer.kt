package vn.edu.docintel.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import kotlin.math.abs
import kotlin.math.roundToInt
import vn.edu.docintel.android.R
import vn.edu.docintel.android.source.*

/** Retained across Activity recreation. Neither frame identity nor viewport is serialized. */
internal class SourceViewportModel : ViewModel() {
    private var context by mutableStateOf<String?>(null)
    private var viewport by mutableStateOf(SourceViewport())

    fun current(key: String) = if (context == key) viewport else SourceViewport()

    fun bind(key: String?) {
        if (context == key) return
        viewport = SourceViewport()
        context = key
    }

    fun update(key: String, value: SourceViewport) {
        if (context == key) viewport = value
    }
}

@Composable
internal fun SourceImageViewer(
    state: SourceUiState,
    viewport: SourceViewport,
    change: (SourceViewport) -> Unit,
    retry: () -> Unit,
    overlayVisible: Boolean = false,
    activeField: String? = null,
    toggleOverlay: () -> Unit = {},
    chooseField: (String) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.source_viewer_title), style = MaterialTheme.typography.titleMedium)
        when (state.phase) {
            SourcePhase.ERROR -> {
                Text(stringResource(when (state.issue) {
                    SourceIssue.AUTHENTICATION -> R.string.source_viewer_auth
                    SourceIssue.UNAVAILABLE -> R.string.source_viewer_unavailable
                    SourceIssue.CAPACITY -> R.string.source_viewer_busy
                    SourceIssue.TIMEOUT -> R.string.source_viewer_timeout
                    else -> R.string.source_viewer_error
                }))
                if (state.issue != SourceIssue.AUTHENTICATION && state.canRetry) {
                    OutlinedButton(onClick = retry) { Text(stringResource(R.string.source_viewer_retry)) }
                }
            }
            SourcePhase.READY -> {
                val image = state.image as? BitmapSourceImage
                if (image != null) {
                    val index = remember(state.evidence) { state.evidence?.let(::EvidenceIndex) }
                    if (index != null) EvidenceControls(index, activeField, overlayVisible, toggleOverlay, chooseField)
                    SourceImageFrame(image, viewport, change, index.takeIf { overlayVisible }, activeField, chooseField)
                }
            }
            else -> Text(stringResource(R.string.source_viewer_loading))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceImageFrame(
    image: BitmapSourceImage,
    viewport: SourceViewport,
    change: (SourceViewport) -> Unit,
    evidence: EvidenceIndex?,
    activeField: String?,
    chooseField: (String) -> Unit,
) {
    var measuredSize by remember { mutableStateOf(IntSize.Zero) }
    val currentViewport by rememberUpdatedState(viewport)
    val onChange by rememberUpdatedState(change)
    val onTap by rememberUpdatedState<(Offset, SourceTransform) -> Unit>({ position, transform ->
        evidence?.fieldAt(transform, position.x, position.y, activeField)?.let(chooseField)
    })
    val frame = image.frame
    val bitmap = remember(image) { image.bitmap.asImageBitmap() }
    val label = stringResource(R.string.source_viewer_title)
    fun zoom(factor: Float) {
        if (measuredSize.width > 0 && measuredSize.height > 0) {
            change(SourceTransform(frame, measuredSize.width.toFloat(), measuredSize.height.toFloat(), viewport).move(factor))
        }
    }
    Text(stringResource(R.string.source_viewer_zoom, (viewport.zoom * 100).roundToInt()))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { zoom(1 / 1.5f) }, enabled = viewport.zoom > 1) {
            Text(stringResource(R.string.source_viewer_zoom_out))
        }
        OutlinedButton(onClick = { zoom(1.5f) }, enabled = viewport.zoom < MAX_SOURCE_ZOOM) {
            Text(stringResource(R.string.source_viewer_zoom_in))
        }
        OutlinedButton(onClick = { change(SourceViewport()) }, enabled = viewport.zoom > 1) {
            Text(stringResource(R.string.source_viewer_fit))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Choose a bounded viewport first; the source transform fits the image inside it.
        val viewportHeight = (maxWidth * (frame.height.toFloat() / frame.width)).coerceIn(160.dp, 360.dp)
        Canvas(
            Modifier.fillMaxWidth().height(viewportHeight)
                .onSizeChanged { measuredSize = it }
                .semantics { contentDescription = label }
                .pointerInput(image) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var tapCandidate = !down.isConsumed
                        var gestureViewport = currentViewport
                        var handling = false
                        var totalZoom = 1f
                        var totalPan = Offset.Zero
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.any { it.isConsumed }) break
                            val primary = event.changes.firstOrNull { it.id == down.id }
                            if (event.changes.size != 1 || primary == null ||
                                (primary.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                tapCandidate = false
                            }
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val pinch = event.changes.count { it.pressed && it.previousPressed } >= 2
                            val transform = SourceTransform(frame, size.width.toFloat(), size.height.toFloat(), gestureViewport)
                            totalZoom *= zoom
                            totalPan += pan
                            if (!handling) {
                                val zoomMotion = abs(1f - totalZoom) * event.calculateCentroidSize(useCurrent = false)
                                val canPan = gestureViewport.zoom > 1f &&
                                    (transform.width > size.width || transform.height > size.height)
                                handling = (pinch && zoomMotion > viewConfiguration.touchSlop) ||
                                    (canPan && totalPan.getDistance() > viewConfiguration.touchSlop)
                            }
                            if (handling) {
                                val anchor = event.calculateCentroid(useCurrent = false)
                                if (anchor.x.isFinite() && anchor.y.isFinite()) {
                                    gestureViewport = transform.move(zoom, anchor.x, anchor.y, pan.x, pan.y)
                                    onChange(gestureViewport)
                                    event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
                                }
                            } else {
                                // The scrolling parent or another handler may consume in Main.
                                val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                                if (finalEvent.changes.any { it.isConsumed }) break
                                if (tapCandidate && primary != null && !primary.pressed && primary.previousPressed) {
                                    onTap(primary.position, transform)
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            val transform = SourceTransform(frame, size.width, size.height, viewport)
            clipRect {
                drawImage(
                    bitmap,
                    dstOffset = IntOffset(transform.left.roundToInt(), transform.top.roundToInt()),
                    dstSize = IntSize(transform.width.roundToInt().coerceAtLeast(1), transform.height.roundToInt().coerceAtLeast(1)),
                )
                if (evidence != null) drawEvidence(evidence, transform, activeField)
            }
        }
    }
}
