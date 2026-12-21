package vn.edu.docintel.android.documents

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.review.*
import vn.edu.docintel.android.upload.DocumentValue

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryNavigationTest {
    @After fun resetMain() = Dispatchers.resetMain()
    @Test fun onlySafePersistedIdleContextAllowsDocumentSwitch() {
        assertNull(libraryNavigationBlock(ReviewUiState(), false))
        val dirty = ReviewUiState(draft = mapOf("seller_name" to ReviewDecision(true, DocumentValue.Missing)))
        assertEquals(LibraryNavigationBlock.UNSAVED_REVIEW, libraryNavigationBlock(dirty, false))
        assertEquals(LibraryNavigationBlock.REVIEW_BUSY, libraryNavigationBlock(dirty.copy(activity = ReviewActivity.SAVE), false))
        assertEquals(LibraryNavigationBlock.COMPARISON_REQUIRED, libraryNavigationBlock(dirty.copy(needsComparison = true), false))
        assertEquals(LibraryNavigationBlock.EXPORT_PENDING, libraryNavigationBlock(dirty, true))
        assertEquals(LibraryNavigationBlock.UPLOAD_BUSY, libraryNavigationBlock(ReviewUiState(), false, true))
    }
    @Test fun exportTicketIsObservableThroughTheWholeSystemChooserWindow() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val port = ReviewFake().apply { value = value.copy(status = "confirmed") }
        val model = ReviewViewModel()
        model.bind("A", port.value.target, port); advanceUntilIdle()
        assertFalse(model.hasPendingExport)
        assertNotNull(model.prepareExport()); assertTrue(model.hasPendingExport)
        model.pause(); assertTrue(model.hasPendingExport)
        model.acceptExportResult(model.exportRequest?.id ?: "consumed", null) { }
        assertFalse(model.hasPendingExport); assertEquals(0, port.exports)
        model.clear()
    }
}
