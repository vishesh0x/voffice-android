package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Text that does not take the bold or the colour of its style, as the file says it. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class WordStyleTest : ScreenTestBase() {
    private val style = "<w:style w:type=\"paragraph\" w:styleId=\"S\"><w:name w:val=\"S\"/><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr><w:rPr><w:b/><w:sz w:val=\"60\"/><w:color w:val=\"FF0000\"/></w:rPr></w:style>"
    private fun line(pr: String) = p("<w:r><w:rPr>$pr</w:rPr><w:t>MMMM</w:t></w:r>", "<w:pPr><w:pStyle w:val=\"S\"/></w:pPr>")
    private val red = "FF0000"; private val blue = "0000FF"; private val black = "000000"
    /** How much ink of a colour there is: bold letters have more. */
    private fun ink(b: Bitmap, rgb: String): Int { val c = android.graphics.Color.parseColor("#$rgb"); val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }; return px.count { it == c } }
    private fun check(b: Bitmap) {
        val bold = ink(b, red); val thin = ink(b, blue); val auto = ink(b, black)
        assertTrue("bold $bold, not bold $thin", thin > 0 && bold > thin * 1.15f)
        assertEquals("the automatic colour, bold", bold.toFloat(), auto.toFloat(), bold * 0.05f)
    }
    private val body = line("") + line("<w:b w:val=\"0\"/><w:color w:val=\"0000FF\"/>") + line("<w:color w:val=\"auto\"/>")

    @Test fun inPrint() = check(pages(read(body, style)).single())

    @Test fun inTheEditor() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "style.docx").apply { writeBytes(docx(body, style)) }
        shot("doc-style-off") { WordScreen(Uri.fromFile(f), {}, {}) }
        val all = rule.onRoot().captureToImage().asAndroidBitmap(); val r = box(all, red)!!; val u = box(all, blue)!!
        check(Bitmap.createBitmap(all, r.left - 2, r.top - 2, r.width() + 4, (u.bottom - r.top) + 2 * r.height()))
    }

    @Test fun theBoldButtonSwitchesOffTheBoldOfAStyle() {
        val m = read(body, style); val q = m.paras[0]; val look = m.looks.of(q)
        q.sel = TextRange(0, 4); assertTrue(q.isOn(0, look))
        q.toggle(0, look); assertFalse(q.isOn(0, look)); assertEquals(Run.NOT_BOLD, q.runs.single().off)
        q.toggle(0, look); assertTrue(q.isOn(0, look)); assertEquals(0, q.runs.single().off)
        q.sel = TextRange(4); q.toggle(0, look)
        assertFalse("the next letters", q.isOn(0, look)); assertTrue(q.pending!!.off == Run.NOT_BOLD)
    }
}
