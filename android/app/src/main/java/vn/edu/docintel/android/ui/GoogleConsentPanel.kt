package vn.edu.docintel.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.edu.docintel.android.R
import vn.edu.docintel.android.session.RecognitionProvider
import vn.edu.docintel.android.upload.ConsentContext
import vn.edu.docintel.android.upload.UploadConsent

/** Consent UI only: an affirmative action prepares state, never performs network IO. */
@Composable
fun GoogleConsentPanel(context: ConsentContext, available: Boolean, model: String?,
    onProvider: (RecognitionProvider) -> Unit, onPrepared: (UploadConsent) -> Unit,
    choicesEnabled: Boolean = true, onClear: () -> Unit = {}, localProfile: String? = null) {
    var dialog by remember(context, available) { mutableStateOf(false) }
    var rights by remember(context, available) { mutableStateOf(false) }
    var send by remember(context, available) { mutableStateOf(false) }
    var prepared by remember(context, available) { mutableStateOf(false) }
    var approval by remember(context, available) { mutableStateOf<UploadConsent?>(null) }
    val dialogConsent = approval
    DisposableEffect(context, available) { onDispose { approval?.revoke() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        approval?.revoke(); approval = null; dialog = false; rights = false; send = false; prepared = false; onClear()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(context.provider == RecognitionProvider.LOCAL, { if (context.provider != RecognitionProvider.LOCAL) onProvider(RecognitionProvider.LOCAL) },
            label = { Text(stringResource(R.string.local_provider_label,
                localEngineName(vn.edu.docintel.android.recognition.LocalEngine.fromMetadata(localProfile)))) }, enabled = choicesEnabled)
        if (context.kind == "hoa_don") {
            FilterChip(context.provider == RecognitionProvider.GOOGLE, { if (context.provider != RecognitionProvider.GOOGLE) onProvider(RecognitionProvider.GOOGLE) },
                label = { Text(stringResource(R.string.provider_google)) }, enabled = choicesEnabled)
            if (context.provider == RecognitionProvider.GOOGLE) {
                model?.let { Text(stringResource(R.string.google_model, it)) }
                Text(stringResource(if (available) R.string.google_available else R.string.google_unavailable))
                Text(stringResource(R.string.google_transport_pending))
                Button(onClick = { approval?.revoke(); approval = null; onClear(); approval = UploadConsent(context); prepared = false; dialog = true; rights = false; send = false }, enabled = available) {
                    Text(stringResource(R.string.google_prepare))
                }
                if (prepared) Text(stringResource(R.string.google_prepared))
            }
        }
    }
    if (dialog && available) AlertDialog(
        onDismissRequest = { approval?.revoke(); approval = null; dialog = false; rights = false; send = false },
        title = { Text(stringResource(R.string.google_consent_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.google_warning))
            Row(Modifier.toggleable(rights, role = Role.Checkbox, onValueChange = { rights = it })) { Checkbox(rights, null); Text(stringResource(R.string.google_rights)) }
            Row(Modifier.toggleable(send, role = Role.Checkbox, onValueChange = { send = it })) { Checkbox(send, null); Text(stringResource(R.string.google_send)) }
        } },
        confirmButton = { TextButton(enabled = rights && send, onClick = {
            val consent = dialogConsent
            if (consent != null && consent === approval) {
                consent.rights = rights; consent.send = send
                if (consent.approve()) { onPrepared(consent); prepared = true }
            }
            dialog = false
        }) { Text(stringResource(R.string.google_accept)) } },
        dismissButton = { TextButton(onClick = { approval?.revoke(); approval = null; dialog = false; rights = false; send = false }) { Text(stringResource(R.string.google_decline)) } },
    )
}
