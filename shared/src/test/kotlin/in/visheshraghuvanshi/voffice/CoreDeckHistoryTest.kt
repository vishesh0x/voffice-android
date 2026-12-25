package `in`.visheshraghuvanshi.voffice

import `in`.visheshraghuvanshi.voffice.office.CoreDeckHistory
import `in`.visheshraghuvanshi.voffice.office.CoreEditFlags
import `in`.visheshraghuvanshi.voffice.office.DeckEditPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake core DeckEdit: state string, own undo stacks, pause counter. */
private class FakeDeckEdit : DeckEditPort {
    var state = "a"
    var pauses = 0
    private val undos = ArrayDeque<String>()
    private val redos = ArrayDeque<String>()
    override var version: Long = 0
    override val canUndo: Boolean get() = undos.isNotEmpty()
    override val canRedo: Boolean get() = redos.isNotEmpty()

    fun apply(next: String) {
        undos.addLast(state); redos.clear(); state = next; version++
    }

    override fun undo(): Boolean {
        val prev = undos.removeLastOrNull() ?: return false
        redos.addLast(state); state = prev; version++
        return true
    }

    override fun redo(): Boolean {
        val next = redos.removeLastOrNull() ?: return false
        undos.addLast(state); state = next; version++
        return true
    }

    override fun pause() { pauses++ }
    override fun bytes(name: String): ByteArray = state.toByteArray()
}

class CoreDeckHistoryTest {
    @Test fun flagDefaultsOff() {
        assertFalse(CoreEditFlags.deckHistory)
    }

    @Test fun undoRedoSyncRenderingCopy() {
        val fake = FakeDeckEdit()
        var rendered = ""
        val h = CoreDeckHistory(fake, "deck.pptx") { rendered = String(it) }
        assertFalse(h.canUndo)
        fake.apply("b"); h.sync()
        assertEquals("b", rendered)
        assertTrue(h.canUndo)
        fake.apply("c"); h.sync()
        assertTrue(h.undo()); assertEquals("b", rendered)
        assertTrue(h.undo()); assertEquals("a", rendered)
        assertFalse(h.undo())
        assertTrue(h.redo()); assertEquals("b", rendered)
        assertTrue(h.canRedo)
    }

    @Test fun recordPausesOnlyNonTyping() {
        val fake = FakeDeckEdit()
        val h = CoreDeckHistory(fake, "deck.pptx") {}
        h.record(typing = true)
        assertEquals(0, fake.pauses)
        h.record(typing = false)
        assertEquals(1, fake.pauses)
    }

    @Test fun versionRepublishesAfterUndo() {
        val fake = FakeDeckEdit()
        val h = CoreDeckHistory(fake, "deck.pptx") {}
        fake.apply("b"); h.sync()
        val v = h.version
        assertTrue(h.undo())
        assertTrue(h.version > v)
    }
}
