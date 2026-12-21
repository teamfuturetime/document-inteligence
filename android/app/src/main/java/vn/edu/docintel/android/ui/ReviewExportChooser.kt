package vn.edu.docintel.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import vn.edu.docintel.android.review.AndroidExportDestination
import vn.edu.docintel.android.review.ReviewViewModel

/** Each system result callback closes over its own operation, including across recreation. */
@Composable
internal fun ReviewExportChooser(model: ReviewViewModel, revalidateOwner: () -> Unit) {
    val request = model.exportRequest ?: return
    val resolver = LocalContext.current.contentResolver
    key(request.id) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            model.acceptExportResult(request.id, uri?.let { AndroidExportDestination(resolver, it) }, revalidateOwner)
        }
        LaunchedEffect(request.id, model.exportLaunchId) {
            val filename = request.filename
            if (model.exportLaunchId == request.id && filename != null && model.markExportLaunched(request.id)) {
                try { launcher.launch(filename) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: RuntimeException) { model.exportLaunchFailed(request.id) }
            }
        }
    }
}
