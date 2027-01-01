package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import documents.core.DeckRecolor
import documents.core.DeckTile
import `in`.visheshraghuvanshi.voffice.office.Picture
import `in`.visheshraghuvanshi.voffice.office.Pptx
import `in`.visheshraghuvanshi.voffice.office.SLine
import `in`.visheshraghuvanshi.voffice.office.SShape
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.SlideText
import `in`.visheshraghuvanshi.voffice.office.draw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

/** Pictures that repeat, pictures with other colours, and the place of text in a shape, as the file says them. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class SlideLookTest : ScreenTestBase() {
    private fun slide(vararg sh: SShape): Bitmap = Bitmap.createBitmap(1000, 500, Bitmap.Config.ARGB_8888).also { Pptx.draw(Canvas(it), SlideM(sh.toList()), 1000f, 500f, 1000f) }

    /** A picture of 20 x 20 pixels: red at the left and blue at the right. */
    private val two = Picture.of(ByteArrayOutputStream().also { os ->
        Bitmap.createBitmap(IntArray(400) { if (it % 20 < 10) Color.RED else Color.BLUE }, 20, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, os)
    }.toByteArray())!!

    private fun tile(x: Int, y: Int, dx: Float = 0f, flip: Boolean = false) = DeckTile(40f, 40f, dx, 0f, x.toUByte(), y.toUByte(), flip, false)

    @Test fun aPictureRepeats() {
        fun row(t: DeckTile) = slide(SShape(0.1f, 0.2f, 0.1f, 0.2f, image = two).also { it.tile = t }).let { b -> (100 until 200 step 10).map { if (b.getPixel(it + 5, 150) == Color.RED) 'r' else if (b.getPixel(it + 5, 150) == Color.BLUE) 'b' else '?' }.joinToString("") }
        assertEquals("from the left", "rrbbrrbbrr", row(tile(0, 0)))
        assertEquals("from the right", "bbrrbbrrbb", row(tile(2, 0)))
        assertEquals("from the middle, and moved", "bbrrbbrrbb", row(tile(1, 1, dx = -10f)))
        assertEquals("mirrored", "rrbbbbrrrr", row(tile(0, 0, flip = true)))
        val b = slide(SShape(0.1f, 0.2f, 0.1f, 0.2f, image = two).also { it.tile = tile(0, 0) })
        assertEquals("only in its shape", Color.WHITE, b.getPixel(205, 150)); assertEquals(Color.WHITE, b.getPixel(150, 205))
        // A round shape cuts it.
        val round = slide(SShape(0.1f, 0.2f, 0.1f, 0.2f, image = two, geom = "ellipse").also { it.tile = tile(0, 0) })
        assertEquals(Color.WHITE, round.getPixel(104, 104)); assertEquals(Color.RED, round.getPixel(145, 150))
    }

    @Test fun aPictureTakesOtherColours() {
        val b = slide(SShape(0.1f, 0.2f, 0.1f, 0.2f, image = two).also { it.recolor = listOf(DeckRecolor.Swap(Color.RED, Color.GREEN)) })
        assertEquals(Color.GREEN, b.getPixel(120, 150)); assertEquals(Color.BLUE, b.getPixel(180, 150))
        val gray = slide(SShape(0.1f, 0.2f, 0.1f, 0.2f, image = two).also { it.recolor = listOf(DeckRecolor.Gray) }).getPixel(120, 150)
        assertTrue(Color.red(gray) == Color.green(gray) && Color.red(gray) in 40..70)
    }

    private fun words(sh: SShape): Rect {
        val b = slide(sh); var r: Rect? = null
        for (y in 0 until b.height) for (x in 0 until b.width) if (b.getPixel(x, y) != Color.WHITE) r = r?.apply { union(x, y) } ?: Rect(x, y, x, y)
        return r!!
    }

    @Test fun textStandsWhereTheShapeHasItsPlace() {
        val line = listOf(SLine("Hello", 20f, align = 0))
        val plain = words(SShape(0.1f, 0.2f, 0.4f, 0.4f, line, anchor = 0))
        // The box in an ellipse of 400 x 200 starts 400 x (1 - 0.7071) / 2 = 58.6 from the left and 29.3 from the top.
        val round = words(SShape(0.1f, 0.2f, 0.4f, 0.4f, line, anchor = 0, geom = "ellipse"))
        assertEquals(58.6f, (round.left - plain.left).toFloat(), 2f); assertEquals(29.3f, (round.top - plain.top).toFloat(), 2f)
        // The own box of a drawn shape.
        val own = words(SShape(0.1f, 0.2f, 0.4f, 0.4f, line, anchor = 0).also { it.textBox = listOf(0.5f, 0.25f, 0.5f, 0.75f) })
        assertEquals(200f, (own.left - plain.left).toFloat(), 2f); assertEquals(50f, (own.top - plain.top).toFloat(), 2f)
        // Text that is turned has the same box: it runs down from the top, beside the right edge.
        val turned = words(SShape(0.1f, 0.2f, 0.4f, 0.4f, line, anchor = 0).also { it.textBox = listOf(0.25f, 0.5f, 0.5f, 0.5f); it.textTurn = 90f })
        assertTrue("$turned", turned.top in 200..212 && turned.right in 375..400)
        // The editor puts its text at the same height.
        val sh = SShape(0.1f, 0.2f, 0.4f, 0.4f, line, anchor = 0, geom = "ellipse"); val laid = SlideText.lay(sh, 400f, 200f, 1f, false)!!
        assertEquals(laid.top, SlideText.top(sh, laid.layout.height.toFloat(), 400f, 200f, 1f), 0.01f)
    }
}
