package `in`.visheshraghuvanshi.voffice

import `in`.visheshraghuvanshi.voffice.office.*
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

    // Slide commands on a slide-name list; state is the joined names.
    var slides = mutableListOf("a", "b", "c")
    var at = 0
    private fun commit() { apply(slides.joinToString(",")) }
    override fun goSlide(index: Int) { at = index }
    override fun addSlide(layout: Int) { slides.add(at + 1, "new$layout"); at += 1; commit() }
    override fun duplicateSlide() { slides.add(at + 1, slides[at]); at += 1; commit() }
    override fun deleteSlide(): Boolean {
        if (slides.size < 2) return false
        slides.removeAt(at); commit(); return true
    }
    override fun moveSlide(from: Int, to: Int) { slides.add(to, slides.removeAt(from)); commit() }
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

    @Test fun slideCommandsSyncAndUndo() {
        val fake = FakeDeckEdit()
        var rendered = ""
        val h = CoreDeckHistory(fake, "deck.pptx") { rendered = String(it) }
        assertTrue(h.slide(DeckSlideCommand.Duplicate(0)))
        assertEquals("a,a,b,c", rendered)
        assertTrue(h.slide(DeckSlideCommand.Move(3, 0)))
        assertEquals("c,a,a,b", rendered)
        assertTrue(h.slide(DeckSlideCommand.Add(1, 2)))
        assertEquals("c,a,new2,a,b", rendered)
        assertTrue(h.slide(DeckSlideCommand.Delete(2)))
        assertEquals("c,a,a,b", rendered)
        assertTrue(h.undo()); assertEquals("c,a,new2,a,b", rendered)
        assertTrue(h.redo()); assertEquals("c,a,a,b", rendered)
        // The last slide cannot be deleted, and nothing syncs then.
        fake.slides = mutableListOf("only")
        assertFalse(h.slide(DeckSlideCommand.Delete(0)))
        assertEquals("c,a,a,b", rendered)
    }

    @Test fun versionRepublishesAfterUndo() {
        val fake = FakeDeckEdit()
        val h = CoreDeckHistory(fake, "deck.pptx") {}
        fake.apply("b"); h.sync()
        val v = h.version
        assertTrue(h.undo())
        assertTrue(h.version > v)
    }

    // ---- with the real library

    private fun corpus(name: String) = java.io.File(System.getProperty("corpus.dir") ?: "src/test/resources/corpus", name).readBytes()
    private fun titles(b: ByteArray, name: String): List<String> {
        val z = readZip(b.inputStream())
        val d = if (name.endsWith(".odp")) OdpDoc(z) else PptxDoc(z)
        return d.deck().slides.map { s -> s.shapes.joinToString("|") { sh -> sh.lines.joinToString(" ") { it.text } } }
    }

    @Test fun theCoreRunsSlideCommandsOnARealDeck() {
        for (name in listOf("launch.pptx", "launch.odp")) {
            val before = corpus(name)
            val was = titles(before, name)
            assertTrue(name, was.size > 1)
            assertEquals(name, listOf(was[0]) + was, titles(CoreDeck.run(before, name, DeckSlideCommand.Duplicate(0))!!, name))
            assertEquals(name, was.drop(1), titles(CoreDeck.run(before, name, DeckSlideCommand.Delete(0))!!, name))
            assertEquals(name, was.drop(1) + was[0], titles(CoreDeck.run(before, name, DeckSlideCommand.Move(0, was.size - 1))!!, name))
            assertEquals(name, was.size + 1, titles(CoreDeck.run(before, name, DeckSlideCommand.Add(0, 1))!!, name).size)
            // The last slide stays.
            var one = before
            repeat(was.size - 1) { one = CoreDeck.run(one, name, DeckSlideCommand.Delete(0))!! }
            assertEquals(name, null, CoreDeck.run(one, name, DeckSlideCommand.Delete(0)))
        }
        assertTrue(runCatching { CoreDeck.run(ByteArray(40), "bad.pptx", DeckSlideCommand.Delete(0)) }.isFailure)
    }

    @Test fun theRealHandleUndoesAndClosesWithItsHistory() {
        val name = "launch.pptx"
        var shown = corpus(name)
        val was = titles(shown, name)
        val handle = documents.core.DeckEditHandle.open(name, shown, null)
        CoreDeckHistory(handle, name) { shown = it }.use { h ->
            assertTrue(h.slide(DeckSlideCommand.Delete(0)))
            assertEquals(was.drop(1), titles(shown, name))
            assertTrue(h.undo())
            assertEquals(was, titles(shown, name))
            assertFalse(h.canUndo)
            assertTrue(h.redo())
            assertEquals(was.drop(1), titles(shown, name))
        }
        assertTrue("the handle is closed", runCatching { handle.version() }.isFailure)
    }

    /** One history for one deck: a command in the core and an edit on the DeckDoc undo in the order of the edits. */
    @Test fun aPackageFromTheCallerIsAnUndoStep() {
        var deck = "a"
        val h = DeckSnapshotHistory(snapshot = { deck.toByteArray() }, restore = { deck = String(it) })
        h.record(false); deck = "b"
        h.record(deck.toByteArray()); deck = "c"
        assertTrue(h.undo()); assertEquals("b", deck)
        assertTrue(h.undo()); assertEquals("a", deck)
        assertTrue(h.redo()); assertTrue(h.redo()); assertEquals("c", deck)
        assertFalse(h.canRedo)
    }
}
