package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Comment threads: replies, resolved comments, the list order and delete, and the threads through .docx and .odt. */
class CommentThreadsTest {
    private fun sample(): DocModel {
        val m = DocModel(listOf(Para(PStyle.BODY, "First."), Para(PStyle.BODY, "Second.")))
        val a = Comment("Ann", "2026-12-20T10:00:00Z", "Is this right?", m.paras[1]).also { m.comments += it }
        m.comments += Comment("Cy", "", "On the first", m.paras[0])
        m.reply(a, "Bob", "2026-12-20T11:00:00Z", "Yes.")
        a.done = true
        return m
    }

    @Test fun repliesAndOrder() {
        val m = sample()
        val reply = m.comments[2]
        assertSame(m.comments[0], reply.parent); assertSame(m.paras[1], reply.para)
        // A reply to a reply answers the thread's first comment.
        assertSame(m.comments[0], m.reply(reply, "Dee", "", "Me too").parent)
        assertEquals(listOf("On the first" to 0, "Is this right?" to 0, "Yes." to 1, "Me too" to 1), m.commentRows().map { it.first.text to it.second })
        m.deleteComment(m.comments[0])
        assertEquals(listOf("On the first"), m.comments.map { it.text })
    }

    @Test fun roundTrips() {
        for (ext in listOf("docx", "odt")) {
            val bytes = ByteArrayOutputStream().also { Formats.writeDoc(sample(), "x.$ext", it) }.toByteArray()
            val back = Formats.readDoc(bytes.inputStream(), ext)
            val top = back.comments.first { it.text == "Is this right?" }
            val reply = back.comments.first { it.text == "Yes." }
            assertTrue(ext, top.done); assertFalse(ext, reply.done)
            assertSame(ext, top, reply.parent)
            assertEquals(ext, null, back.comments.first { it.text == "On the first" }.parent)
        }
    }

    @Test fun acceptedCopyKeepsThreads() {
        val m = sample(); m.paras[0].runs = m.paras[0].runs + Run("x", rev = 1)
        val c = m.accepted()
        assertSame(c.comments[0], c.comments[2].parent); assertTrue(c.comments[0].done)
    }
}
