package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

class NativeInvoiceLibraryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val id = "8".repeat(32)
    private val base get() = InstrumentationRegistry.getArguments().getString("invoiceProofBaseUrl")
        ?: "http://10.0.2.2:18189"

    private fun stats(): JSONObject {
        val url = URL("$base/__library/stats").openConnection()
        url.connectTimeout = 5000
        url.readTimeout = 5000
        return url.getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }

    @Test fun openV2FromLibraryAndRecreateWithoutWriting() {
        val provider = ViewModelProvider(compose.activity)
        val session = provider[SessionViewModel::class.java]
        val library = provider[LibraryViewModel::class.java]
        val review = provider[ReviewViewModel::class.java]
        val before = stats()
        compose.runOnIdle { session.configure(ConnectionSettings(base, "http://localhost:5173")) }
        compose.waitUntil(20_000) { session.state.verified && !session.state.busy }
        compose.runOnIdle { session.login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { library.state.page?.items?.any { it.documentId == id } == true }
        compose.onNodeWithTag("library-open-$id").performScrollTo().performClick()
        compose.waitUntil(20_000) { review.state.snapshot?.invoice != null && !review.state.busy }
        val title = compose.activity.getString(R.string.invoice_v2_title)
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        // #225 exposes export too; merely browsing must not activate any action.
        compose.onNodeWithTag("review-confirm").assertExists()
        compose.onNodeWithTag("review-save").assertIsNotEnabled()
        compose.onNodeWithTag("review-export").assertExists()
        compose.runOnIdle {
            assertTrue(review.state.canExport)
            assertFalse(review.hasPendingExport)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) { session.state.verified && review.state.snapshot?.invoice != null && !review.state.busy }
        compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        val after = stats()
        for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) {
            assertEquals(key, before.getInt(key), after.getInt(key))
        }
        compose.runOnIdle { session.logout() }
    }
}
