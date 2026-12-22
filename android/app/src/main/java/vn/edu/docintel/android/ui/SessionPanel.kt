package vn.edu.docintel.android.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import vn.edu.docintel.android.AppVersion
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.session.verifiedDiagnostics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import vn.edu.docintel.android.R
import vn.edu.docintel.android.session.providersFor
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionIssue
import vn.edu.docintel.android.session.SessionViewModel

@Composable
fun SessionPanel(model: SessionViewModel = viewModel()) {
    val activity = LocalActivity.current
    var baseUrl by remember(model.settings) { mutableStateOf(model.settings.baseUrl) }
    var origin by remember(model.settings) { mutableStateOf(model.settings.loginOrigin) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showDiagnostics by remember(model) { mutableStateOf(false) }
    val state = model.state
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (model.state.configured && !model.state.busy) model.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        password = ""
        if (activity?.isChangingConfigurations != true) model.background()
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.connection_title), Modifier.semantics { heading() })
            Text(stringResource(R.string.connection_not_configured))
            OutlinedTextField(baseUrl, { baseUrl = it }, label = { Text(stringResource(R.string.backend_url)) },
                enabled = !state.busy, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(origin, { origin = it }, label = { Text(stringResource(R.string.login_origin)) },
                enabled = !state.busy, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Button(onClick = { password = ""; model.configure(ConnectionSettings(baseUrl, origin)) }, enabled = !state.busy) {
                Text(stringResource(R.string.connect_action))
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                if (state.busy) { CircularProgressIndicator(); Text(stringResource(R.string.session_checking)) }
                state.backend?.let {
                    LocalEngineProfile(it.providerMode)
                    Text(stringResource(if (it.ready) R.string.backend_ready else R.string.backend_not_ready))
                    Text(stringResource(if (it.ocrReady) R.string.ocr_ready else R.string.ocr_not_ready))
                    Text(stringResource(if (state.providersFor("hoa_don").google) R.string.google_available else R.string.google_unavailable))
                    it.geminiModel?.let { model -> Text(stringResource(R.string.google_model, model)) }
                }
                if (state.verified) Text(stringResource(if (state.ownerId != null) R.string.session_authenticated else R.string.session_anonymous))
                state.issue?.let { Text(stringResource(issueText(it))) }
            }
            TextButton(onClick = { showDiagnostics = true }, modifier = Modifier.testTag("diagnostics-open")) {
                Text(stringResource(R.string.diagnostics_open))
            }
            if (state.configured) {
                OutlinedTextField(username, { username = it }, label = { Text(stringResource(R.string.username)) },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.password)) },
                    singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Button(onClick = {
                    val secret = password.toCharArray(); password = ""; model.login(username, secret)
                }, enabled = !state.busy && username.isNotBlank() && password.isNotEmpty()) {
                    Text(stringResource(R.string.login_action))
                }
                if (state.ownerId != null && state.verified) {
                    Button(onClick = model::logout, enabled = !state.busy) { Text(stringResource(R.string.logout_action)) }
                }
                TextButton(onClick = model::refresh, enabled = !state.busy) { Text(stringResource(R.string.refresh_session)) }
                TextButton(onClick = model::disconnect) { Text(stringResource(R.string.disconnect_action)) }
            }
            if (state.busy) TextButton(onClick = model::cancel) { Text(stringResource(R.string.cancel_session)) }
        }
    }
    if (showDiagnostics) ConnectionDiagnosticsScreen(
        snapshot = state.verifiedDiagnostics(),
        appVersion = AppVersion(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE).display,
        configured = state.configured, checking = state.busy,
        onRefresh = model::refresh, onClose = { showDiagnostics = false },
    )
}

private fun issueText(issue: SessionIssue) = when (issue) {
    SessionIssue.CONFIGURATION -> R.string.session_bad_configuration
    SessionIssue.CREDENTIALS -> R.string.session_bad_credentials
    SessionIssue.UNAUTHORIZED -> R.string.session_unauthorized
    SessionIssue.FORBIDDEN -> R.string.session_forbidden
    SessionIssue.CONNECTION -> R.string.session_connection_error
    SessionIssue.SESSION_REQUIRED -> R.string.session_profile_required
    SessionIssue.LOGOUT_UNCONFIRMED -> R.string.session_logout_unconfirmed
}
