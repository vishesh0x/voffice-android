package `in`.visheshraghuvanshi.voffice.shots

import `in`.visheshraghuvanshi.voffice.office.Formats
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lines of a font that the device does not have are as high and as wide as with that font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordFontTest {
    private val red = "FF0000"; private val blue = "0000FF"
    private val tight = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
    private fun run(font: String, size: Int, text: String, rgb: String, more: String = "") = "<w:r><w:rPr><w:rFonts w:ascii=\"$font\" w:hAnsi=\"$font\"/>$more<w:color w:val=\"$rgb\"/><w:sz w:val=\"${size * 2}\"/></w:rPr><w:t xml:space=\"preserve\">$text</w:t></w:r>"
    private fun print(body: String) = sheets(Formats.readDoc(docx(body).inputStream(), "docx"))[0]

    @Test fun linesAreAsHighAsWithTheFontItself() {
        for ((font, line) in listOf("Times New Roman" to 13.8f, "Arial" to 13.8f, "Calibri" to 14.65f)) {
            val b = print(p(run(font, 12, "HHH", red), tight) + (1..39).joinToString("") { p(run(font, 12, "HHH", "000000"), tight) } + p(run(font, 12, "HHH", blue), tight))
            assertEquals(font, 40 * line, (box(b, blue)!!.top - box(b, red)!!.top).toFloat(), 2f)
        }
    }

    @Test fun lettersAreAsWideAsWithTheFontItself() {
        val s = documents.core.docFontSample().take(70)
        // 70 letters of 12 points: measured with fonts that have the same widths as these.
        for ((font, more, width) in WIDTHS) {
            val b = print(p(run(font, 12, s, red, more), tight))
            assertEquals("$font $more", width, box(b, red)!!.width().toFloat(), width * 0.03f)
        }
    }

    @Test fun wordsOnASlideAreAsWideToo() {
        val s = documents.core.docFontSample().take(70)
        for ((font, more, width) in WIDTHS) {
            val sh = `in`.visheshraghuvanshi.voffice.office.SShape(0f, 0f, 1f, 1f, listOf(`in`.visheshraghuvanshi.voffice.office.SLine(s, 12f, bold = "b/" in more, italic = "i/" in more, font = font)))
            val laid = `in`.visheshraghuvanshi.voffice.office.SlideText.lay(sh, 900f, 100f, 1f, false)!!
            assertEquals("$font $more", width, laid.layout.getLineWidth(0), width * 0.03f)
        }
    }

    private val WIDTHS = listOf(Triple("Times New Roman", "", 347f), Triple("Times New Roman", "<w:b/>", 368f), Triple("Arial", "", 381f), Triple("Calibri", "<w:i/>", 346f), Triple("Courier New", "", 490f))
}
