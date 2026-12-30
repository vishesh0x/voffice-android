package `in`.visheshraghuvanshi.voffice

import `in`.visheshraghuvanshi.voffice.office.DeckSnapshotHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorHistoryTest {
    @Test fun undoRedoRoundTrip() {
        var state = "a"
        val h = DeckSnapshotHistory(snapshot = { state.toByteArray() }, restore = { state = String(it) })
        assertFalse(h.canUndo)
        h.record(); state = "b"
        h.record(); state = "c"
        assertTrue(h.undo()); assertEquals("b", state)
        assertTrue(h.undo()); assertEquals("a", state)
        assertFalse(h.undo())
        assertTrue(h.redo()); assertEquals("b", state)
        assertTrue(h.canRedo)
    }

    @Test fun typingGroupsWithinWindow() {
        var state = "a"; var now = 0L
        val h = DeckSnapshotHistory(
            snapshot = { state.toByteArray() }, restore = { state = String(it) }, nowMs = { now },
        )
        h.record(typing = true); state = "ab"
        now = 500; h.record(typing = true); state = "abc"
        now = 3000; h.record(typing = true); state = "abcd"
        assertEquals(2, h.undoDepth)
        assertTrue(h.undo()); assertEquals("abc", state)
        assertTrue(h.undo()); assertEquals("a", state)
    }

    @Test fun newEditClearsRedoAndBudgetTrims() {
        var state = ByteArray(10)
        val h = DeckSnapshotHistory(
            snapshot = { state.copyOf() }, restore = { state = it }, maxSteps = 2, maxBytes = 25,
        )
        repeat(5) { h.record() }
        assertEquals(2, h.undoDepth)
        assertTrue(h.undo())
        assertTrue(h.canRedo)
        h.record()
        assertFalse(h.canRedo)
    }

    @Test fun nullSnapshotRecordsNothing() {
        val h = DeckSnapshotHistory<ByteArray>(snapshot = { null }, restore = {})
        h.record()
        assertFalse(h.canUndo)
        assertFalse(h.undo())
    }
}
