package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.Runs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** Looks of Japanese and Chinese text in print: small letters over it, two lines in one, a sign around a letter, and text that fits. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordAsianTest {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"
    private val none = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>"
    private fun run(t: String, rgb: String, more: String = "") = "<w:r><w:rPr><w:b/><w:color w:val=\"$rgb\"/><w:sz w:val=\"80\"/>$more</w:rPr><w:t xml:space=\"preserve\">$t</w:t></w:r>"
    private fun ruby(over: String, t: String, rgb: String, align: String = "center", raise: Int = 76) = "<w:r><w:ruby><w:rubyPr><w:rubyAlign w:val=\"$align\"/><w:hps w:val=\"40\"/><w:hpsRaise w:val=\"$raise\"/><w:hpsBaseText w:val=\"80\"/><w:lid w:val=\"ja-JP\"/></w:rubyPr><w:rt><w:r><w:rPr><w:sz w:val=\"40\"/></w:rPr><w:t>$over</w:t></w:r></w:rt><w:rubyBase>${run(t, rgb)}</w:rubyBase></w:ruby></w:r>"
    private fun eq(i: String, rgb: String) = listOf("<w:fldChar w:fldCharType=\"begin\"/>", "<w:instrText>$i</w:instrText>", "<w:fldChar w:fldCharType=\"end\"/>").joinToString("") { "<w:r><w:rPr><w:b/><w:color w:val=\"$rgb\"/><w:sz w:val=\"80\"/></w:rPr>$it</w:r>" }
    private fun model(body: String): DocModel = Formats.readDoc(docx(body).inputStream(), "docx")
    private fun print(vararg paras: String): Bitmap = sheets(model(paras.joinToString("") { p(it, none) }))[0]
    private fun Bitmap.at(rgb: String) = box(this, rgb)!!

    @Test fun smallLettersStandOverTheText() {
        val b = print(run("H", blue) + ruby("HH", "HHH", red), run("H", green)); val plain = print(run("H", blue) + run("HHH", red), run("H", green))
        val h = plain.at(blue).height()
        assertEquals("one line of letters", b.at(blue).bottom.toFloat(), b.at(red).bottom.toFloat(), 1f)
        assertEquals("38 points over it, with letters half as high", b.at(blue).bottom - 38 - h / 2f, b.at(red).top.toFloat(), 1.5f)
        assertEquals("the text stays as wide", plain.at(red).width().toFloat(), b.at(red).width().toFloat(), 1f)
        assertTrue("the next line makes room: ${plain.at(green)} ${b.at(green)}", b.at(green).top - plain.at(green).top in 4..22)
        // In the middle of the text, which is wider.
        val over = Bitmap.createBitmap(b, 0, 0, b.width, b.at(blue).top - 1).at(red)
        assertEquals(b.at(red).exactCenterX(), over.exactCenterX(), 1.5f); assertTrue("$over ${b.at(red)}", over.width() < b.at(red).width() * 0.5f)
        val left = print(run("H", blue) + ruby("HH", "HHH", red, "left"))
        assertEquals(left.at(red).left.toFloat(), Bitmap.createBitmap(left, 0, 0, b.width, left.at(blue).top - 1).at(red).left.toFloat(), 1.5f)
    }

    @Test fun textUnderLongLettersGetsTheirWidth() {
        val b = print(ruby("HHHHHH", "H", red) + run("H", blue)); val one = print(run("H", red)).at(red).width()
        assertTrue("${b.at(red)} ${b.at(blue)}", b.at(red).width() > one * 2.5f && b.at(blue).left >= b.at(red).right)
    }

    @Test fun twoLinesStandInOne() {
        val b = print(run("H", blue) + run("HHHHHHHH", red, "<w:eastAsianLayout w:id=\"1\" w:combine=\"1\" w:combineBrackets=\"round\"/>"), run("H", green))
        val plain = print(run("H", blue) + run("HHHHHHHH", red), run("H", green))
        assertTrue("about a quarter as wide, and the signs", b.at(red).width() < plain.at(red).width() * 0.45f)
        assertEquals("the line is as high as before", plain.at(green).top.toFloat(), b.at(green).top.toFloat(), 1f)
        val long = print(run("H", blue) + run("HHH ".repeat(120), red, "<w:eastAsianLayout w:id=\"1\" w:combine=\"1\"/>"))
        assertTrue("one that is longer than the line goes on in the next: ${long.at(red)}", long.at(red).right <= 546 && long.at(red).height() > 40)
    }

    @Test fun lettersInTwoLinesAndASignAround() {
        val plain = print(run("HHHH", red)).at(red)
        val two = print(eq("EQ \\o(\\s\\up 5(HH),\\s\\do 2(HH))", red)).at(red)
        assertEquals("two letters of half the size", plain.width() / 4f, two.width().toFloat(), 2f)
        val o = print(run("O", red)).at(red); val round = print(eq("EQ \\o\\ac(O,1)", red)).at(red)
        near("the sign holds the number", o, round)
    }

    @Test fun textFitsItsWidth() {
        for (t in listOf("HH", "HHHHHHHHHHHH")) {
            val b = print(run("H", blue) + run(t, red, "<w:fitText w:val=\"4000\" w:id=\"7\"/>") + run("H", green))
            assertEquals(t, 200f, (b.at(green).left - b.at(blue).right).toFloat(), 9f); assertTrue("${b.at(red)}", b.at(red).width() in 190..200)
        }
    }

    @Test fun aSaveKeepsThemWithWhatIsTyped() {
        val m = model(p(run("H", blue) + ruby("にほん", "日本", red), none)); val q = m.paras[0]
        q.runs = Runs.edit(q.runs, "HH日本", null); q.runs = Runs.edit(q.runs, "HH日国本", null)
        val back = Formats.readDoc(ByteArrayOutputStream().also { Docx.write(m, it) }.toByteArray().inputStream(), "docx").paras[0]
        assertEquals(listOf("HH", "日国本"), back.runs.map { it.text })
        assertEquals("にほん", (back.runs[1].asian!!.look as documents.core.DocAsianLook.Ruby).text)
    }
}

/** The same in the editor: the small letters stand over their text, also in a cell of a table. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class WordAsianScreenTest : MacroTestBase() {
    private fun run(t: String, rgb: String, more: String = "") = "<w:r><w:rPr><w:b/><w:color w:val=\"$rgb\"/><w:sz w:val=\"60\"/>$more</w:rPr><w:t xml:space=\"preserve\">$t</w:t></w:r>"
    private fun ruby(over: String, t: String, rgb: String) = "<w:r><w:ruby><w:rubyPr><w:rubyAlign w:val=\"center\"/><w:hps w:val=\"30\"/><w:hpsRaise w:val=\"58\"/><w:hpsBaseText w:val=\"60\"/><w:lid w:val=\"ja-JP\"/></w:rubyPr><w:rt><w:r><w:t>$over</w:t></w:r></w:rt><w:rubyBase>${run(t, rgb)}</w:rubyBase></w:ruby></w:r>"

    @Test fun theyStandOverTheTextInTheEditor() {
        val cell = { x: String -> "<w:tc><w:p>$x</w:p></w:tc>" }
        val f = java.io.File.createTempFile("asian", ".docx").also { it.deleteOnExit() }
        f.writeBytes(docx(p(run("H", "0000FF") + ruby("HHHHHHHH", "HH", "FF0000") + run("H", "0000FF"), "") + "<w:tbl><w:tblPr><w:tblW w:w=\"5000\" w:type=\"pct\"/></w:tblPr><w:tr>${cell(ruby("HH", "HHH", "00C000"))}${cell(run("x", "000000"))}</w:tr></w:tbl>" + p(run("fit", "C000C0", "<w:fitText w:val=\"4000\" w:id=\"7\"/>"), "")))
        shot("asian") { `in`.visheshraghuvanshi.voffice.ui.WordScreen(android.net.Uri.fromFile(f), {}, {}) }
        val b = rule.onRoot().captureToImage().asAndroidBitmap()
        val blue = box(b, "0000FF")!!; val red = box(b, "FF0000")!!; val green = box(b, "00C000")!!
        assertEquals("one line of letters: $blue $red", blue.bottom.toFloat(), red.bottom.toFloat(), 2f)
        assertTrue("letters over them: $blue $red", red.top < blue.top - blue.height() / 2)
        assertTrue("the text has the room of the long letters: $blue $red", red.left > blue.left && red.right < blue.right + 2)
        assertTrue("in a cell too: $green", green.height() > blue.height() * 1.5f)
    }
}
