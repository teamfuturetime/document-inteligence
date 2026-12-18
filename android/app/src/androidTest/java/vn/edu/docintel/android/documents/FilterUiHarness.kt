package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import vn.edu.docintel.android.MainActivity
import vn.edu.docintel.android.review.ReviewViewModel
import vn.edu.docintel.android.session.ConnectionSettings
import vn.edu.docintel.android.session.SessionViewModel

/** Only test fault controls; never a product client or an OCR provider. */
internal fun filterFixture(operation: String? = null): JSONObject {
    val path = if (operation == null) "state" else operation
    val connection = URL("$libraryProofBase/__filters/$path").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5000; connection.readTimeout = 5000
        if (operation != null) { connection.requestMethod = "POST"; connection.doOutput = true }
        assertEquals(200, connection.responseCode)
        return connection.inputStream.use { JSONObject(String(it.readBytes(), Charsets.UTF_8)) }
    } finally { connection.disconnect() }
}

internal class FilterUiHarness(val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    fun <T> main(action: () -> T): T {
        var result: Result<T>? = null
        compose.runOnUiThread { result = runCatching(action) }
        return checkNotNull(result).getOrThrow()
    }
    fun session(): SessionViewModel = ViewModelProvider(compose.activity)[SessionViewModel::class.java]
    fun library(): LibraryViewModel = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
    fun review(): ReviewViewModel = ViewModelProvider(compose.activity)[ReviewViewModel::class.java]
    fun state() = main { library().state }
    fun reviewState() = main { review().state }
    fun sessionState() = main { session().state }
    fun ready(predicate: (LibraryUiState) -> Boolean = { true }) {
        try {
            compose.waitUntil(20_000) { state().let { it.phase == LibraryPhase.READY && predicate(it) } }
        } catch (failure: Exception) {
            val current = state()
            throw AssertionError("phase=${current.phase}, query=${current.request}, issue=${current.issue}, fixture=${filterFixture()}", failure)
        }
    }
    fun login() {
        filterFixture("restore"); filterFixture("reset")
        main { session().configure(ConnectionSettings(libraryProofBase, "http://localhost:5173")) }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy }
        main { session().login("alpha", "synthetic-passphrase-96".toCharArray()) }
        compose.waitUntil(20_000) { sessionState().ownerId != null && !sessionState().busy && state().phase == LibraryPhase.READY }
    }
    fun choose(tag: String) {
        // Scroll the vertical group into view before its horizontal chip. The nearest
        // scroll ancestor alone can expose an offscreen semantic node without a tap target.
        compose.onNodeWithContentDescription(if (tag.contains("-type-")) "Loại tài liệu" else "Trạng thái OCR").performScrollTo()
        compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed().performClick()
    }
    fun logout() {
        filterFixture("release"); filterFixture("restore"); filterFixture("reset")
        main { review().discard(); session().logout() }
        compose.waitUntil(20_000) { sessionState().verified && !sessionState().busy && sessionState().ownerId == null }
    }
}
