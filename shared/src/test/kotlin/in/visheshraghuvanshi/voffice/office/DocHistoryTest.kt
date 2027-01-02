package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo also keeps what hangs on the paragraphs, and takes back a change of the whole document (a macro). */
class DocHistoryTest {
    private fun doc(vararg t: String) = DocModel(t.map { Para(PStyle.BODY, it) })
    private fun DocModel.texts() = paras.map { it.text }
    private fun DocModel.at(c: Comment) = paras.indexOfFirst { it === c.para }

    @Test fun aCommentAndABookmarkStayOnTheirParagraphsAfterUndo() {
        val m = doc("One", "Two", "Three"); m.comments += Comment("A", "", "why?", m.paras[2]); m.setBookmark("here", m.paras[1])
        val h = DocHistory(m)
        val first = m.paras[0]
        m.paras[1].runs = listOf(Run("Two and a half")); h.record()
        m.paras.add(0, Para(PStyle.BODY, "Zero")); h.record()
        h.undo(); h.undo()
        assertEquals(listOf("One", "Two", "Three"), m.texts())
        assertEquals("the comment", 2, m.at(m.comments[0]))
        assertEquals("the bookmark, on the paragraph that changed", 1, m.paras.indexOfFirst { it === m.bookmarks[0].para })
        assertSame("a paragraph that did not change is still the same one", first, m.paras[0])
        h.redo(); h.redo()
        assertEquals(listOf("Zero", "One", "Two and a half", "Three"), m.texts())
        assertEquals(3 to 2, m.at(m.comments[0]) to m.paras.indexOfFirst { it === m.bookmarks[0].para })
        // What is saved has them too.
        val d = RustDoc.data(m); assertEquals(3u to 2u, d.comments[0].para to d.bookmarks[0].para)
    }

    @Test fun aCommentOnAParagraphThatCameBack() {
        val m = doc("One", "Two"); val c = Comment("A", "", "why?", m.paras[1]); m.comments += c
        val h = DocHistory(m)
        m.paras.removeAt(1); h.record()
        assertEquals(-1, m.at(c))
        h.undo()
        assertEquals("the paragraph is back, and its comment too", 1, m.at(m.comments[0]))
    }

    @Test fun aChangeOfTheWholeDocumentIsOneStep() {
        val m = doc("One", "Two"); m.header = "Old"; m.footnotes += "note"; m.comments += Comment("A", "", "why?", m.paras[1])
        val h = DocHistory(m)
        m.paras[0].runs = listOf(Run("1")); h.record()
        val n = doc("New"); n.header = "Head"; n.watermark = "DRAFT"; n.comments += Comment("B", "", "so", n.paras[0]); n.looks = DocLooks(n.looks.byStyle, n.looks.byId, n.looks.page.copy(left = 10f), n.looks.bullets)
        val left = m.looks.page.left
        h.replace(n)
        assertEquals(listOf("New"), m.texts())
        assertEquals(listOf("Head", "DRAFT", "B", "0", "0", "10.0"), listOf(m.header, m.watermark, m.comments[0].author, "${m.footnotes.size}", "${m.at(m.comments[0])}", "${m.looks.page.left}"))
        // A change after it is a step of its own.
        m.paras.add(Para(PStyle.BODY, "More")); m.footer = "F"; h.record()
        h.undo(); assertEquals(listOf("New") to "F", m.texts() to m.footer)
        h.undo()
        assertEquals(listOf("1", "Two"), m.texts())
        assertEquals(listOf("Old", "", "", "note", "A", "1", "$left"), listOf(m.header, m.footer, m.watermark, m.footnotes.joinToString(), m.comments[0].author, "${m.at(m.comments[0])}", "${m.looks.page.left}"))
        h.undo(); assertEquals(listOf("One", "Two"), m.texts())
        h.redo(); h.redo()
        assertEquals(Triple(listOf("New"), "Head", "B"), Triple(m.texts(), m.header, m.comments[0].author))
        h.redo(); assertEquals(listOf("New", "More"), m.texts())
        assertTrue(!h.canRedo && h.canUndo)
    }
}
