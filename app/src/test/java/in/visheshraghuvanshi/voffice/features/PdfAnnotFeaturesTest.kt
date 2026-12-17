package `in`.visheshraghuvanshi.voffice.features

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.core.PdfAnnotOps
import `in`.visheshraghuvanshi.voffice.ui.AnnotPages
import `in`.visheshraghuvanshi.voffice.ui.drawAnnots
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The annotation calls the viewer and the annotate screen use (PdfAnnotOps), against the host build of the Rust core. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfAnnotFeaturesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val outDir = File(System.getProperty("user.dir"), "build/outputs/pdf-features").apply { mkdirs() }
    private fun res(path: String) = File(javaClass.classLoader!!.getResource(path).toURI())
    private val letter get() = res("corpus/letter.pdf")
    private fun out(name: String) = File(outDir, "$name.pdf").also { it.delete() }

    private fun annotated(): File {
        val pic = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val items = listOf(
            PdfAnnotOps.ink(listOf(listOf(0.1f to 0.1f, 0.2f to 0.15f, 0.3f to 0.1f), listOf(0.5f to 0.5f)), listOf(listOf(1f, 2f, 3f), listOf(2f)), 2f, 0x2F5DD0, 1f, false),
            PdfAnnotOps.ink(listOf(listOf(0.1f to 0.3f, 0.4f to 0.3f)), null, 14f, 0xFDD835, 0.35f, true),
            PdfAnnotOps.line(0.1f, 0.6f, 0.4f, 0.7f, 2f, 0xC62828, 1f, arrow = true),
            PdfAnnotOps.shape(false, 0.6f, 0.1f, 0.8f, 0.2f, 2f, 0x2E7D32, 0.5f),
            PdfAnnotOps.shape(true, 0.6f, 0.3f, 0.8f, 0.4f, 2f, 0x2E7D32, 1f, fill = 0xFFFF00),
            PdfAnnotOps.freeText(0.1f, 0.8f, 0.5f, 0.85f, "Typed note", 12f, 0x181816),
            PdfAnnotOps.callout(0.7f, 0.6f, 0.55f, 0.75f, 0.9f, 0.8f, "Look here", 11f, 0xC62828),
            PdfAnnotOps.stamp(0.55f, 0.85f, 0.85f, 0.9f, "Approved", 0x2E7D32),
            PdfAnnotOps.stamp(0.1f, 0.9f, 0.2f, 0.95f, "Signature", 0, picture = pic),
        )
        val o = out("annots-added")
        PdfAnnotOps.add(letter.path, 0, items, "Tester", o.path)
        return o
    }

    @Test fun addedAnnotationsAreListedAndDrawn() {
        val f = annotated()
        val list = PdfAnnotOps.list(f.path)
        assertEquals(listOf("Ink", "Ink", "Line", "Square", "Circle", "FreeText", "FreeTextCallout", "Stamp", "Stamp"), list.map { it.kind })
        assertTrue(list.all { it.page == 0u && it.author == "Tester" })
        assertEquals("Approved", list[7].label)
        val d = PdfAnnotOps.display(f.path, 0)
        assertEquals(listOf("ink", "ink", "line", "rect", "ellipse", "text", "callout", "stamp", "stamp"), d.map { it.kind })
        // Two strokes, with a width for each point (pen pressure) on the first annotation only.
        assertEquals(listOf(3u, 1u), d[0].strokeLens)
        assertEquals(4, d[0].widths.size)
        assertTrue(d[1].widths.isEmpty())
        assertEquals(0.35f, d[1].opacity, 0.01f)
        assertTrue(d[2].arrowEnd)
        assertEquals(0xFFFF00L, d[4].fill)
        assertEquals("Typed note", d[5].text)
        assertEquals(0.7f, d[6].points[0], 0.01f)
        assertTrue(d[8].hasPicture)
        val pic = PdfAnnotOps.picture(f.path, 0, d[8].index.toInt())
        assertNotNull(pic); assertEquals(4, pic!!.width); assertEquals(2, pic.height)
        assertEquals(Color.RED, pic.getPixel(1, 1))
        val pages = runBlocking { AnnotPages.open(f.path) }
        assertNotNull(pages); assertEquals(setOf(0), pages!!.pages)
        assertEquals(9, runBlocking { pages.load(0) }!!.items.size)
        assertNull(runBlocking { pages.load(1) })
    }

    @Test fun eraseDeleteAndFlatten() {
        val f = annotated()
        val erased = out("annots-erased")
        val n = PdfAnnotOps.eraseAt(f.path, 0, 0.25f, 0.6499f, 0.02f, erased.path)
        assertEquals(1, n)
        assertEquals(8, PdfAnnotOps.list(erased.path).size)
        val deleted = PdfAnnotOps.delete(ctx, Uri.fromFile(f), listOf(0 to PdfAnnotOps.list(f.path)[0].index.toInt()), out("annots-deleted"))
        assertEquals(8, PdfAnnotOps.list(deleted.path).size)
        val flat = PdfAnnotOps.flatten(ctx, Uri.fromFile(f), out("annots-flat"))
        assertTrue(PdfAnnotOps.list(flat.path).isEmpty())
        assertNull(runBlocking { AnnotPages.open(flat.path) })
    }

    /** The viewer's drawing of the display list puts each mark where the core says it is. */
    @Test fun displayListDrawsOnACanvas() {
        val f = annotated()
        val d = PdfAnnotOps.display(f.path, 0)
        val pics = d.filter { it.hasPicture }.associate { it.index.toInt() to PdfAnnotOps.picture(f.path, 0, it.index.toInt())!!.asImageBitmap() }
        val img = ImageBitmap(400, 560)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(400f, 560f)) { drawAnnots(d, pics) }
        val px = img.asAndroidBitmap()
        fun at(x: Float, y: Float) = px.getPixel((x * 400).toInt(), (y * 560).toInt())
        assertEquals(0xC6, Color.red(at(0.25f, 0.65f)))         // the red arrow line
        assertEquals(Color.RED, at(0.15f, 0.925f))                // the picture stamp
        assertEquals(0xFF, Color.alpha(at(0.7f, 0.35f)))          // the filled ellipse
        assertEquals(0, Color.alpha(at(0.05f, 0.05f)))            // nothing where there is no mark
    }

    @Test fun linksOfAPlainLetter() {
        // The letter has no links; reading them must not fail.
        assertTrue(PdfAnnotOps.links(letter.path).isEmpty())
    }
}
