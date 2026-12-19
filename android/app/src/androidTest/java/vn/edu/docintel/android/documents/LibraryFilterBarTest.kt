package vn.edu.docintel.android.documents

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.LibraryFilterBar

/** Controlled Compose selections; no backend/native OCR claim. */
class LibraryFilterBarTest {
    @get:Rule val compose = createComposeRule()
    @Test fun narrowLayoutCanReachBothFilterGroupsAndClearTheirCombinedSelection() {
        var latest = DocumentFilters()
        compose.setContent { DocumentIntelligenceTheme {
            val value = remember { mutableStateOf(DocumentFilters()) }
            Column(Modifier.width(320.dp)) { LibraryFilterBar(value.value) { value.value = it; latest = it } }
        } }
        compose.onNodeWithTag("library-filter-type-don_de_nghi").performScrollTo().performClick()
        compose.onNodeWithTag("library-filter-status-unavailable").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(DocumentFilters(LibraryDocumentType.APPLICATION, LibraryStatus.UNAVAILABLE), latest) }
        compose.onNodeWithTag("library-filter-status-unavailable").assertIsSelected()
        compose.onNodeWithTag("library-filter-clear").performClick()
        compose.runOnIdle { assertFalse(latest.active) }
        compose.onNodeWithTag("library-filter-clear").assertDoesNotExist()
    }
    @Test fun disabledControlsCannotDispatchAContextChange() {
        compose.setContent { DocumentIntelligenceTheme {
            LibraryFilterBar(DocumentFilters(status = LibraryStatus.QUEUED), enabled = false) { fail("Disabled filter dispatched") }
        } }
        compose.onNodeWithTag("library-filter-type-all").assertIsNotEnabled()
        compose.onNodeWithTag("library-filter-status-queued").assertIsNotEnabled()
        compose.onNodeWithTag("library-filter-clear").assertIsNotEnabled()
    }
}
