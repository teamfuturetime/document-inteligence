package vn.edu.docintel.android.acceptance

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.SessionViewModel

/** A retained review model can be verified before the new Activity renders its review form. */
internal fun AndroidComposeTestRule<*, MainActivity>.awaitReviewNode(
    tag: String,
    orientation: Int?,
    evidenceName: String,
) {
    val start = SystemClock.elapsedRealtime()
    val trace = JSONArray()
    var last = ""
    try {
        waitUntil(15_000) {
            var resumed = false
            var requestedOrientation = false
            var reviewVerified = false
            var sessionVerified = false
            var busy = false
            var stage = "absent"
            runOnUiThread {
                val monitor = ActivityLifecycleMonitorRegistry.getInstance()
                val active = monitor.getActivitiesInStage(Stage.RESUMED).filterIsInstance<MainActivity>().singleOrNull()
                resumed = active != null
                val latest = active ?: monitor.getActivitiesInStage(Stage.STARTED).filterIsInstance<MainActivity>().firstOrNull()
                    ?: monitor.getActivitiesInStage(Stage.CREATED).filterIsInstance<MainActivity>().firstOrNull()
                if (latest != null) {
                    stage = monitor.getLifecycleStageOf(latest).name
                    requestedOrientation = orientation == null || latest.resources.configuration.orientation == orientation
                    val store = ViewModelProvider(latest)
                    val session = store[SessionViewModel::class.java].state
                    sessionVerified = session.verified && session.ownerId != null
                    val review = store[ReviewViewModel::class.java].state
                    reviewVerified = review.accessVerified
                    busy = review.busy
                }
            }
            val count = onAllNodesWithTag(tag).fetchSemanticsNodes(atLeastOneRootRequired = false).size
            val sample = JSONObject().put("stage", stage).put("orientation_matches", requestedOrientation)
                .put("session_verified", sessionVerified).put("review_verified", reviewVerified)
                .put("busy", busy).put("nodes", count)
            val signature = sample.toString()
            if (signature != last) {
                trace.put(sample.put("elapsed_ms", SystemClock.elapsedRealtime() - start))
                last = signature
            }
            resumed && requestedOrientation && sessionVerified && reviewVerified && !busy && count == 1
        }
    } finally {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "issue122").apply { mkdirs() }
        File(directory, "$evidenceName-readiness.json").writeText(trace.toString(2), Charsets.UTF_8)
    }
}
