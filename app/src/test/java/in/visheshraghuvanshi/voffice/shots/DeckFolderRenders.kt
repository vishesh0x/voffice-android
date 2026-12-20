package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.office.draw
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every slide of every deck in a folder drawn by Pptx.draw, to compare with another program's pictures of the same slides
 * (only with -Psamples=/path/to/folder -Pshots; pictures go to build/outputs/decks/<deck>/<n>.png).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class DeckFolderRenders {
    @Test fun render() {
        val dir = System.getProperty("samples.dir")?.let(::File)?.takeIf { it.isDirectory }
        assumeTrue(dir != null && System.getProperty("roborazzi.test.record") == "true")
        val only = System.getProperty("decks.only")
        for (f in dir!!.listFiles()!!.filter { it.extension in setOf("pptx", "odp") && (only == null || only in it.name) }.sortedBy { it.name }) {
            val out = File("build/outputs/decks/${f.nameWithoutExtension}").apply { mkdirs() }
            val t0 = System.currentTimeMillis()
            val d = runCatching {
                val z = f.inputStream().use { readZip(it, maxTotal = 1_000_000_000L) }
                if (f.extension == "odp") OdpDoc(z).deck() else PptxDoc(z).deck()
            }.getOrElse { println("DECK ${f.name}: cannot open: $it"); continue }
            val t1 = System.currentTimeMillis()
            d.slides.forEachIndexed { i, s ->
                val w = 960; val h = (w * d.hPt / d.wPt).toInt()
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val s0 = System.currentTimeMillis()
                Pptx.draw(Canvas(bmp), s, w.toFloat(), h.toFloat(), d.wPt)
                println("DECK ${f.name} slide ${i + 1}: ${System.currentTimeMillis() - s0} ms, ${s.shapes.size} shapes, fx=${s.fx?.kind} ${s.fx?.durationMs}ms, anims=${s.anims.size}")
                File(out, "${i + 1}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            println("DECK ${f.name}: ${d.slides.size} slides, open ${t1 - t0} ms, ${d.wPt}x${d.hPt} pt")
        }
    }
}
