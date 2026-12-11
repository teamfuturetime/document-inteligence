package vn.edu.docintel.android.acceptance

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.runner.AndroidJUnitRunner
import org.json.JSONObject
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.selection.SelectionState
import vn.edu.docintel.android.selection.SelectionViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel
import vn.edu.docintel.android.upload.AndroidUploadGateway
import vn.edu.docintel.android.upload.DocumentValue
import vn.edu.docintel.android.upload.UploadOperation
import vn.edu.docintel.android.upload.UploadPhase
import vn.edu.docintel.android.upload.UploadViewModel

/** Two independent instrumentation processes, separated by a host force-stop.
 * prepare deliberately stays alive; the host must kill it only after READY, then invoke verify.
 * This opt-in probe is separate from JUnit pass counts and uses only disposable fixture accounts.
 */
class AcceptanceTestRunner : AndroidJUnitRunner() {
    private lateinit var arguments: Bundle
    private lateinit var activity: MainActivity
    private lateinit var session: SessionViewModel
    private lateinit var selection: SelectionViewModel
    private lateinit var upload: UploadViewModel
    private lateinit var review: ReviewViewModel

    override fun onCreate(arguments: Bundle?) {
        this.arguments = arguments ?: Bundle()
        super.onCreate(arguments)
    }

    override fun onStart() {
        if (arguments.getString("stage") == null) {
            super.onStart()
            return
        }
        try {
            check(Build.HARDWARE.contains("ranchu") && Build.VERSION.SDK_INT == 36) { "Dedicated API36 emulator required" }
            activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            runOnMainSync {
                val store = ViewModelProvider(activity)
                session = store[SessionViewModel::class.java]
                selection = store[SelectionViewModel::class.java]
                upload = store[UploadViewModel::class.java]
                review = store[ReviewViewModel::class.java]
            }
            when (arguments.getString("stage")) {
                "prepare" -> prepare()
                "verify" -> verifyFreshProcess()
                else -> error("Explicit stage=prepare or stage=verify required")
            }
        } catch (failure: Exception) {
            finish(Activity.RESULT_CANCELED, Bundle().apply { putString("failure", failure.javaClass.simpleName) })
        }
    }

    private fun await(timeout: Long = 15_000, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            runOnMainSync { ready = condition() }
            if (ready) return
            SystemClock.sleep(100)
        }
        error("Process-death probe setup timed out")
    }

    private fun prepare() {
        runOnMainSync { session.configure(ConnectionSettings("http://10.0.2.2:18098", "http://localhost:5173")) }
        await { session.state.verified }
        runOnMainSync { session.login("alpha", "synthetic-passphrase-96".toCharArray()) }
        await { session.state.ownerId != null }
        waitForIdleSync()
        runOnMainSync { selection.select(Uri.parse("content://vn.edu.docintel.android.test.images/invoice")) }
        await { selection.state is SelectionState.Ready }
        runOnMainSync {
            val client = checkNotNull(session.productClient())
            val image = (selection.state as SelectionState.Ready).value.image
            upload.start(UploadOperation(client.lease(), image, "hoa_don", "synthetic"),
                AndroidUploadGateway(targetContext.contentResolver, session.settings.endpoint(true), client))
        }
        await(90_000) { upload.state.phase == UploadPhase.SUCCEEDED && review.state.snapshot != null && !review.state.busy }
        var receipt = JSONObject()
        runOnMainSync {
            review.edit("seller_name", "Unsent process-death draft 100")
            check(review.state.draft["seller_name"]?.value == DocumentValue.Text("Unsent process-death draft 100"))
            check(session.state.ownerId != null && selection.state is SelectionState.Ready)
            val snapshot = checkNotNull(review.state.snapshot)
            receipt = JSONObject().put("stage", "READY").put("pid", Process.myPid())
                .put("document_id", snapshot.target.documentId).put("run_id", snapshot.target.runId)
                .put("revision", snapshot.revision).put("status", snapshot.status)
                .put("unsaved_draft", true).put("selected_uri_in_ram", true).put("authenticated", true)
        }
        targetContext.cacheDir.resolve("issue100-process-death.json").writeText(receipt.toString())
        sendStatus(1, Bundle().apply { putString("stage", "READY") })
        // A host must observe READY and unchanged backend state before killing this process.
        SystemClock.sleep(60_000)
        error("Host did not force-stop the prepared process")
    }

    private fun verifyFreshProcess() {
        val previousPid = arguments.getString("previous_pid")?.toIntOrNull() ?: error("previous_pid required")
        check(previousPid != Process.myPid()) { "The process was not replaced" }
        runOnMainSync {
            check(!session.state.configured && !session.state.verified && session.state.ownerId == null)
            check(session.productClient() == null && session.settings == ConnectionSettings.defaults(true))
            check(selection.state is SelectionState.Empty)
            check(upload.state.phase == UploadPhase.EMPTY && upload.state.result == null && !upload.state.canRetry)
            check(review.state.snapshot == null && review.state.draft.isEmpty() && review.state.comparison == null)
            check(!review.state.accessVerified && review.state.exported == null && review.prepareExport() == null)
        }
        val receipt = JSONObject().put("stage", "VERIFIED").put("previous_pid", previousPid).put("pid", Process.myPid())
            .put("session_cleared", true).put("selection_cleared", true).put("upload_cleared", true)
            .put("review_draft_cleared", true).put("export_unavailable", true)
        targetContext.cacheDir.resolve("issue100-process-death-verified.json").writeText(receipt.toString())
        finish(Activity.RESULT_OK, Bundle().apply { putString("stage", "VERIFIED") })
    }
}
