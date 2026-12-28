package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.DocLooks
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.PageSetup
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Templates
import `in`.visheshraghuvanshi.voffice.office.pagesOf
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/**
 * The editor draws the paper of a document as high as its page. In 2.5.2 the paper ended under the last line, so a new letter looked
 * about as high as wide, and a long document was one endless sheet.
 */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class DocSheetsTest : ScreenTestBase() {
    /** The heights of the white sheets on screen, read down the left margin of the paper, where no text is. */
    private fun sheets(x: Int = 14): List<Int> {
        val bm = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = ArrayList<Int>(); var run = 0
        for (y in 0 until bm.height) if (bm.getPixel(x, y) == android.graphics.Color.WHITE) run++ else { if (run > 20) out += run; run = 0 }
        if (run > 20) out += run
        return out
    }

    private fun file(m: DocModel): Uri {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "sheets-${System.nanoTime()}.docx")
        f.outputStream().use { Formats.writeDoc(m, f.name, it) }
        return Uri.fromFile(f)
    }

    private fun open(m: DocModel) = shot("sheets") { WordScreen(file(m), {}, {}) }

    /** The paper is 392 px wide here: the window without 10 px at each side. */
    private val a4 = 392 * 841.9f / 595.3f

    private fun template(id: String) { shot("template-$id") { WordScreen(null, {}, {}, template = id) }; assertEquals(id, a4, sheets().single().toFloat(), 3f) }
    @Test fun blankIsA4() = template("blank")
    @Test fun letterIsA4() = template("letter")
    @Test fun resumeIsA4() = template("resume")
    @Test fun meetingIsA4() = template("meeting")
    @Test fun reportIsA4() = template("report")
    @Test fun proposalIsA4() = template("proposal")

    /** The saved file has the same page. */
    @Test fun theSavedFileIsA4() {
        for (id in Templates.docIds) {
            val out = java.io.ByteArrayOutputStream().also { Formats.writeDoc(Templates.doc(id), "t.docx", it) }
            val p = Formats.readDoc(out.toByteArray().inputStream(), "docx").looks.page
            assertEquals(id, 595.3f, p.wPt, 0.5f); assertEquals(id, 841.9f, p.hPt, 0.5f)
        }
    }

    @Test fun anotherPaperSizeAndHeaderAndFooter() {
        val m = DocModel(listOf(Para(PStyle.BODY, "Short")), DocLooks(DocLooks.Default.byStyle, page = PageSetup(wPt = 612f, hPt = 792f)))
        m.header = "Header line"; m.footer = "Page {PAGE}"
        open(m)
        assertEquals(392 * 792f / 612f, sheets().single().toFloat(), 3f)
    }

    @Test fun aPageBreakLeavesAFullSheet() {
        val m = DocModel(listOf(Para(PStyle.BODY, "One"), Para(PStyle.BODY, "Two").also { it.pageBreak = true }))
        open(m)
        assertEquals("the first sheet", a4, sheets().first().toFloat(), 3f)
        assertEquals(2, sheets().size)
    }

    /** A long document has a sheet for each page of the print. */
    @Test fun aLongDocumentHasSheets() {
        open(DocModel(List(120) { Para(PStyle.BODY, "Paragraph $it") }))
        assertEquals(a4, sheets().first().toFloat(), 40f)
        assertTrue("a second sheet starts on the screen: ${sheets()}", sheets().size == 2)
        repeat(8) { rule.onAllNodes(hasScrollAction())[1].performTouchInput { swipeUp() }; settle(3) }
        assertEquals("the last sheet: ${sheets()}", a4, sheets().last().toFloat(), 40f)
    }

    /** The page thumbnails are the pages of the print, in the shape of the paper (they were a guess of 42 lines to a page). */
    @Test fun thumbnailsAreThePagesOfThePrint() {
        val m = DocModel(List(120) { Para(PStyle.BODY, "Paragraph $it") }, DocLooks(DocLooks.Default.byStyle, page = PageSetup(wPt = 612f, hPt = 792f)))
        val printed = `in`.visheshraghuvanshi.voffice.office.Docx.pagesOf(m).last()
        assertTrue("$printed pages", printed >= 3)
        rule.setContent { `in`.visheshraghuvanshi.voffice.ui.PageThumbs(m, androidx.compose.ui.graphics.Color.White, androidx.compose.ui.graphics.Color.Black) {} }
        settle(10)
        val shown = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Page", substring = true)).fetchSemanticsNodes()
        assertEquals(printed, shown.size)
        shown.first().size.let { assertEquals(612f / 792f, it.width.toFloat() / it.height, 0.02f) }
    }

    /** The picture of a document or a PDF in Recents has the shape of A4. */
    @Test fun picturesInRecentsAreA4() {
        val kinds = listOf(`in`.visheshraghuvanshi.voffice.core.Kind.DOC, `in`.visheshraghuvanshi.voffice.core.Kind.PDF)
        for (k in kinds) assertEquals(595.3f / 841.9f, `in`.visheshraghuvanshi.voffice.ui.Previews.aspect(k), 0.005f)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val b = `in`.visheshraghuvanshi.voffice.ui.Previews.render(ctx, file(DocModel(listOf(Para(PStyle.BODY, "A")))), kinds[0], 400)!!
        assertEquals(565.7f, b.height.toFloat(), 1f)
    }

    /** Text at the right and in the middle stands there also when it is one short line: the letter has its address at the right. */
    @Test fun rightAndCentreShowInTheEditor() {
        open(DocModel(listOf(Para(PStyle.BODY, "Left"), Para(PStyle.BODY, "Middle").also { it.align = 1 }, Para(PStyle.BODY, "Right").also { it.align = 2 })))
        val left = listOf("Left", "Middle", "Right").map { word ->
            val got = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            rule.onNode(hasSetTextAction() and hasText(word)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { read -> assertTrue(read(got)) }
            got.single().getLineLeft(0)
        }
        assertEquals("left of the line: $left", 0f, left[0], 1f)
        assertTrue("left of the line: $left", left[1] > 80f && left[2] > left[1] + 80f)
    }

    /** The empty paper under the text takes a tap: the cursor goes to the end of the text. */
    @Test fun aTapOnTheEmptyPaper() {
        open(DocModel(listOf(Para(PStyle.BODY, "First"), Para(PStyle.BODY, "Last"))))
        rule.onRoot().performTouchInput { down(Offset(200f, 500f)); up() }
        settle(5)
        assertEquals(1, rule.onAllNodes(hasSetTextAction() and isFocused() and hasText("Last")).fetchSemanticsNodes().size)
    }

    /** A text file has no pages: its paper follows the text, as before. */
    @Test fun aTextFileHasNoSheets() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "plain.txt").apply { writeText("one line") }
        shot("plain") { WordScreen(Uri.fromFile(f), {}, {}) }
        assertTrue("${sheets()}", sheets(12).all { it < 200 })
    }
}
