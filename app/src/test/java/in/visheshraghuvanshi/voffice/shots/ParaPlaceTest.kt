package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Indents, tab stops, line heights, lines, colours and list numbers of a Word file, in print and in the editor. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class ParaPlaceTest : ScreenTestBase() {
    private fun m(rgb: String) = "<w:r><w:rPr><w:color w:val=\"$rgb\"/><w:sz w:val=\"44\"/></w:rPr><w:t>MM</w:t></w:r>"
    private val tab = "<w:r><w:tab/></w:r>"
    private fun pr(s: String) = "<w:pPr>$s</w:pPr>"
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"; private val pink = "FF00FF"; private val sky = "00C8FF"; private val yellow = "FFFF00"; private val brown = "804000"

    private val list = "<w:abstractNum w:abstractNumId=\"0\"><w:lvl w:ilvl=\"0\"><w:start w:val=\"3\"/><w:numFmt w:val=\"upperRoman\"/><w:lvlText w:val=\"(%1)\"/><w:pPr><w:ind w:left=\"3000\" w:hanging=\"1000\"/></w:pPr><w:rPr><w:color w:val=\"$brown\"/><w:sz w:val=\"44\"/></w:rPr></w:lvl></w:abstractNum><w:num w:numId=\"1\"><w:abstractNumId w:val=\"0\"/></w:num>"
    private val body =
        p(m(red), pr("<w:spacing w:after=\"0\"/><w:ind w:left=\"1000\" w:firstLine=\"400\"/>")) +
        p(t("a") + tab + m(blue), pr("<w:tabs><w:tab w:val=\"left\" w:pos=\"4000\"/></w:tabs>")) +
        p(t("a") + tab + m(green), pr("<w:tabs><w:tab w:val=\"right\" w:leader=\"dot\" w:pos=\"10000\"/></w:tabs>")) +
        p(m(pink), pr("<w:ind w:right=\"2000\"/><w:jc w:val=\"right\"/>")) +
        p(m(sky), pr("<w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr>")) +
        p(t("x"), pr("<w:shd w:val=\"clear\" w:fill=\"$yellow\"/><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"800\" w:lineRule=\"exact\"/><w:ind w:left=\"2000\" w:right=\"4000\"/>"))

    /** The places of the colours on [b], where the paper starts at [x0] and a point is [k] pixels wide. */
    private fun check(b: Bitmap, x0: Float, k: Float) {
        fun x(pt: Int) = x0 + pt * k
        fun of(rgb: String) = box(b, rgb) ?: throw AssertionError("no $rgb")
        val by = if (k < 1f) 3.5f else 2.5f   // the letters are small in the editor, and their edges soft
        assertEquals("indent and first line", x(120), of(red).left.toFloat(), by)
        assertEquals("left stop", x(250), of(blue).left.toFloat(), by)
        assertEquals("right stop", x(550), of(green).right.toFloat(), if (k < 1f) 5f else 3.5f)
        assertEquals("right indent", x(450), of(pink).right.toFloat(), by)
        assertEquals("the number of the file", x(150), of(brown).left.toFloat(), by + 2 * k)
        assertEquals("the text of the item", x(200), of(sky).left.toFloat(), by)
        val y = of(yellow)
        assertEquals("the colour behind it", x(150), y.left.toFloat(), by); assertEquals(x(350), y.right.toFloat(), by); assertEquals("an exact line", 40 * k, y.height().toFloat(), by)
        // Dots fill the tab before the right stop, and not the other one.
        fun dark(r: Rect, from: Int, to: Int) = (x(from).toInt() until x(to).toInt()).count { px -> (r.top until r.bottom + 2).any { py -> Color.luminance(b.getPixel(px, py)) < 0.7f } }
        assertTrue("dots: ${dark(of(green), 300, 400)}", dark(of(green), 300, 400) >= 10)
        assertEquals("no dots", 0, dark(of(blue), 100, 240))
    }

    @Test fun inPrint() = check(pages(read(body, numbering = list)).single(), 0f, 1f)

    @Test fun inTheEditor() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "places.docx").apply { writeBytes(docx(p(t("Line")).repeat(4) + body, numbering = list)) }
        shot("doc-places") { WordScreen(Uri.fromFile(f), {}, {}) }
        // The paper is 392 px wide, 10 px from the left.
        check(rule.onRoot().captureToImage().asAndroidBitmap(), 10f, 392 / 600f)
        rule.onNode(hasText("(III)")).assertExists()
    }

    @Test fun paragraphsOfOneBoxHaveNoLineBetweenThem() {
        val side = { n: String -> "<w:$n w:val=\"single\" w:sz=\"16\" w:space=\"4\" w:color=\"$red\"/>" }
        val boxed = pr("<w:pBdr>${listOf("top", "left", "bottom", "right").joinToString("") { side(it) }}</w:pBdr><w:spacing w:before=\"0\" w:after=\"400\"/>")
        val b = pages(read(p(t("one"), boxed) + p(t("two"), boxed) + p(t("three")))).single()
        // The lines stand 4 points and their own 2 points outside the text: one box from 44 to 556.
        val r = box(b, red)!!
        assertEquals(44, r.left); assertEquals(556, r.right); assertEquals(50, r.top)
        fun red(x: Int) = (0 until 400).map { Color.red(b.getPixel(x, it)) > 200 && Color.green(b.getPixel(x, it)) < 60 }
        fun lines(x: Int) = red(x).let { l -> l.indices.count { l[it] && (it == 0 || !l[it - 1]) } }
        assertEquals("top and bottom only", 2, lines(300)); assertEquals("the side has no gap", 1, lines(45))
    }

    @Test fun spaceBetweenParagraphsIsTheLargerOne() {
        fun gap(a: Int, c: Int): Int {
            val b = pages(read(p(m(red), pr("<w:spacing w:before=\"0\" w:after=\"${a * 20}\"/>")) + p(m(blue), pr("<w:spacing w:before=\"${c * 20}\" w:after=\"0\"/>")))).single()
            return box(b, blue)!!.top - box(b, red)!!.top
        }
        val none = gap(0, 0)
        assertEquals(none + 30, gap(30, 10)); assertEquals(none + 30, gap(10, 30)); assertEquals(none + 30, gap(30, 30))
    }

    @Test fun textFromTheRightHasItsIndentThere() {
        val b = pages(read(p(m(red), pr("<w:bidi/><w:ind w:left=\"1000\" w:right=\"3000\"/>")))).single()
        // The start of the lines is at the right: 50 points from the margin there.
        assertEquals(500f, box(b, red)!!.right.toFloat(), 2.5f)
    }
}
