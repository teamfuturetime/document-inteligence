package vn.edu.docintel.android.documents

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.LibraryPanel

/** Controlled presentation states, distinct from real TCP acceptance. */
class LibraryFilteredPanelTest {
    @get:Rule val compose = createComposeRule()
    private val filters = DocumentFilters(LibraryDocumentType.APPLICATION, LibraryStatus.SUCCEEDED)
    @Test fun filteredEmptyHasAnExplicitClearActionAndNoInventedPages() {
        var changed: DocumentFilters? = null
        val request = PageRequest(filters = filters)
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            LibraryPanel(LibraryUiState(LibraryPhase.READY, request, LibraryPage(request, 0, emptyList())),
                null, {}, {}, {}, { changed = it }, onOpen = {})
        } } }
        compose.onNodeWithText("Không có tài liệu khớp với bộ lọc đang chọn.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Trang sau").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("library-filter-clear").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(DocumentFilters(), changed) }
    }
    @Test fun failedFilteredReadKeepsSelectionAndRequiresAnExplicitRetry() {
        var retries = 0
        compose.setContent { DocumentIntelligenceTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            LibraryPanel(LibraryUiState(LibraryPhase.ERROR, PageRequest(filters = filters),
                issue = LibraryIssue.CONNECTION_OR_CONTRACT), null, { retries++ }, {}, {}, {}, onOpen = {})
        } } }
        compose.onNodeWithTag("library-filter-type-don_de_nghi").assertIsSelected()
        compose.onNodeWithTag("library-filter-status-succeeded").assertIsSelected()
        compose.runOnIdle { assertEquals(0, retries) }
        compose.onNodeWithText("Làm mới danh sách").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
    }
}
