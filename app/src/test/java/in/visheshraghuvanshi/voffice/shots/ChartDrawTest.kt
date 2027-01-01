package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.Pptx
import `in`.visheshraghuvanshi.voffice.office.SChart
import `in`.visheshraghuvanshi.voffice.office.SShape
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.draw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** A chart on a slide has its columns or parts, its numbers, its names and its legend. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class ChartDrawTest : ScreenTestBase() {
    private val blue = 0xFF4472C4.toInt(); private val orange = 0xFFED7D31.toInt()

    private fun slide(chart: SChart, bg: Int = Color.WHITE): Bitmap {
        val b = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
        Pptx.draw(Canvas(b), SlideM(listOf(SShape(0.25f, 0.25f, 0.5f, 0.5f, chart = chart)), bg = bg), 960f, 540f, 960f)
        return b
    }

    private fun Bitmap.box(c: Int, inside: Rect = Rect(0, 0, width, height)): Rect? {
        var r: Rect? = null
        for (y in inside.top until inside.bottom) for (x in inside.left until inside.right) if (getPixel(x, y) == c) r = r?.apply { union(x, y); union(x + 1, y + 1) } ?: Rect(x, y, x + 1, y + 1)
        return r
    }

    @Test fun columnsStandOnTheirAxis() {
        val b = slide(SChart(0, listOf("North", "South"), listOf("A" to listOf(10.0, 20.0), "B" to listOf(5.0, 15.0)), "Sales"))
        // The names of the legend have small boxes: the columns are the area in the middle.
        val plot = Rect(290, 170, 700, 365)
        val all = b.box(blue, plot)!!; val first = b.box(blue, Rect(plot.left, plot.top, all.centerX(), plot.bottom))!!
        assertEquals("the second one is twice as high", 2f, all.height() / first.height().toFloat(), 0.1f)
        assertEquals("on one line", all.bottom, b.box(orange, plot)!!.bottom)
        assertTrue("nothing is out of its place", b.box(blue)!!.let { it.left >= 240 && it.right <= 720 && it.top >= 135 && it.bottom <= 405 })
        // The title is over the plot, and the names are under it.
        fun ink(r: Rect) = (r.top until r.bottom).sumOf { y -> (r.left until r.right).count { x -> Color.luminance(b.getPixel(x, y)) < 0.3f } }
        assertTrue("title", ink(Rect(400, 135, 560, 165)) > 50)
        assertTrue("names", ink(Rect(300, all.bottom + 3, 700, 370)) > 50)
    }

    @Test fun aPieHasItsParts() {
        val b = slide(SChart(3, listOf("x", "y"), listOf("A" to listOf(3.0, 1.0))))
        val r = b.box(blue)!!; val cx = r.centerX(); val cy = r.centerY()
        assertEquals("the quarter at the left of the top", orange, b.getPixel(cx - r.width() / 5, cy - r.height() / 5))
        assertEquals(blue, b.getPixel(cx + r.width() / 5, cy + r.height() / 5))
    }

    @Test fun onADarkSlideTheWordsAreWhite() {
        val b = slide(SChart(0, listOf("North"), listOf("A" to listOf(1.0)), "Sales"), Color.BLACK)
        assertTrue(b.box(Color.WHITE, Rect(400, 135, 560, 165)) != null)
    }
}
