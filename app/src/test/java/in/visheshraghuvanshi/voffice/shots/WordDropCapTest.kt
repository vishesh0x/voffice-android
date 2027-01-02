package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.Para
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The large first letters of a paragraph in print, with its first lines beside them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordDropCapTest {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"
    private fun props(more: String = "") = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"400\" w:lineRule=\"exact\"/>$more</w:pPr>"
    private fun words(n: Int, rgb: String = red) = "<w:r><w:rPr><w:color w:val=\"$rgb\"/><w:sz w:val=\"24\"/></w:rPr><w:t xml:space=\"preserve\">${"HHHH ".repeat(n)}</w:t></w:r>"
    /** A blue letter in a frame, as Word writes it. */
    private fun letter(lines: Int = 3, kind: String = "drop", text: String = "H") = "<w:p><w:pPr><w:keepNext/><w:framePr w:dropCap=\"$kind\" w:lines=\"$lines\" w:hSpace=\"100\" w:wrap=\"around\" w:vAnchor=\"text\" w:hAnchor=\"${if (kind == "drop") "text" else "page"}\"/>" +
        "<w:spacing w:before=\"0\" w:after=\"0\" w:line=\"${lines * 400}\" w:lineRule=\"exact\"/></w:pPr><w:r><w:rPr><w:color w:val=\"$blue\"/><w:sz w:val=\"140\"/></w:rPr><w:t>$text</w:t></w:r></w:p>"
    private fun print(body: String): List<Bitmap> = sheets(Formats.readDoc(docx(body).inputStream(), "docx"))
    private fun inside(b: Bitmap, rgb: String, r: Rect): Rect? = box(Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height()), rgb)?.apply { offset(r.left, r.top) }

    /** The letter is as high as [lines] lines of 20 from [top], and they stand beside it. */
    private fun check(b: Bitmap, lines: Int, top: Int = 50, left: Int = 50) {
        val cap = box(b, blue)!!; val beside = inside(b, red, Rect(0, top, 600, top + lines * 20))!!
        assertEquals("starts at the left: $cap", left.toFloat(), cap.left.toFloat(), 8f)
        assertEquals("as high as the first line: $cap $beside", beside.top.toFloat(), cap.top.toFloat(), 1.5f)
        assertEquals("stands on the last of its lines: $cap $beside", beside.bottom.toFloat(), cap.bottom.toFloat(), 1.5f)
        assertTrue("the lines stand beside it: $cap $beside", beside.left - cap.right in 4..14)
        val under = inside(b, red, Rect(0, top + lines * 20, 600, top + lines * 20 + 20))!!
        assertEquals("the next line is whole: $under", left.toFloat(), under.left.toFloat(), 2f)
    }

    @Test fun theLetterIsAsHighAsItsLines() {
        for (n in 2..4) check(print(letter(n) + p(words(120), props()))[0], n)
    }

    @Test fun aLetterInTheMarginLeavesTheLinesAsTheyAre() {
        val b = print(letter(3, "margin") + p(words(120), props()))[0]
        val cap = box(b, blue)!!; val text = box(b, red)!!
        assertTrue("$cap $text", cap.right in 30..47 && text.left in 49..53)
        assertEquals(inside(b, red, Rect(0, 50, 600, 110))!!.bottom.toFloat(), cap.bottom.toFloat(), 1.5f)
    }

    @Test fun aShortParagraphKeepsTheRoomOfItsLetter() {
        val b = print(letter() + p(words(2), props()) + p(words(3, green), props()))[0]
        assertTrue("${box(b, blue)} ${box(b, green)}", box(b, green)!!.top >= 110 && box(b, green)!!.left in 49..53)
    }

    @Test fun theLetterStaysWithItsLines() {
        val fill = (1..34).joinToString("") { p(words(1, green), props()) }   // one line of 20 is left
        val all = print(fill + letter() + p(words(120), props()))
        assertEquals(null, box(all[0], blue) ?: box(all[0], red))
        check(all[1], 3)
    }

    @Test fun itStandsBesideAnObjectToo() {
        val shape = "<w:r><w:drawing><wp:anchor behindDoc=\"0\" distL=\"127000\" distR=\"127000\" distT=\"0\" distB=\"0\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"column\"><wp:posOffset>${300 * 12700}</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>0</wp:posOffset></wp:positionV>" +
            "<wp:extent cx=\"${100 * 12700}\" cy=\"${80 * 12700}\"/><wp:wrapSquare wrapText=\"bothSides\"/><wp:docPr id=\"1\" name=\"s\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${100 * 12700}\" cy=\"${80 * 12700}\"/></a:xfrm><a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"$green\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>"
        val b = print(letter() + p(shape + words(120), props()))[0]
        near("the shape", Rect(350, 50, 450, 130), box(b, green)!!)
        check(b, 3)
        assertEquals(null, inside(b, red, Rect(342, 52, 458, 128)))
    }

    @Test fun inACellAndWithMoreLetters() {
        val cell = "<w:tbl><w:tblPr><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"6000\"/></w:tblGrid><w:tr><w:tc><w:tcPr><w:tcW w:w=\"6000\" w:type=\"dxa\"/></w:tcPr>${letter(2, text = "HH")}${p(words(60), props())}</w:tc></w:tr></w:tbl>"
        val b = print(cell + p(words(1, green), props()))[0]
        check(b, 2)
        assertTrue("two letters: ${box(b, blue)}", box(b, blue)!!.width() > 40)
    }

    @Test fun aLetterOfTheAppHasThreeLines() {
        val m = Formats.readDoc(docx(p(words(120), props())).inputStream(), "docx")
        m.paras[0].dropCap = true
        val b = sheets(m)[0]; val first = inside(b, red, Rect(0, 50, 80, 110))!!; val line = inside(b, red, Rect(100, 50, 600, 70))!!
        assertTrue("$first $line", first.left in 49..58 && kotlin.math.abs(first.top - line.top) <= 1 && first.bottom > 100)
        assertEquals(1, m.paras.count(Para::dropCap))
    }
}
