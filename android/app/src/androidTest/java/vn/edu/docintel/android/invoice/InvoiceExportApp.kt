package vn.edu.docintel.android.invoice

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.R
import vn.edu.docintel.android.documents.LibraryViewModel
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Actual app session + Library + ReviewWorkspace, on the supplied synthetic HTTP backend. */
internal class InvoiceExportApp(private val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    fun <T> main(block: () -> T): T {
        var value: Any? = null
        compose.runOnUiThread { value = block() }
        @Suppress("UNCHECKED_CAST") return value as T
    }
    fun review() = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    fun session() = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    fun state() = main { review().state }
    fun open(documentId: String = "8".repeat(32)) {
        require(Regex("[0-9a-f]{32}").matches(documentId))
        val base = requireNotNull(InstrumentationRegistry.getArguments().getString("invoiceExportBaseUrl"))
        main { session().configure(ConnectionSettings(base, "http://localhost:5173")) }
        compose.waitUntil(15000) { main { session().state.verified && !session().state.busy } }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(15000) {
            main { ViewModelProvider(compose.activity)[LibraryViewModel::class.java].state.page != null }
        }
        fun page() = main { ViewModelProvider(compose.activity)[LibraryViewModel::class.java].state.page!! }
        while (page().items.none { it.documentId == documentId } && page().next != null) {
            val offset = page().request.offset
            compose.onNodeWithText(compose.activity.getString(R.string.library_next)).performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(15000) { main {
                ViewModelProvider(compose.activity)[LibraryViewModel::class.java].state.page?.request?.offset?.let { it > offset } == true
            } }
        }
        compose.onNodeWithTag("library-open-$documentId").performScrollTo().performClick()
        compose.waitUntil(15000) { state().snapshot?.target?.documentId == documentId && state().canExport }
    }
    fun export() = compose.onNodeWithTag("review-export").performScrollTo().assertIsEnabled().performClick()
    fun ready() { compose.waitUntil(15000) { state().accessVerified && !state().busy && !main { review().hasPendingExport } } }
    fun logout() {
        main { session().logout() }
        compose.waitUntil(15000) { state().snapshot == null && !state().busy }
    }
    fun capture(name: String) = main {
        require(Regex("[a-z-]+").matches(name))
        val view = compose.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            view.draw(android.graphics.Canvas(bitmap))
            compose.activity.cacheDir.resolve("export225-$name.png").outputStream().use {
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }
}
