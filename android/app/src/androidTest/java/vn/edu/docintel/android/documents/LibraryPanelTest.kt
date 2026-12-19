package vn.edu.docintel.android.documents

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import vn.edu.docintel.android.ui.DocumentIntelligenceTheme
import vn.edu.docintel.android.ui.LibraryPanel
import vn.edu.docintel.android.upload.ProductJson

/** Controlled Compose page state; this class does not claim native backend execution. */
class LibraryPanelTest {
    @get:Rule val compose = createComposeRule()
    private val row get() = LibrarySummary.fromWire(ProductJson.objectResponse(libraryWireRow().toString().toByteArray()))
    @Test fun labeledRowsAndPaginationDispatchOnlyTheirExplicitCallbacks() {
        val item = row; var opened: LibrarySummary? = null; var next = 0
        val page = LibraryPage(PageRequest(), 11, listOf(item))
        compose.setContent { DocumentIntelligenceTheme {
            LibraryPanel(LibraryUiState(LibraryPhase.READY, page = page), null, {}, {}, { next++ }, onOpen = { opened = it })
        } }
        compose.onNodeWithText(item.filename).assertExists()
        compose.onNodeWithTag("library-open-${item.documentId}").performClick()
        compose.runOnIdle { assertEquals(item, opened) }
        compose.onNodeWithText("Trang trước").assertIsNotEnabled()
        compose.onNodeWithText("Trang sau").performClick()
        compose.runOnIdle { assertEquals(1, next) }
    }
    @Test fun unsavedReviewLocksOpeningButDoesNotRemovePageNavigation() {
        val item = row; val page = LibraryPage(PageRequest(), 11, listOf(item))
        compose.setContent { DocumentIntelligenceTheme {
            LibraryPanel(LibraryUiState(LibraryPhase.READY, page = page), LibraryNavigationBlock.UNSAVED_REVIEW,
                {}, {}, {}, onOpen = { fail("Blocked navigation dispatched") })
        } }
        compose.onNodeWithTag("library-open-${item.documentId}").assertIsNotEnabled()
        compose.onNodeWithText("Trang sau").assertIsEnabled()
        compose.onNodeWithText("Có chỉnh sửa chưa lưu. Hãy lưu hoặc bỏ chỉnh sửa trước khi mở tài liệu khác.").assertExists()
    }
}
