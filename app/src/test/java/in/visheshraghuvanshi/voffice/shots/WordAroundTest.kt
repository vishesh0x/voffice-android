package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.Formats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The text beside the pictures, shapes and tables of Word files in print. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordAroundTest {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"
    private val tight = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
    private fun words(n: Int, rgb: String = red) = "<w:r><w:rPr><w:color w:val=\"$rgb\"/></w:rPr><w:t xml:space=\"preserve\">${"word ".repeat(n)}</w:t></w:r>"
    /** A blue shape of 100 by 80 with room of 10 at its sides. */
    private fun shape(x: Int, y: Int, wrap: String, from: String = "column", over: String = "paragraph") = "<w:r><w:drawing><wp:anchor behindDoc=\"0\" distL=\"127000\" distR=\"127000\" distT=\"0\" distB=\"0\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"$from\"><wp:posOffset>${x * 12700}</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"$over\"><wp:posOffset>${y * 12700}</wp:posOffset></wp:positionV><wp:extent cx=\"1270000\" cy=\"1016000\"/>$wrap<wp:docPr id=\"1\" name=\"s\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1270000\" cy=\"1016000\"/></a:xfrm><a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"$blue\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>"
    private fun square(side: String = "bothSides") = "<wp:wrapSquare wrapText=\"$side\"/>"
    private fun print(body: String, sect: String = section()): List<Bitmap> = sheets(Formats.readDoc(docx(body, sect = sect).inputStream(), "docx"))

    /** The box of the pixels of a colour in a part of the page. */
    private fun inside(b: Bitmap, rgb: String, r: Rect): Rect? = box(Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()), rgb)?.apply { offset(r.left, r.top) }

    @Test fun textStandsAtBothSides() {
        val b = print(p(shape(200, 40, square()) + words(400), tight))[0]
        near("the shape", Rect(250, 90, 350, 170), box(b, blue)!!)
        assertEquals("no text in it and in the room beside it", null, inside(b, red, Rect(241, 92, 359, 168)))
        assertEquals("text at its left", 50f, inside(b, red, Rect(0, 100, 250, 160))!!.left.toFloat(), 6f)
        val right = inside(b, red, Rect(350, 100, 600, 160))!!
        assertTrue("text at its right: $right", right.left in 360..366 && right.right > 515)
        assertTrue("over it and under it the lines are whole", inside(b, red, Rect(255, 50, 345, 85)) != null && inside(b, red, Rect(255, 172, 345, 200)) != null)
    }

    @Test fun textStandsAtOneSideOrAtNone() {
        val one = print(p(shape(200, 40, square("left")) + words(400), tight))[0]
        assertTrue(inside(one, red, Rect(0, 95, 250, 165)) != null && inside(one, red, Rect(350, 95, 600, 165)) == null)
        val none = print(p(shape(200, 40, "<wp:wrapTopAndBottom/>") + words(400), tight))[0]
        near("the shape", Rect(250, 90, 350, 170), box(none, blue)!!)
        assertEquals(null, inside(none, red, Rect(0, 92, 600, 168)))
        assertTrue(inside(none, red, Rect(0, 50, 600, 90)) != null && inside(none, red, Rect(0, 170, 600, 200)) != null)
    }

    @Test fun textBeforeTheAnchorGoesAroundToo() {
        val b = print(p(words(300), tight) + p(shape(300, 60, square(), "page", "page") + words(20, green), tight))[0]
        near("the shape", Rect(300, 60, 400, 140), box(b, blue)!!)
        assertEquals(null, inside(b, red, Rect(292, 62, 408, 138)))
        assertTrue(inside(b, red, Rect(420, 62, 560, 138)) != null)
        assertTrue("the anchor comes after it", box(b, green)!!.top > 140)
    }

    @Test fun aTableStandsBesideTheText() {
        val t = "<w:tbl><w:tblPr><w:tblpPr w:leftFromText=\"200\" w:rightFromText=\"200\" w:horzAnchor=\"page\" w:tblpX=\"7000\" w:vertAnchor=\"text\" w:tblpY=\"400\"/><w:tblW w:w=\"4000\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"4000\"/></w:tblGrid><w:tr><w:trPr><w:trHeight w:val=\"1200\" w:hRule=\"exact\"/></w:trPr><w:tc><w:tcPr><w:tcW w:w=\"4000\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:fill=\"$blue\"/></w:tcPr>${p("")}</w:tc></w:tr></w:tbl>"
        val b = print(p(words(20, green), tight) + t + p(words(300), tight))[0]
        val at = box(b, blue)!!; val g = box(b, green)!!
        // The file is of Word 2007: the text of the first cell stands at 350, and the edge of the table 5.4 before it.
        assertEquals(344.6f, at.left.toFloat(), 2f); assertEquals(200f, at.width().toFloat(), 2f); assertEquals(60f, at.height().toFloat(), 2f)
        assertTrue("20 under the start of the next paragraph: $at $g", at.top - g.bottom in 15..27)
        assertEquals(null, inside(b, red, Rect(337, at.top + 2, 552, at.bottom - 2)))
        assertTrue("the text goes on at its left", inside(b, red, Rect(0, at.top, 335, at.bottom)) != null)
        assertTrue("and there is no empty place for the table in it", box(b, red)!!.top - g.bottom < 15)
    }

    @Test fun anObjectMovesWithItsParagraphToTheNextPage() {
        val all = print(p(words(1100), tight) + p(shape(200, 0, square()) + words(100, green), tight) + p(words(100), tight))
        val n = all.indexOfFirst { box(it, green) != null }
        val u = box(all[n], blue)!!; val g = box(all[n], green)!!
        assertTrue("$u $g", kotlin.math.abs(u.top - g.top) < 12 && u.bottom <= 755)
    }

    private val line = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"400\" w:lineRule=\"exact\"/></w:pPr>"
    private fun lines(n: Int) = (1..n).joinToString("") { p(words(1), line) }

    @Test fun anObjectWithNoRoomUnderItTakesItsParagraphToTheNextPage() {
        // 33 lines of 20 points leave 40 points on the page, and the shape needs 80.
        val all = print(lines(33) + p(shape(0, 0, "<wp:wrapTopAndBottom/>") + words(2, green), line))
        assertEquals(2, all.size); assertEquals(null, box(all[0], blue)); assertEquals(null, box(all[0], green))
        near("at the top of the next page", Rect(50, 50, 150, 130), box(all[1], blue)!!); assertTrue(box(all[1], green)!!.top >= 129)
        // Text that stands beside it stays, and the shape goes up as far as it needs to.
        val one = print(lines(33) + p(shape(200, 0, square()) + words(2, green), line)).single()
        near("moved up", Rect(250, 670, 350, 750), box(one, blue)!!)
        // Two that would lie over each other do not stay on one page.
        val two = print(lines(28) + p(shape(200, 0, square()) + words(1), line) + lines(3) + p(shape(200, 0, square()) + words(2, green), line))
        assertEquals(2, two.size); near("the first", Rect(250, 610, 350, 690), box(two[0], blue)!!); near("the second", Rect(250, 50, 350, 130), box(two[1], blue)!!)
        assertEquals(null, box(two[0], green))
    }

    @Test fun anObjectWiderThanThePageKeepsItsPlace() {
        val wide = shape(-30, 20, "<wp:wrapTopAndBottom/>").replace("${100 * 12700}", "${700 * 12700}")
        val b = print(p(wide + words(2, green), line))[0]
        near("from 20 to the edge of the page", Rect(20, 70, 600, 150), box(b, blue)!!)
    }
}
