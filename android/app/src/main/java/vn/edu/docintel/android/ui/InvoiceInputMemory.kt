package vn.edu.docintel.android.ui

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.mutableStateMapOf

/** Composition-owned, RAM-only cursor/IME state for virtualized cells; never a second draft. */
internal class InvoiceInputMemory {
    val values = mutableStateMapOf<String, TextFieldValue>()
    private val checkpoints = mutableMapOf<String, TextFieldValue>()

    fun leaving(tag: String) { values[tag]?.let { checkpoints[tag] = it.copy(composition = null) } }
    fun restore(tag: String) {
        checkpoints[tag]?.takeIf { it.text == values[tag]?.text }?.let { values[tag] = it }
    }
    fun retain(tags: Set<String>) { values.keys.retainAll(tags); checkpoints.keys.retainAll(tags) }
}
