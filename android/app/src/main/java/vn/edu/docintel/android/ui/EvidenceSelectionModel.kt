package vn.edu.docintel.android.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/** RAM-only review selection. Context checks also fence callbacks from a disposed viewer. */
internal class EvidenceSelectionModel : ViewModel() {
    private var context by mutableStateOf<String?>(null)
    private var active by mutableStateOf<String?>(null)
    var visible by mutableStateOf(true)
        private set

    fun bind(key: String?) {
        if (context == key) return
        context = key
        active = null
    }

    fun current(key: String): String? = active.takeIf { context == key }

    fun select(key: String, field: String): Boolean {
        if (context != key) return false
        active = field
        return true
    }

    fun toggle(key: String) {
        if (context == key) visible = !visible
    }
}
