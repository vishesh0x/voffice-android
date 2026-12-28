package `in`.visheshraghuvanshi.voffice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.PdfOps
import `in`.visheshraghuvanshi.voffice.core.PdfSource
import `in`.visheshraghuvanshi.voffice.core.RustPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * "Find and redact" with Android's own PDF renderer (the JVM tests have none): after a redaction no part of the word is on the page or
 * in the file. In 2.5.1 the last letters of a bold word stayed visible when the PDF only named a standard font.
 */
@RunWith(AndroidJUnit4::class)
class RedactOnDeviceTest {
    private val fonts = listOf("Helvetica", "Helvetica-Bold", "Helvetica-BoldOblique", "Times-Roman", "Times-Bold", "Times-Italic", "Times-BoldItalic", "Courier-Bold")
    private val secret = "Wilhelmina Montgomery"

    /** One page for each font, with the secret in the middle, at the start and at the end of a line. [shown] false: the secret takes its place but is not drawn. */
    private fun pdf(ctx: Context, name: String, shown: Boolean): File {
        val hide = if (shown) "0 Tr" else "3 Tr"
        val objs = ArrayList<String>()
        val kids = fonts.indices.joinToString(" ") { "${3 + it * 3} 0 R" }
        objs += "<< /Type /Catalog /Pages 2 0 R >>"
        objs += "<< /Type /Pages /Kids [$kids] /Count ${fonts.size} >>"
        for ((i, f) in fonts.withIndex()) {
            val n = 3 + i * 3
            objs += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents ${n + 1} 0 R /Resources << /Font << /F1 ${n + 2} 0 R >> >> >>"
            val c = "BT /F1 14 Tf 40 700 Td (Account holder in Mumbai: ) Tj $hide ($secret) Tj 0 Tr (, signed) Tj " +
                "0 -60 Td $hide ($secret) Tj 0 Tr ( signed) Tj 0 -60 Td (This line has the name at its end: ) Tj $hide ($secret) Tj ET"
            objs += "<< /Length ${c.length} >>\nstream\n$c\nendstream"
            objs += "<< /Type /Font /Subtype /Type1 /BaseFont /$f /Encoding /WinAnsiEncoding >>"
        }
        val out = StringBuilder("%PDF-1.4\n"); val at = ArrayList<Int>()
        objs.forEachIndexed { i, o -> at += out.length; out.append("${i + 1} 0 obj\n$o\nendobj\n") }
        val xref = out.length
        out.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n"); at.forEach { out.append("%010d 00000 n \n".format(java.util.Locale.ROOT, it)) }
        out.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return File(ctx.cacheDir, name).apply { writeText(out.toString(), Charsets.ISO_8859_1) }
    }

    /** Reads [f] page by page: eight page pictures at once would not fit in the memory of a small device. */
    private fun <T> open(ctx: Context, f: File, block: (PdfSource) -> T): T = runBlocking { val s = PdfSource.open(ctx, Uri.fromFile(f)); try { block(s) } finally { s.close() } }

    private fun Bitmap.dark(): BooleanArray {
        val px = IntArray(width * height); getPixels(px, 0, width, 0, 0, width, height)
        return BooleanArray(px.size) { Color.red(px[it]) < 128 }
    }

    private fun Bitmap.light(): IntArray {
        val px = IntArray(width * height); getPixels(px, 0, width, 0, 0, width, height)
        return IntArray(px.size) { Color.red(px[it]) }
    }

    @Test
    fun noLetterOfTheWordStays() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = pdf(ctx, "secret.pdf", shown = true)
        val hits = RustPdf.search(file.path, secret)
        assertEquals("found on every page", fonts.indices.toSet(), hits.keys)
        val boxes = PdfOps.boxesForMatches(hits, emptyMap())
        assertTrue("three on every page", boxes.values.all { it.size == 3 })

        val out = File(ctx.cacheDir, "secret-redacted.pdf")
        open(ctx, file) { s -> PdfOps.redact(ctx, Uri.fromFile(file), boxes, out) { s.render(it, WIDTH) } }

        val without = pdf(ctx, "without.pdf", shown = false)
        for (i in fonts.indices) {
            val bm = open(ctx, out) { it.render(i, WIDTH) }; val w = bm.width; val h = bm.height
            val plain = open(ctx, without) { it.render(i, WIDTH) }
            assertEquals(w, plain.width); assertEquals(h, plain.height)
            val now = bm.dark(); val allowed = plain.light(); val before = open(ctx, file) { it.render(i, WIDTH) }.dark()
            assertTrue("${fonts[i]}: the test page shows the word", before.indices.count { before[it] && allowed[it] > 128 } > 1000)
            fun inBox(x: Int, y: Int) = boxes.getValue(i).any { x >= it.l * w - 4 && x <= it.r * w + 4 && y >= it.t * h - 4 && y <= it.b * h + 4 }
            // Outside the boxes only what the page has without the word: a dark point needs ink of that page next to it (the JPEG makes
            // the grey edge of a letter, or a point next to a black box, a little darker or lighter).
            val left = ArrayList<String>()
            for (y in 1 until h - 1) for (x in 1 until w - 1) if (now[y * w + x] && !inBox(x, y)) {
                val least = (-1..1).minOf { dy -> (-1..1).minOf { dx -> allowed[(y + dy) * w + x + dx] } }
                if (least > 176) left += "$x, $y is ${Color.red(bm.getPixel(x, y))}, without the word $least"
            }
            assertTrue("${fonts[i]}: points of the word that stay visible: $left, boxes ${boxes.getValue(i).map { listOf(it.l * w, it.t * h, it.r * w, it.b * h) }}", left.isEmpty())
        }
        // The words round it can still be selected, on every page.
        assertEquals("the other words are text", fonts.indices.toSet(), RustPdf.search(out.path, "Account holder in Mumbai").keys)
        assertEquals(fonts.indices.toSet(), RustPdf.search(out.path, "This line has the name").keys)
        assertTrue("the word is not in the text of the file", RustPdf.search(out.path, "Montgomery").isEmpty())
        val raw = out.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("nor anywhere in its bytes", raw.contains("Montgomery") || raw.contains("Wilhelmina"))
    }

    private companion object { const val WIDTH = 1000 }
}
