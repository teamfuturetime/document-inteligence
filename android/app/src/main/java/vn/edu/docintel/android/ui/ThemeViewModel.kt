package vn.edu.docintel.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ThemePreferenceState(
    val preference: ThemePreference = ThemePreference.SYSTEM,
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val issue: ThemePreferenceIssue? = null,
)

class ThemeViewModel(
    private val repository: ThemePreferenceRepository,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    var state by mutableStateOf(ThemePreferenceState())
        private set

    init {
        viewModelScope.launch {
            val read = withContext(io) { repository.load() }
            state = ThemePreferenceState(read.preference, loaded = true, issue = read.issue)
        }
    }

    fun select(preference: ThemePreference) {
        if (!state.loaded || state.saving) return
        state = state.copy(saving = true)
        viewModelScope.launch {
            val saved = withContext(io) { repository.save(preference) }
            // Never advertise durability after a failed write. The safe runtime
            // fallback is System; UI explains that an older value may return.
            state = ThemePreferenceState(
                if (saved) preference else ThemePreference.SYSTEM,
                loaded = true,
                issue = if (saved) null else ThemePreferenceIssue.WRITE,
            )
        }
    }

    class Factory(context: Context) : ViewModelProvider.Factory {
        private val files = context.applicationContext.filesDir
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass == ThemeViewModel::class.java)
            @Suppress("UNCHECKED_CAST")
            return ThemeViewModel(ThemePreferenceRepository(FileThemePreferenceStorage(files))) as T
        }
    }
}
