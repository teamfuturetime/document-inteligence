package vn.edu.docintel.android.ui

import org.junit.Assert.*
import org.junit.Test
import vn.edu.docintel.android.documents.libraryNavigationBlock
import vn.edu.docintel.android.documents.LibraryNavigationBlock
import vn.edu.docintel.android.documents.LibraryNavigationBlock.UNSAVED_REVIEW

class DraftExitTest {
    private var current = true
    private var block: LibraryNavigationBlock? = UNSAVED_REVIEW
    private val events = mutableListOf<String>()
    private val guard = DraftExit({ current }, { block }) { events.add("discard"); block = null }

    @Test fun dirtyCannotOverrideBusyConflictOrExport() {
        val dirty = vn.edu.docintel.android.review.ReviewUiState(draft = mapOf(
            "seller_name" to vn.edu.docintel.android.review.ReviewDecision(true, vn.edu.docintel.android.upload.DocumentValue.Missing)
        ))
        assertEquals(UNSAVED_REVIEW, libraryNavigationBlock(dirty, false))
        assertEquals(LibraryNavigationBlock.EXPORT_PENDING, libraryNavigationBlock(dirty, true))
        assertEquals(LibraryNavigationBlock.UPLOAD_BUSY, libraryNavigationBlock(dirty, false, uploadBusy = true))
        assertEquals(LibraryNavigationBlock.REPROCESS_PENDING, libraryNavigationBlock(dirty, false, reprocessPending = true))
        assertEquals(LibraryNavigationBlock.COMPARISON_REQUIRED, libraryNavigationBlock(dirty.copy(needsComparison = true), false))
        assertEquals(LibraryNavigationBlock.REVIEW_BUSY,
            libraryNavigationBlock(dirty.copy(activity = vn.edu.docintel.android.review.ReviewActivity.SAVE), false))
    }

    @Test fun cleanNeedsNoTicket() {
        block = null
        guard.request { events.add("back") }
        assertNull(guard.pending)
        assertEquals(listOf("back"), events)
    }

    @Test fun duplicateClicksAndOldCallbacksCannotReplaceOrRepeatNavigation() {
        guard.request { fail() }
        val old = guard.pending!!
        guard.cancel(old)
        guard.request { events.add("open") }
        val active = guard.pending!!
        guard.request { fail() }
        guard.accept(old)
        guard.cancel(old)
        assertTrue(events.isEmpty())
        assertSame(active, guard.pending)
        guard.accept(active)
        guard.accept(active)
        assertEquals(listOf("discard", "open"), events)
    }

    @Test fun changedOwnerOrDisposedCompositionRejectsOldCallbacks() {
        guard.request { fail() }
        val ticket = guard.pending!!
        current = false
        guard.accept(ticket)
        guard.request { fail() }
        assertNull(guard.pending)
        current = true
        guard.request { fail() }
        val next = guard.pending!!
        guard.dispose()
        guard.accept(next)
        guard.request { fail() }
        assertNull(guard.pending)
        assertTrue(events.isEmpty())
    }

    @Test fun hardBlocksWinEvenAfterPrompt() {
        for (gate in LibraryNavigationBlock.entries.filterNot { it == UNSAVED_REVIEW }) {
            block = UNSAVED_REVIEW
            guard.request { fail() }
            val ticket = guard.pending!!
            block = gate
            guard.accept(ticket)
            guard.request { fail() }
            assertNull(guard.pending)
            assertTrue(events.isEmpty())
        }
    }
}
