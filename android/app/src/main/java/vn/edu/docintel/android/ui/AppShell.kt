package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.AppVersion
import vn.edu.docintel.android.BuildConfig
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.upload.UploadViewModel
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.documents.*
import vn.edu.docintel.android.reprocess.*
import vn.edu.docintel.android.history.HistoryViewModel
import vn.edu.docintel.android.history.rememberHistoryState

@Composable
fun AppShell(themeState: ThemePreferenceState? = null, onThemeSelect: (ThemePreference) -> Unit = {}) {
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val session: SessionViewModel = viewModel()
    val selection: SelectionViewModel = viewModel()
    val upload: UploadViewModel = viewModel()
    val review: ReviewViewModel = viewModel()
    val library: LibraryViewModel = viewModel()
    val reprocess: ReprocessViewModel = viewModel()
    val history: HistoryViewModel = viewModel()
    val libraryState = rememberLibraryState(session, library)
    val libraryOwner = LibraryOwner(session.ownerRevision, session.settings.baseUrl)
    val originalLibraryTarget = retainedLibraryDocument(library, libraryOwner)
    val reprocessState = rememberReprocessState(session, originalLibraryTarget, reprocess)
    val reprocessSource = originalLibraryTarget?.let(ReprocessTarget::fromDocument)
    val libraryTarget = retainedReprocessDocument(reprocess, libraryOwner, reprocessSource) ?: originalLibraryTarget
    val reprocessLocked = reprocessLocksContext(reprocess, libraryOwner, reprocessSource)
    val baseBlock = libraryNavigationBlock(review.state, review.hasPendingExport, upload.state.busy)
    val block = libraryNavigationBlock(review.state, review.hasPendingExport, upload.state.busy, reprocessLocked)
    val liveBlock = { libraryNavigationBlock(review.state, review.hasPendingExport, upload.state.busy,
        reprocessLocksContext(reprocess, libraryOwner, reprocessSource)) }
    val mayNavigate = { liveBlock() == null }
    val exit = rememberDraftExit(session, review, library, selection, upload, liveBlock)
    val canPrompt = block == LibraryNavigationBlock.UNSAVED_REVIEW
    val mayReprocess = { session.state.verified && session.state.ownerId != null && !session.state.busy &&
        libraryNavigationBlock(review.state, review.hasPendingExport, upload.state.busy) == null }
    val visibleDocument = reprocessState.result ?: libraryState.selected
    val historyState = rememberHistoryState(session, libraryTarget ?: upload.state.result, history)
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.shell_intro), style = MaterialTheme.typography.bodyLarge)
            themeState?.let { ThemePreferenceControl(it, onThemeSelect) }
            SessionPanel(session)
            if (session.state.verified && session.state.ownerId != null) {
                LibraryPanel(libraryState, block, library::refresh, library::previous, library::next, onFilters = library::changeFilters,
                    allowDraftExit = canPrompt) { row -> exit.request { library.open(row, mayNavigate) } }
                LibraryDocumentPanel(libraryState.copy(selected = visibleDocument), block, { library.reloadSelected(mayNavigate) }, { exit.request { library.closeSelected(mayNavigate) } })
            }
            ReprocessPanel(reprocessState, ReprocessAdmission.ready(session.state.backend, visibleDocument?.documentType ?: "",
                visibleDocument?.let { ReprocessTarget.fromDocument(it).provider } ?: vn.edu.docintel.android.session.RecognitionProvider.LOCAL),
                visibleDocument?.terminal == true, baseBlock, { reprocess.prepare(mayReprocess) }, { reprocess.confirm(mayReprocess) },
                reprocess::dismissConfirmation, reprocess::recover, { reprocess.adoptLatest(mayReprocess) }, reprocess::cancel,
                onGoogleConfirm = { reprocess.confirmGoogle(true, mayReprocess) })
            UploadWorkspace(session, selection, upload, contextEnabled = libraryTarget == null && block == null && !library.state.opening,
                imageEnabled = libraryTarget == null && !library.state.opening && (block == null || canPrompt),
                onImageAction = exit::request)
            ReviewWorkspace(session, libraryTarget ?: upload.state.result, review, enabled = !library.state.opening && !reprocessLocked, readsEnabled = !reprocessLocked)
            HistoryPanel(historyState, history::open, history::close, history::refresh)
            Button(onClick = { showAbout = true }) { Text(stringResource(R.string.about_action)) }
        }
    }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(stringResource(R.string.about_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.about_description))
                    Text(stringResource(R.string.version_format, AppVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE).display))
                }
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) { Text(stringResource(R.string.close_action)) }
            },
        )
    }
}
