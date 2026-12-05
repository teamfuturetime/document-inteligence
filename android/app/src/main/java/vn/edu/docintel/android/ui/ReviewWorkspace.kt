package vn.edu.docintel.android.ui

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.IOException
import vn.edu.docintel.android.BuildConfig
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.ProductDocument

@Composable
fun ReviewWorkspace(session: SessionViewModel, document: ProductDocument?, model: ReviewViewModel) {
    val resolver = LocalContext.current.contentResolver
    val activity = LocalActivity.current
    val verified = session.state.verified && session.state.ownerId != null
    val target = document?.takeIf { it.status == "succeeded" }?.let { ReviewTarget(it.documentId, it.runId, it.sha256, it.documentType) }
    val key = "${session.ownerRevision}:${session.settings.baseUrl}:${target?.documentId}:${target?.runId}:${target?.inputSha256}"
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        model.exportTo(uri?.let { AndroidExportDestination(resolver, it) })
    }
    // While stopped, Compose may coalesce session false -> true before recomposing.
    // The model's paused gate must also trigger a verified bind/read after returning.
    LaunchedEffect(key, verified, model.state.accessVerified) {
        if (target == null) model.clear()
        else if (!verified) {
            if (model.isBoundTo(key)) model.pause() else model.clear()
        } else {
            val client = session.productClient()
            if (client != null) try {
                model.bind(key, target, AndroidReviewGateway(session.settings.endpoint(BuildConfig.DEBUG), client, client.lease(), target))
            } catch (_: IOException) { model.clear(); session.refresh() }
        }
    }
    LaunchedEffect(model.state.issue) {
        if (model.state.issue == ReviewIssue.AUTHENTICATION) session.refresh()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (activity?.isChangingConfigurations != true) model.pause() }
    // Gate synchronously, before effects: a previous owner's state never gets one frame in the new UI.
    if (verified && target != null && model.isBoundTo(key)) ReviewPanel(model) {
        model.prepareExport()?.let(launcher::launch)
    }
}
