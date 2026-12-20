package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.history.*

/** Metadata only. Incremental local rendering keeps large histories from filling Compose at once. */
@Composable
fun HistoryPanel(state: HistoryUiState, onOpen: () -> Unit, onClose: () -> Unit, onRefresh: () -> Unit) {
    if (state.target == null) return
    Column(Modifier.fillMaxWidth().testTag("history-panel"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.history_title), Modifier.semantics { heading() })
        Text(stringResource(R.string.history_readonly))
        if (!state.open) {
            TextButton(onOpen, Modifier.testTag("history-open"), enabled = state.phase != HistoryPhase.PAUSED) { Text(stringResource(R.string.history_open)) }
        } else {
            TextButton(onClose, Modifier.testTag("history-close")) { Text(stringResource(R.string.history_close)) }
            TextButton(onRefresh, Modifier.testTag("history-refresh"), enabled = state.phase !in setOf(HistoryPhase.LOADING, HistoryPhase.PAUSED)) { Text(stringResource(R.string.history_refresh)) }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                when (state.phase) {
                    HistoryPhase.LOADING -> { CircularProgressIndicator(); Text(stringResource(R.string.history_loading)) }
                    HistoryPhase.PAUSED -> Text(stringResource(R.string.history_paused))
                    else -> Unit
                }
                state.issue?.let { Text(stringResource(when (it) {
                    HistoryIssue.AUTHENTICATION -> R.string.library_error_auth
                    HistoryIssue.NOT_FOUND -> R.string.library_error_missing
                    HistoryIssue.TIMEOUT -> R.string.library_error_timeout
                    else -> R.string.history_error
                }), color = MaterialTheme.colorScheme.error) }
            }
            state.snapshot?.takeIf { it.target == state.target }?.let { snapshot ->
                var runCount by remember(snapshot.target) { mutableIntStateOf(10) }
                var eventCount by remember(snapshot.target) { mutableIntStateOf(20) }
                Text(stringResource(R.string.history_runs), Modifier.semantics { heading() })
                if (snapshot.runs.isEmpty()) Text(stringResource(R.string.history_no_runs))
                snapshot.runs.take(runCount).forEach { run ->
                    Card(Modifier.fillMaxWidth().testTag("history-run-${run.runId}")) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.history_run_id, run.runId))
                            Text(stringResource(HistoryLabels.status(run.status)))
                            run.recognition?.let { RunRecognitionPanel(it) }
                            if (snapshot.isLatest(run)) Text(stringResource(R.string.history_latest), Modifier.testTag("history-latest-${run.runId}"))
                            Text(stringResource(R.string.history_created, run.created.display))
                            run.finished?.let { Text(stringResource(R.string.history_finished, it.display)) }
                        }
                    }
                }
                if (snapshot.runs.size > runCount) TextButton({ runCount += 10 }, Modifier.testTag("history-more-runs")) { Text(stringResource(R.string.history_more_runs)) }
                Text(stringResource(R.string.history_events), Modifier.semantics { heading() })
                if (snapshot.events.isEmpty()) Text(stringResource(R.string.history_no_events))
                snapshot.events.take(eventCount).forEachIndexed { index, event ->
                    Card(Modifier.fillMaxWidth().testTag("history-event-$index")) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(HistoryLabels.action(event.action)))
                            Text(event.occurred.display)
                            Text(stringResource(R.string.history_run_id, event.runId))
                            event.revision?.let { Text(stringResource(R.string.history_revision, it)) }
                        }
                    }
                }
                if (snapshot.events.size > eventCount) TextButton({ eventCount += 20 }, Modifier.testTag("history-more-events")) { Text(stringResource(R.string.history_more_events)) }
            }
        }
    }
}
