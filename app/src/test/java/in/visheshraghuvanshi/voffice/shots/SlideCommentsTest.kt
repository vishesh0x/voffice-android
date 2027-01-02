package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import documents.core.DeckComment
import `in`.visheshraghuvanshi.voffice.office.DeckDoc
import `in`.visheshraghuvanshi.voffice.office.OdpDoc
import `in`.visheshraghuvanshi.voffice.office.PptxDoc
import `in`.visheshraghuvanshi.voffice.office.readZip
import `in`.visheshraghuvanshi.voffice.ui.DeckScreen
import `in`.visheshraghuvanshi.voffice.ui.clockOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** The comments of slides: a mark on the slide shows them, and the person adds, answers, resolves and deletes them. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class SlideCommentsTest : MacroTestBase() {
    private fun doc(f: File): DeckDoc = f.inputStream().use { if (f.extension == "odp") OdpDoc(readZip(it)) else PptxDoc(readZip(it)) }
    private fun note(text: String, parent: String = "") = DeckComment("", parent, "Asha Rao", "", "2026-05-01T10:00:00", text, 0.5f, 0.25f, false)
    /** A copy of a file with a comment and its answer on the first slide. */
    private fun withTwo(name: String): File {
        val f = copyOf(name); val d = doc(f)
        val id = d.putComment(0, note("Larger title"))!!; d.putComment(0, note("I agree", id))
        f.writeBytes(ByteArrayOutputStream().also { d.write(it) }.toByteArray())
        return f
    }
    private fun show(f: File) { shot("slide-comments") { DeckScreen(Uri.fromFile(f), {}) }; rule.mainClock.autoAdvance = false; until { shown().any { it.named("More actions") } } }
    private fun texts(f: File, slide: Int = 0) = doc(f).comments(slide).map { it.text }

    @Test fun theMarkOnTheSlideOpensThem() {
        val f = withTwo("launch.pptx"); show(f)
        until { shown().any { it.named("Comments on this slide: 2") } }
        tap("Comments on this slide: 2")
        until { has("Larger title") && has("I agree") }
        assertTrue("who wrote it", has("Asha Rao"))
        assertTrue("a file of this form has no states", !has("Resolve"))
        tap("Reply"); write({ it.named("Your reply") || "Your reply" in it.words() }, "Done so"); tap("Reply")
        until { has("Done so") }
        tap("Close"); tap("Save"); until { texts(f) == listOf("Larger title", "I agree", "Done so") }
    }

    @Test fun aNewOneGoesOnTheSlideAndUndoTakesItAway() {
        val f = copyOf("launch.odp"); show(f)
        assertTrue(shown().none { n -> n.named("Comments on this slide: 1") })
        tap("More actions"); tap("Comments")
        until { has("No comments on this slide yet.") }
        write({ "Comment on this slide" in it.words() }, "Check the date"); write({ "Your name" in it.words() }, "Ben")
        tap("Add comment"); until { has("Ben") && has("Resolve") }
        tap("Resolve"); until { has("Resolved") && has("Reopen") }
        tap("Close"); tap("Save"); until { texts(f) == listOf("Check the date") }
        val c = doc(f).comments(0).single()
        assertTrue("$c", c.done && c.author == "Ben" && c.date.length == 19)
        tap("Comments on this slide: 1"); tap("Delete"); until { has("Delete this comment?") }; tap("Delete")
        until { has("No comments on this slide yet.") }
        tap("Close"); tap("Save"); until { texts(f).isEmpty() }
    }

    @Test fun aCopyAsPptxKeepsThem() {
        val d = doc(withTwo("launch.odp")); val b = ByteArrayOutputStream().also { `in`.visheshraghuvanshi.voffice.office.Pptx.write(d.deck(), it) }.toByteArray()
        val back = PptxDoc(readZip(d.withComments(b).inputStream())).comments(0)
        assertEquals(listOf("Larger title", "I agree"), back.map { it.text }); assertEquals(back[0].id, back[1].parent)
    }

    @Test fun theTimeIsThatOfTheClockHere() {
        val zone = java.util.TimeZone.getDefault(); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
        try {
            assertEquals(clockOf("2026-05-01T10:00:00"), clockOf("2026-05-01T04:30:00Z"))
            assertTrue(clockOf("2026-05-01T10:00:00"), "10:00" in clockOf("2026-05-01T10:00:00.000"))
            assertEquals("", clockOf("")); assertEquals("yesterday", clockOf("yesterday"))
        } finally { java.util.TimeZone.setDefault(zone) }
    }
}
