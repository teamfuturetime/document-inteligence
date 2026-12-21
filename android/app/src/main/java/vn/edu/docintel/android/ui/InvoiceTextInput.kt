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
import vn.edu.docintel.android.R

/** Re-reveal the actual input after focus/layout and IME changes, not the taller card. */
@Composable
internal fun InvoiceTextInput(value: String, label: String, tag: String, enabled: Boolean,
    focus: FocusRequester, changed: (String) -> Unit, selected: () -> Unit,
    invalid: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    val viewport=remember { BringIntoViewRequester() }
    val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(focused,keyboard,value,invalid) {
        if(focused) {
            withFrameNanos { }
            viewport.bringIntoView()
        }
    }
    OutlinedTextField(value,changed,label={Text(label)},maxLines=4,enabled=enabled,
        isError=invalid,
        supportingText=if(invalid) {{Text(stringResource(R.string.invoice_editor_limit))}} else null,
        modifier=Modifier.testTag(tag).focusRequester(focus).bringIntoViewRequester(viewport)
            .onFocusChanged {focused=it.isFocused;if(it.isFocused)selected()})
}
