package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.Formats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The text in the shapes of Word files in print: with its pictures, tables and lists, as the text of the page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordBoxTest {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"; private val pink = "FF00FF"
    private val tight = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
    private fun m(rgb: String, text: String = "MM", size: Int = 20) = "<w:r><w:rPr><w:color w:val=\"$rgb\"/><w:sz w:val=\"$size\"/></w:rPr><w:t>$text</w:t></w:r>"
    private fun data(w: Int, h: Int, inside: String, body: String = "", fill: String? = null) = "<a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${w * 12700}\" cy=\"${h * 12700}\"/></a:xfrm><a:prstGeom prst=\"rect\"/>${fill?.let { "<a:solidFill><a:srgbClr val=\"$it\"/></a:solidFill>" } ?: ""}</wps:spPr>${if (inside.isEmpty()) "" else "<wps:txbx><w:txbxContent>$inside</w:txbxContent></wps:txbx>"}<wps:bodyPr lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\" $body/></wps:wsp></a:graphicData></a:graphic>"
    private fun block(w: Int, h: Int, rgb: String) = "<w:r><w:drawing><wp:inline><wp:extent cx=\"${w * 12700}\" cy=\"${h * 12700}\"/><wp:docPr id=\"2\" name=\"i\"/>${data(w, h, "", fill = rgb)}</wp:inline></w:drawing></w:r>"
    /** A box of 200 x 200 at (100, 100) on the sheet. */
    private fun box(inside: String, body: String = "", fill: String? = null) = "<w:r><w:drawing><wp:anchor behindDoc=\"0\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"page\"><wp:posOffset>1270000</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"page\"><wp:posOffset>1270000</wp:posOffset></wp:positionV><wp:extent cx=\"2540000\" cy=\"2540000\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"s\"/>${data(200, 200, inside, body, fill)}</wp:anchor></w:drawing></w:r>"
    private fun print(body: String, vararg heads: Pair<String, String>, sect: String = section()) = sheets(Formats.readDoc(docx(body, heads = heads.toMap(), sect = sect).inputStream(), "docx"))

    @Test fun aPictureAndATableShowInABox() {
        val table = "<w:tbl><w:tblPr><w:tblW w:w=\"2000\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:trPr><w:trHeight w:val=\"600\" w:hRule=\"exact\"/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:fill=\"$green\"/></w:tcPr>${p("")}</w:tc></w:tr></w:tbl>"
        val b = print(p(box(p(block(60, 40, blue), tight) + p(m(red), tight) + table + p("", tight)) + t("x"), tight))[0]
        near("the picture", Rect(100, 100, 160, 140), box(b, blue))
        val word = box(b, red)!!; val cell = box(b, green)!!
        assertTrue("the words under it: $word", word.top in 140..147 && word.left in 99..103)
        assertTrue("and the table under them: $cell", cell.top >= word.bottom && cell.left in 99..101 && cell.width() in 99..101 && cell.height() in 29..31)
    }

    @Test fun textStandsAtTheBottomOrIsTurned() {
        val low = box(print(p(box(p(m(red), tight), "anchor=\"b\"") + t("x"), tight))[0], red)!!
        assertTrue("$low", low.bottom in 292..300 && low.left in 99..103)
        val down = box(print(p(box(p(m(red, "MMMMMM"), tight), "vert=\"vert\"") + t("x"), tight))[0], red)!!
        assertTrue("from the top right corner down: $down", down.right in 292..300 && down.top in 99..104 && down.height() > 3 * down.width())
    }

    @Test fun textWithoutAColourIsWhiteOnADarkShape() {
        val b = print(p(box(p("<w:r><w:rPr><w:sz w:val=\"80\"/></w:rPr><w:t>MM</w:t></w:r>", tight), fill = "000060") + t("x"), tight))[0]
        val w = box(android.graphics.Bitmap.createBitmap(b, 100, 100, 200, 200), "FFFFFF")
        assertTrue("$w", w != null && w.width() > 40)
    }

    @Test fun aBoxInAHeaderHasTheNumberOfItsPage() {
        fun number(n: Int) = "<w:r><w:rPr><w:color w:val=\"$pink\"/><w:sz w:val=\"40\"/></w:rPr><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>${m(pink, "$n", 40)}<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
        val br = "<w:r><w:br w:type=\"page\"/></w:r>"
        val all = print(p(t("a")) + (2..11).joinToString("") { p(br + t("b")) }, "h1" to p(box(p(number(1), tight))), sect = section(heads = "<w:headerReference w:type=\"default\" r:id=\"h1\"/>"))
        assertEquals(11, all.size)
        val one = box(all[1], pink)!!.width(); val two = box(all[10], pink)!!.width()
        assertTrue("one digit and two: $one $two", one in 6..13 && two in 14..26)
    }

    @Test fun aShapeStandsBetweenTheWordsOfItsLine() {
        val b = print(p(m(red, "MM", 60) + block(60, 40, blue) + m(green, "MM", 60), tight) + p(m(pink, "MM", 60), tight))[0]
        val one = box(b, red)!!; val two = box(b, green)!!; val at = box(b, blue)!!; val under = box(b, pink)!!
        assertTrue("$one $at $two", at.left in one.right..one.right + 5 && two.left in at.right..at.right + 5 && at.width() in 59..61 && at.height() in 39..41)
        assertEquals("all stand on the line", one.bottom.toFloat(), at.bottom.toFloat(), 2f); assertEquals(one.bottom, two.bottom)
        assertEquals("at the top of the page", 50f, at.top.toFloat(), 1f); assertTrue("the next line is under it", under.top in at.bottom + 1..at.bottom + 20)
    }

    @Test fun twoShapesStandInOneLineInTheMiddle() {
        val b = print(p(block(60, 40, blue) + block(100, 80, green), tight.replace("</w:pPr>", "<w:jc w:val=\"center\"/></w:pPr>")))[0]
        near("the low one", Rect(220, 90, 280, 130), box(b, blue)); near("the high one", Rect(280, 50, 380, 130), box(b, green))
    }

    @Test fun aShapeStandsInALineOfACell() {
        val t = "<w:tbl><w:tblPr><w:tblW w:w=\"6000\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"6000\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"6000\" w:type=\"dxa\"/></w:tcPr>${p(m(red) + block(60, 40, blue) + m(green), tight)}</w:tc></w:tr></w:tbl>"
        val b = print(t + p(""))[0]
        assertTrue(box(b, blue)!!.left >= box(b, red)!!.right && box(b, green)!!.left >= box(b, blue)!!.right)
    }

    private fun linked(n: Int, x: Int, w: Int, inside: String) = "<w:r><w:drawing><wp:anchor behindDoc=\"0\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"page\"><wp:posOffset>${x * 12700}</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"page\"><wp:posOffset>1270000</wp:posOffset></wp:positionV><wp:extent cx=\"${w * 12700}\" cy=\"${100 * 12700}\"/><wp:wrapNone/><wp:docPr id=\"$n\" name=\"s$n\"/>" +
        data(w, 100, "").let { d -> d.substring(0, d.indexOf("<wps:bodyPr")) + (if (n == 0) "<wps:txbx id=\"7\"><w:txbxContent>$inside</w:txbxContent></wps:txbx>" else "<wps:linkedTxbx id=\"7\" seq=\"$n\"/>") + "<wps:bodyPr lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\"/></wps:wsp></a:graphicData></a:graphic>" } + "</wp:anchor></w:drawing></w:r>"

    @Test fun textGoesOnInTheNextBox() {
        // 3 lines of 30 points fit in a box of 100 points.
        fun exact(r: String) = p(r, "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"600\" w:lineRule=\"exact\"/></w:pPr>")
        val text = listOf(red, red, red, blue, blue, blue, green).joinToString("") { exact(m(it, "MM", 40)) }
        val b = print(p(linked(0, 50, 100, text) + linked(1, 200, 100, text) + linked(2, 350, 100, text) + t("x"), tight))[0]
        val r = box(b, red)!!; val u = box(b, blue)!!; val g = box(b, green)!!
        assertTrue("$r $u $g", r.left in 49..53 && u.left in 199..203 && g.left in 349..353)
        assertEquals("each starts at the top of its box", r.top.toFloat(), u.top.toFloat(), 1f); assertEquals(r.top.toFloat(), g.top.toFloat(), 1f)
        assertTrue(r.bottom <= 192 && u.bottom <= 192)
    }

    @Test fun textGoesOnInABoxOfAnotherWidth() {
        val b = print(p(linked(0, 50, 100, p(m(red, "word ".repeat(40), 40), tight)) + linked(1, 200, 300, "") + t("x"), tight))[0]
        fun part(x: Int, w: Int) = box(android.graphics.Bitmap.createBitmap(b, x, 90, w, 400), red)!!
        val one = part(40, 120); val two = part(190, 330)
        assertTrue("$one", one.right <= 111 && one.bottom <= 112); assertTrue("$two", two.right in 250..311 && two.top in 8..22 && two.bottom <= 112)
    }
}
