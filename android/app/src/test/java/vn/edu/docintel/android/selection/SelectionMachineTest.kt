package vn.edu.docintel.android.selection

import org.junit.Assert.assertEquals
import org.junit.Test

class SelectionMachineTest {
    @Test fun cancelKeepsSelectionOrEmptyState() {
        val m = SelectionMachine<String>()
        m.cancelPicker()
        assertEquals(SelectionState.Empty, m.state)
        val id = m.begin()
        m.complete(id, "first")
        m.cancelPicker()
        assertEquals(SelectionState.Ready("first"), m.state)
    }

    @Test fun replacementRemovesPreviousPreviewWhileReading() {
        val m = SelectionMachine<String>()
        m.complete(m.begin(), "first")
        m.begin()
        assertEquals(SelectionState.Reading, m.state)
    }

    @Test fun lateSuccessCannotOverwriteNewSelection() {
        val m = SelectionMachine<String>()
        val old = m.begin()
        val latest = m.begin()
        m.complete(latest, "second")
        m.complete(old, "first")
        assertEquals(SelectionState.Ready("second"), m.state)
    }

    @Test fun lateFailureCannotReplaceNewSelection() {
        val m = SelectionMachine<String>()
        val old = m.begin()
        m.complete(m.begin(), "second")
        m.fail(old, ImageIssue.PERMISSION_LOST)
        assertEquals(SelectionState.Ready("second"), m.state)
    }

    @Test fun clearInvalidatesPendingWork() {
        val m = SelectionMachine<String>()
        val id = m.begin()
        m.clear()
        m.complete(id, "late")
        m.fail(id, ImageIssue.UNREADABLE)
        assertEquals(SelectionState.Empty, m.state)
    }

    @Test fun currentFailureClearsReadableSelection() {
        val m = SelectionMachine<String>()
        m.complete(m.begin(), "first")
        m.fail(m.begin(), ImageIssue.PERMISSION_LOST)
        assertEquals(SelectionState.Failed(ImageIssue.PERMISSION_LOST), m.state)
    }
}
