package vn.edu.docintel.android.selection

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Config recreation retains the selection; process death intentionally starts empty. */
class SelectionViewModel @JvmOverloads constructor(
    application: Application,
    private val source: ImageSource = ContentImageReader(application.contentResolver),
) : AndroidViewModel(application) {
    private val machine = SelectionMachine<ImagePreview>()
    private var reading: Job? = null
    var selectionRevision by mutableStateOf(0L)
        private set
    var state by mutableStateOf<SelectionState<ImagePreview>>(SelectionState.Empty)
        private set

    fun select(uri: Uri?) {
        if (uri == null) { machine.cancelPicker(); return }
        read(uri, replacement = true)
    }

    private fun read(uri: Uri, replacement: Boolean) {
        if (replacement) selectionRevision++
        reading?.cancel()
        val request = machine.begin()
        state = machine.state
        reading = viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) { source.read(uri) }
                machine.complete(request, preview)
            } catch (error: CancellationException) { throw error
            } catch (error: ImageSelectionException) { machine.fail(request, error.issue)
            } catch (_: Exception) { machine.fail(request, ImageIssue.PROVIDER_FAILURE) }
            state = machine.state
        }
    }

    fun clear() {
        selectionRevision++
        reading?.cancel()
        machine.clear()
        state = machine.state
    }

    /** Reopen a granted URI; never silently trust a preview after returning to the app. */
    fun revalidate() {
        val selected = state as? SelectionState.Ready ?: return
        read(selected.value.image.uri, replacement = false)
    }
}
