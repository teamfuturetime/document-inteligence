package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import vn.edu.docintel.android.R

/** Re-reveal the actual input after focus/layout and IME changes, not the taller card. */
@Composable
internal fun InvoiceTextInput(value: String, label: String, tag: String, enabled: Boolean,
    focus: FocusRequester, changed: (String) -> Unit, selected: () -> Unit,
    invalid: Boolean = false, memory: InvoiceInputMemory? = null) {
    var localInput by remember(tag) { mutableStateOf(TextFieldValue(value)) }
    val input = memory?.values?.get(tag) ?: localInput
    // Explicit restore/discard/server values win; selection-only changes never create edits.
    val shown = if (input.text == value) input else TextFieldValue(value)
    SideEffect { if (memory == null) localInput = shown else if (memory.values[tag] != shown) memory.values[tag] = shown }
    var focused by remember { mutableStateOf(false) }
    val viewport=remember { BringIntoViewRequester() }
    val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused,keyboard,value,invalid) {
        if(focused) {
            withFrameNanos { }
            viewport.bringIntoView()
        }
    }
    OutlinedTextField(shown,{ next ->
        // Compose can collapse a selection while disposing an unfocused lazy item.
        // That platform cleanup must not replace the user's last cursor/selection.
        if (focused || next.text != value) {
            if (memory == null) localInput = next else memory.values[tag] = next
            if (next.text != value) changed(next.text)
        }
    },label={Text(label)},maxLines=4,enabled=enabled,
        isError=invalid,
        supportingText=if(invalid) {{Text(stringResource(R.string.invoice_editor_limit))}} else null,
        modifier=Modifier.testTag(tag).focusRequester(focus).bringIntoViewRequester(viewport)
            .onFocusChanged {focused=it.isFocused;if(it.isFocused)selected()})
}
