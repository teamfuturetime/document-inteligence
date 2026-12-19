package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R

@Composable
fun ThemePreferenceControl(state: ThemePreferenceState, onSelect: (ThemePreference) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Derived from the actual Material scheme, not merely the selected label.
    val resolved = stringResource(if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
        R.string.theme_using_dark else R.string.theme_using_light)
    Column {
        TextButton(onClick = { expanded = true }, enabled = state.loaded && !state.saving,
            modifier = Modifier.testTag("theme-selector").semantics { stateDescription = resolved }) {
            Text(stringResource(R.string.theme_action, stringResource(label(state.preference))))
        }
        if (state.saving) Text(stringResource(R.string.theme_saving))
        state.issue?.let { issue ->
            Text(stringResource(when (issue) {
                ThemePreferenceIssue.INVALID_VALUE -> R.string.theme_invalid
                ThemePreferenceIssue.READ -> R.string.theme_read_failed
                ThemePreferenceIssue.WRITE -> R.string.theme_write_failed
            }), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("theme-storage-error").semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
    if (expanded) {
        AlertDialog(onDismissRequest = { expanded = false },
            title = { Text(stringResource(R.string.theme_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    for (choice in ThemePreference.entries) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = state.preference == choice, role = Role.RadioButton,
                                enabled = !state.saving, onClick = { expanded = false; onSelect(choice) })
                            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = state.preference == choice, onClick = null, enabled = !state.saving)
                            Text(stringResource(label(choice)), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.close_action)) } },
        )
    }
}

private fun label(choice: ThemePreference): Int = when (choice) {
    ThemePreference.SYSTEM -> R.string.theme_system
    ThemePreference.LIGHT -> R.string.theme_light
    ThemePreference.DARK -> R.string.theme_dark
}
