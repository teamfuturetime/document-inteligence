package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.source.EvidenceIndex
import vn.edu.docintel.android.source.SourceTransform

internal fun DrawScope.drawEvidence(index: EvidenceIndex, transform: SourceTransform, active: String?) {
    val dashed = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))
    for (selectedPass in listOf(false, true)) {
        index.spans.forEach { span ->
            val selected = active in index.fieldsFor(span.id)
            if (selected != selectedPass) return@forEach
            val box = span.box
            val topLeft = Offset(transform.viewportX(box.left.toFloat()), transform.viewportY(box.top.toFloat()))
            val dimensions = Size((box.right - box.left).toFloat() * transform.scale, (box.bottom - box.top).toFloat() * transform.scale)
            val width = if (selected) 3.dp.toPx() else 1.dp.toPx()
            val pattern = if (selected) null else dashed
            drawRect(Color.Black, topLeft, dimensions, style = Stroke(width + 2.dp.toPx(), pathEffect = pattern))
            drawRect(if (selected) Color.Yellow else Color.White, topLeft, dimensions, style = Stroke(width, pathEffect = pattern))
        }
    }
}

@Composable
internal fun EvidenceControls(index: EvidenceIndex, active: String?, visible: Boolean, toggle: () -> Unit, choose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth()) {
        FilterChip(
            selected = visible,
            onClick = { expanded = false; toggle() },
            label = { Text(stringResource(R.string.evidence_toggle)) },
            modifier = Modifier.testTag("evidence-toggle"),
        )
    }
    if (!visible) return
    val field = index.fields.firstOrNull { it.id == active }
    val status = when {
        field != null && field.spanIds.isEmpty() -> stringResource(R.string.evidence_field_missing, field.label)
        field != null -> stringResource(R.string.evidence_field_active, field.label)
        index.spans.isEmpty() -> stringResource(R.string.evidence_missing)
        else -> stringResource(R.string.evidence_choose_hint)
    }
    Text(status, Modifier.testTag("evidence-status").semantics { liveRegion = LiveRegionMode.Polite })
    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.testTag("evidence-field-menu")) {
        Text(stringResource(R.string.evidence_choose))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        index.fields.forEach { candidate ->
            DropdownMenuItem(
                text = { Text(candidate.label) },
                onClick = { expanded = false; choose(candidate.id) },
                modifier = Modifier.testTag("evidence-choose-${candidate.id}").semantics { selected = candidate.id == active },
            )
        }
    }
}
