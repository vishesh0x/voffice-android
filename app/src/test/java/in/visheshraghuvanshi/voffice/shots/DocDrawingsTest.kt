package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.TextBoxBlock
import `in`.visheshraghuvanshi.voffice.office.placesOf
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** The shapes and charts of a Word file show in the editor and in print, where the file has them. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class DocDrawingsTest : ScreenTestBase() {
    /** A rectangle of [w] x [h] points in this colour: in the text, or on the page with [place] (its position and its wrap). */
    private fun rect(rgb: String, place: String? = null, w: Int = 100, h: Int = 50, behind: Int = 0, words: String = ""): String {
        val (open, close) = if (place == null) "<wp:inline>" to "</wp:inline>" else "<wp:anchor behindDoc=\"$behind\">${place.substringBefore("|")}" to "</wp:anchor>"
        return "<w:r><w:drawing>$open<wp:extent cx=\"${w * 12700}\" cy=\"${h * 12700}\"/>${place?.substringAfter("|") ?: ""}<wp:docPr id=\"1\" name=\"x\" descr=\"Box $rgb\"/><a:graphic>" +
            "<a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${w * 12700}\" cy=\"${h * 12700}\"/></a:xfrm>" +
            "<a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"$rgb\"/></a:solidFill></wps:spPr>${if (words.isEmpty()) "" else "<wps:txbx><w:txbxContent>$words</w:txbxContent></wps:txbx>"}<wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>$close</w:drawing></w:r>"
    }

    private fun at(x: Int, y: Int, from: String = "page") = "<wp:positionH relativeFrom=\"page\"><wp:posOffset>${x * 12700}</wp:posOffset></wp:positionH>" +
        "<wp:positionV relativeFrom=\"$from\"><wp:posOffset>${y * 12700}</wp:posOffset></wp:positionV>|<wp:wrapNone/>"

    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00FF00"

    /** The page is 600 x 800 points, with margins of 50. */
    private val body = p(rect(red, at(300, 500)) + t("Before")) +
        p(rect(blue), "<w:pPr><w:jc w:val=\"center\"/></w:pPr>") +
        p(rect(green, "<wp:positionH relativeFrom=\"margin\"><wp:align>right</wp:align></wp:positionH><wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>|<wp:wrapSquare wrapText=\"bothSides\"/>") + t("After"))

    @Test fun printHasTheDrawings() {
        val m = read(body); val page = pages(m).single()
        near("on the page", Rect(300, 500, 400, 550), box(page, red))
        val b = box(page, blue)!!; val g = box(page, green)!!
        near("in the text, in the middle", Rect(250, b.top, 350, b.top + 50), b)
        near("at the right margin", Rect(450, g.top, 550, g.top + 50), g)
        assertTrue("one after the other: $b $g", b.top in 60..100 && g.top >= b.bottom && g.top < b.bottom + 20)
        // The places that the editor and the list of pages use are the same.
        val tops = Docx.placesOf(m).tops
        assertEquals(b.top.toFloat(), tops[1], 1.5f); assertEquals(g.top.toFloat(), tops[2], 1.5f)
    }

    @Test fun anObjectBehindTheTextDoesNotHideIt() {
        for (behind in 0..1) {
            val page = pages(read(p(t("Words")) + p(rect(red, at(0, 0), 600, 400, behind) + t("More")))).single()
            val dark = (50 until 200).sumOf { x -> (50 until 110).count { y -> page.getPixel(x, y).let { Color.red(it) < 80 } } }
            assertEquals("behind $behind: $dark points of text", behind == 1, dark > 0)
        }
    }

    @Test fun theEditorShowsTheDrawings() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "drawn.docx").apply { writeBytes(docx(p(t("Line")).repeat(4) + body)) }   // the lines keep the objects clear of the zoom bar
        shot("doc-drawings") { WordScreen(Uri.fromFile(f), {}, {}) }
        val bm = rule.onRoot().captureToImage().asAndroidBitmap()
        // The paper is 392 px wide, 10 px from the left.
        val k = 392 / 600f
        val r = box(bm, red)!!; val b = box(bm, blue)!!; val g = box(bm, green)!!
        near("on the page", Rect((10 + 300 * k).toInt(), r.top, (10 + 400 * k).toInt(), (r.top + 50 * k).toInt()), r)
        near("in the middle", Rect((10 + 250 * k).toInt(), b.top, (10 + 350 * k).toInt(), (b.top + 50 * k).toInt()), b)
        near("at the right", Rect((10 + 450 * k).toInt(), g.top, (10 + 550 * k).toInt(), (g.top + 50 * k).toInt()), g)
        // The red one is 500 points from the top of the paper, under the text and the others.
        val top = (0 until bm.height).first { bm.getPixel(14, it) == Color.WHITE && bm.getPixel(14, it + 30) == Color.WHITE }
        assertEquals("from the top of the paper", 500 * k, (r.top - top).toFloat(), 4f)
        // A paragraph that holds a drawing alone has no line of text.
        assertEquals(6, rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
        // It can go as a whole.
        rule.onNodeWithContentDescription("Box $blue").performClick(); settle(3)
        rule.onNodeWithContentDescription(ApplicationProvider.getApplicationContext<android.content.Context>().getString(`in`.visheshraghuvanshi.voffice.R.string.delete)).performClick(); settle(3)
        assertNull(box(rule.onRoot().captureToImage().asAndroidBitmap(), blue))
    }

    @Test fun aSaveKeepsThem() {
        val m = read(body)
        m.paras[0].setText("Other text")
        val out = ByteArrayOutputStream().also { Formats.writeDoc(m, "x.docx", it) }.toByteArray()
        val again = Formats.readDoc(out.inputStream(), "docx")
        assertEquals(listOf("Other text", "", "After"), again.paras.map { it.text })
        assertEquals(listOf(1, 1, 1), again.paras.map { it.drawings.size })
    }

    /** A text box of the file shows with its own place, size, colour and letters, and not as a plain box in the text. */
    private val boxed = p(t("Line")).repeat(4) + p(rect(green, at(300, 500), words = p("<w:r><w:rPr><w:color w:val=\"$blue\"/><w:sz w:val=\"60\"/></w:rPr><w:t>MM</w:t></w:r>")) + t("Text"))

    @Test fun aTextBoxOfTheFilePrintsInItsPlace() {
        val page = pages(read(boxed)).single()
        near("the box", Rect(300, 500, 400, 550), box(page, green))
        val words = box(page, blue)!!
        assertTrue("the words: $words", words.left in 300..320 && words.height() in 15..35)
    }

    @Test fun aTapOnATextBoxOpensItsWords() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "boxed.docx").apply { writeBytes(docx(boxed)) }
        shot("doc-box") { WordScreen(Uri.fromFile(f), {}, {}) }
        fun now() = rule.onRoot().captureToImage().asAndroidBitmap()
        val k = 392 / 600f
        val b = box(now(), green)!!
        near("the box", Rect((10 + 300 * k).toInt(), b.top, (10 + 400 * k).toInt(), (b.top + 50 * k).toInt()), b)
        assertEquals(5, rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
        rule.onRoot().performTouchInput { down(Offset(b.exactCenterX(), b.bottom - 3f)); up() }; settle(5)
        // The words are in a field now, and the box is not two times there.
        rule.onNode(hasSetTextAction() and hasText("MM")).assertExists()
        assertTrue("the field is in the text: ${box(now(), green)}", box(now(), green)!!.top < 400)
        // A tap on the text of the document closes it: nobody changed it, so it shows as before.
        rule.onNode(hasSetTextAction() and hasText("Text")).performClick(); settle(5)
        assertEquals(b, box(now(), green))
    }

    @Test fun aChangedTextBoxShowsItsNewWords() {
        val m = read(boxed)
        m.paras.first { it.textBox != null }.textBox!!.text = "New"
        val page = pages(m).single()
        assertNull("the words of the file", box(page, blue))
        assertTrue("${box(page, green)}", box(page, green)!!.top < 400)
    }

    /** A text box of the editor prints: its words were not in the PDF. */
    @Test fun aTextBoxPrints() {
        val m = DocModel(listOf(Para(PStyle.BODY, "Before"), Para().also { it.textBox = TextBoxBlock("Words in a box", 0, 0xFF00FF00.toInt()) }, Para(PStyle.BODY, "After")))
        val b = box(pages(m).single(), green)
        assertTrue("$b", b != null && b.width() > 300 && b.height() > 20)
    }
}
