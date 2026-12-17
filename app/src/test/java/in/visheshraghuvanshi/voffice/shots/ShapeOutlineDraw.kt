package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import `in`.visheshraghuvanshi.voffice.office.*
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every preset of the Shape menu drawn on a slide from the Rust outlines (filled, outlined, flipped, and lines with arrow heads):
 * each one must put ink in its own cell. With -Pshots the sheet is saved to build/outputs/slides/shapes.png to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ShapeOutlineDraw {
    @Test fun everyMenuShapeDraws() {
        val names = documents.core.slideShapeMenu().flatMap { it.shapes }
        val cols = 12; val rows = (names.size + cols - 1) / cols
        val cell = 90; val w = cols * cell; val h = rows * cell
        val shapes = names.mapIndexed { i, n ->
            val x = (i % cols) * cell + 10f; val y = (i / cols) * cell + 10f
            SShape(x / w, y / h, 70f / w, 60f / h, fill = if (n.contains("onnector") || n == "line") null else 0xFF4F7CAC.toInt(), line = 0xFF181816.toInt(), geom = n).also {
                it.flipH = i % 5 == 4; if (n == "straightConnector1") { it.tail = 1; it.head = 4 }
            }
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Pptx.draw(Canvas(bmp), SlideM(shapes), w.toFloat(), h.toFloat(), w.toFloat())
        names.forEachIndexed { i, n ->
            val x0 = (i % cols) * cell; val y0 = (i / cols) * cell
            var ink = 0
            for (y in y0 + 8 until y0 + 72) for (x in x0 + 8 until x0 + 82) if (bmp.getPixel(x, y) != Color.WHITE) ink++
            assertTrue("$n draws nothing", ink > 20)
        }
        if (System.getProperty("roborazzi.test.record") == "true")
            File("build/outputs/slides").apply { mkdirs() }.resolve("shapes.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
