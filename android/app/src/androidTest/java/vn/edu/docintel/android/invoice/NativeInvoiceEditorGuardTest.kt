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

class NativeInvoiceEditorGuardTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val bounded = org.junit.rules.RuleChain.outerRule(org.junit.rules.Timeout.seconds(120)).around(compose)
    private val id = "8".repeat(32)
    private val base get() = InstrumentationRegistry.getArguments().getString("invoiceProofBaseUrl")
        ?: "http://10.0.2.2:18189"

    private fun stats(): JSONObject {
        val url = URL("$base/__library/stats").openConnection()
        url.connectTimeout = 5000
        url.readTimeout = 5000
        return url.getInputStream().bufferedReader().use { JSONObject(it.readText()) }
    }

    @Test fun tableOnlyDraftUsesUnsavedGuardAndSurvivesRecreationWithoutWriting() {
        compose.invoiceEditorProfile()
        val provider = ViewModelProvider(compose.activity)
        val session = provider[SessionViewModel::class.java]
        val library = provider[LibraryViewModel::class.java]
        val review = provider[ReviewViewModel::class.java]
        val before = stats()
        if(InstrumentationRegistry.getArguments().getString("editorTheme")=="dark") {
            compose.runOnUiThread {provider[vn.edu.docintel.android.ui.ThemeViewModel::class.java].select(vn.edu.docintel.android.ui.ThemePreference.DARK)}
        }
        compose.runOnUiThread { session.configure(ConnectionSettings(base, "http://localhost:5173")) }
        compose.waitUntil(20_000) { session.state.verified && !session.state.busy }
        compose.runOnUiThread { session.login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { library.state.page?.items?.any { it.documentId == id } == true }
        compose.onNodeWithTag("library-open-$id").performScrollTo().performClick()
        compose.waitUntil(20_000) { review.state.snapshot?.invoice != null && !review.state.busy }
        val row=review.state.snapshot!!.invoice!!.rows.first().rowId
        compose.onNodeWithTag("edit-invoice:$row:quantity").performScrollTo().performClick().performTextReplacement("1.5")
        compose.onNodeWithTag("edit-invoice:$row:quantity").assertIsDisplayed()
        if(InstrumentationRegistry.getArguments().getString("requireIme")=="true") compose.waitUntil(10000) { androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true }
        compose.onNodeWithTag("edit-invoice:$row:quantity").assertIsDisplayed()
        compose.runOnIdle {
            val view=compose.activity.window.decorView
            val image=android.graphics.Bitmap.createBitmap(view.width,view.height,android.graphics.Bitmap.Config.ARGB_8888)
            try {view.draw(android.graphics.Canvas(image));compose.activity.cacheDir.resolve("invoice-editor-main.png").outputStream().use{image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
            assertTrue(review.state.dirty)
        }
        compose.onNodeWithText(compose.activity.getString(R.string.library_return_upload)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.unsaved_continue)).performClick()
        compose.runOnIdle {assertTrue(review.state.dirty)}
        val draft=review.state.invoiceDraft
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20000){session.state.verified && review.state.accessVerified}
        compose.runOnIdle {assertEquals(draft,review.state.invoiceDraft)}
        compose.onNodeWithText(compose.activity.getString(R.string.library_return_upload)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.unsaved_leave)).performClick()
        compose.waitUntil(20000){library.state.selected==null}
        compose.runOnIdle {assertFalse(review.state.dirty)}
        val after = stats()
        for (key in listOf("documents", "runs", "revisions", "events", "document_writes")) {
            assertEquals(key, before.getInt(key), after.getInt(key))
        }
        compose.runOnIdle { session.logout() }
    }
}
