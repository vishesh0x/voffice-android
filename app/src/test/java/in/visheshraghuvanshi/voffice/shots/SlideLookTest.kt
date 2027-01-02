package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import documents.core.DeckRecolor
import documents.core.DeckTile
import documents.core.SlideEffects
import documents.core.SlideMirror
import documents.core.SlideShadow
import documents.core.SlideShapeStyle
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

    private fun shade(scale: Float = 1f, fromX: Float = 0.5f, fromY: Float = 0.5f) =
        SlideShapeStyle(null, null, SlideShadow(Color.GREEN, 0f, 20f, 0f, scale, scale, fromX, fromY), false, false)

    @Test fun aShadowCanBeLargerThanItsShape() {
        // A box of 200 x 100 at 100, 100, with a shadow 20 to the right.
        fun at(l: SlideShapeStyle, x: Int, y: Int) = slide(SShape(0.1f, 0.2f, 0.2f, 0.2f, fill = Color.RED, look = l)).getPixel(x, y)
        assertEquals(Color.GREEN, at(shade(), 310, 150)); assertEquals(Color.WHITE, at(shade(), 330, 150)); assertEquals(Color.WHITE, at(shade(), 200, 205))
        // Twice as large from the middle: 20 to 420 and 50 to 250. From the top left corner: 120 to 520 and 100 to 300.
        assertEquals(Color.GREEN, at(shade(2f), 30, 60)); assertEquals(Color.GREEN, at(shade(2f), 410, 240)); assertEquals(Color.WHITE, at(shade(2f), 430, 150))
        assertEquals(Color.WHITE, at(shade(2f, 0f, 0f), 200, 90)); assertEquals(Color.GREEN, at(shade(2f, 0f, 0f), 510, 290))
    }

    @Test fun aPictureWithClearPartsHasTheShadowOfWhatShows() {
        fun half(clear: Int) = Picture.of(ByteArrayOutputStream().also { os ->
            Bitmap.createBitmap(IntArray(400) { if (it % 20 < 10) Color.RED else clear }, 20, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, os)
        }.toByteArray())!!
        fun at(clear: Int, x: Int, fill: Int? = null) = slide(SShape(0.1f, 0.2f, 0.2f, 0.2f, image = half(clear), fill = fill, look = shade())).getPixel(x, 150)
        // The left half shows: its shadow goes from 120 to 220.
        assertEquals(Color.GREEN, at(Color.TRANSPARENT, 210)); assertEquals(Color.WHITE, at(Color.TRANSPARENT, 250)); assertEquals(Color.WHITE, at(Color.TRANSPARENT, 310))
        assertEquals("a full picture", Color.GREEN, at(Color.BLUE, 310))
        assertEquals("a fill behind it", Color.GREEN, at(Color.TRANSPARENT, 310, Color.YELLOW))
    }

    @Test fun lightSoftEdgesAShadowInAShapeAndItsMirror() {
        fun box(glowPt: Float = 0f, soft: Float = 0f, inner: SlideShadow? = null, mirror: SlideMirror? = null, image: Picture? = null) =
            slide(SShape(0.1f, 0.2f, 0.2f, 0.2f, fill = Color.RED, image = image, look = SlideShapeStyle(null, null, null, false, false, SlideEffects(Color.GREEN, glowPt, soft, inner, mirror))))
        fun green(p: Int) = Color.green(p) > 200 && Color.red(p) < 240
        // A red box of 200 x 100 at 100, 100.
        box(glowPt = 30f).let { b ->
            assertTrue(green(b.getPixel(304, 150)) && green(b.getPixel(200, 96))); assertEquals(Color.RED, b.getPixel(200, 150)); assertEquals(Color.WHITE, b.getPixel(350, 150))
            assertTrue("it gets weaker", Color.red(b.getPixel(303, 150)) < Color.red(b.getPixel(318, 150)))
        }
        for (pic in listOf(null, two)) box(soft = 10f, image = pic).let { b ->
            assertTrue("nothing at the edge", Color.green(b.getPixel(101, 150)) > 220); assertEquals("${pic != null}", Color.RED, b.getPixel(150, 150))
            assertTrue("half on the way", Color.green(b.getPixel(110, 150)) in 90..165)
        }
        box(inner = SlideShadow(Color.BLACK, 0f, 10f, 0f)).let { b ->
            assertEquals("the hole is moved to the right", Color.BLACK, b.getPixel(104, 150)); assertEquals(Color.RED, b.getPixel(115, 150)); assertEquals(Color.RED, b.getPixel(296, 150)); assertEquals(Color.WHITE, b.getPixel(97, 150))
        }
        box(mirror = SlideMirror(10f, 0f, 0.5f, 0f, 0f, 0.5f)).let { b ->
            assertEquals("it starts 10 under the box", Color.WHITE, b.getPixel(200, 205)); assertTrue(b.getPixel(200, 212).let { Color.red(it) > 250 && Color.green(it) in 120..150 })
            assertTrue(Color.green(b.getPixel(200, 240)) in 180..215); assertEquals("and ends at half of its height", Color.WHITE, b.getPixel(200, 262))
        }
        // It is upside down: the picture on top of a box is the lowest in its mirror.
        val b = slide(SShape(0.1f, 0.2f, 0.2f, 0.2f, listOf(SLine("HHHH", 30f, align = 0)), anchor = 0, fill = Color.RED, look = SlideShapeStyle(null, null, null, false, false, SlideEffects(0, 0f, 0f, null, SlideMirror(0f, 0f, 1f, 1f, 0f, 1f)))))
        fun dark(y: Int) = (100 until 300).count { b.getPixel(it, y) != Color.RED }
        assertTrue(dark(120) > 5 && dark(280) > 5 && dark(220) == 0)
    }
}
