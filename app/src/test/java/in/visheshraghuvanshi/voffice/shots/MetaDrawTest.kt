package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.office.AndroidPictures
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.ImageBlock
import `in`.visheshraghuvanshi.voffice.office.Picture
import `in`.visheshraghuvanshi.voffice.office.layoutPages
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The WMF, EMF and SVG pictures of files from Windows programs show as other pictures do. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class MetaDrawTest : ScreenTestBase() {
    private fun rec(func: Int, vararg words: Int): ByteArray = ByteBuffer.allocate(6 + words.size * 2).order(ByteOrder.LITTLE_ENDIAN).run {
        putInt(words.size + 3); putShort(func.toShort()); words.forEach { putShort(it.toShort()) }; array()
    }

    /** A WMF picture of 1 x 1 inch: its left half is red, and the word in the right half is black. */
    private fun wmf(word: String = ""): ByteArray {
        val out = ByteArrayOutputStream()
        ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN).run {
            putInt(0x9AC6CDD7.toInt()); intArrayOf(0, 0, 0, 1000, 1000, 1000, 0, 0, 0).forEach { putShort(it.toShort()) }
            intArrayOf(1, 9, 0x300, 0, 0, 0, 0, 0, 0).forEach { putShort(it.toShort()) }; out.write(array())
        }
        out.write(rec(0x020B, 0, 0)); out.write(rec(0x020C, 1000, 1000))
        out.write(rec(0x02FC, 0, 0x00FF, 0, 0)); out.write(rec(0x02FA, 5, 0, 0, 0, 0)); out.write(rec(0x012D, 0)); out.write(rec(0x012D, 1))
        out.write(rec(0x0324, 4, 0, 0, 500, 0, 500, 1000, 0, 1000))
        if (word.isNotEmpty()) {
            // A font 200 units high, and then the word.
            out.write(rec(0x02FB, -200, 0, 0, 0, 700, 0, 0, 0, 0, 0x7241, 0x6169, 0x006C)); out.write(rec(0x012D, 2))
            out.write(rec(0x0521, word.length, *word.padEnd(word.length + word.length % 2, '\u0000').chunked(2).map { it[0].code or (it[1].code shl 8) }.toIntArray(), 500, 600))
        }
        out.write(rec(0)); return out.toByteArray()
    }

    private fun Bitmap.at(fx: Float, fy: Float) = getPixel((width * fx).toInt(), (height * fy).toInt())

    @Test fun aWindowsPictureBecomesPixels() {
        val b = ImageProc.decodeBytes(wmf("Hi"), 1600)!!
        assertEquals("as wide as high", b.width, b.height); assertTrue("${b.width} pixels", b.width in 280..1600)
        assertEquals(Color.RED, b.at(0.25f, 0.5f)); assertEquals("nothing there", 0, Color.alpha(b.at(0.75f, 0.9f)))
        var dark = 0
        for (y in 0 until b.height) for (x in b.width * 11 / 20 until b.width) if (b.getPixel(x, y) == Color.BLACK) dark++
        assertTrue("the word shows: $dark", dark > 20)
        assertTrue("small when it is asked small", ImageProc.decodeBytes(wmf(), 100)!!.width <= 101)
        assertNull("no picture at all", ImageProc.decodeBytes(ByteArray(200), 1600))
    }

    @Test fun anSvgPictureBecomesPixels() {
        val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"96\" height=\"48\"><rect width=\"48\" height=\"48\" fill=\"#00ff00\"/><path d=\"M48 0 H96 V48 H48 Z\" fill=\"#0000ff\"/></svg>"
        val b = ImageProc.decodeBytes(svg.toByteArray(), 1600)!!
        assertEquals(b.height * 2, b.width); assertEquals(Color.GREEN, b.at(0.25f, 0.5f)); assertEquals(Color.BLUE, b.at(0.75f, 0.5f))
    }

    @Test fun aSlideDrawsIt() {
        val p = Picture.of(wmf())!!
        assertEquals(96 to 96, p.width to p.height)
        assertEquals(Color.RED, AndroidPictures.bitmap(p, 300)!!.at(0.25f, 0.5f))
    }

    @Test fun anInsertedOneIsPng() {
        val im = ImageBlock.from(wmf())!!
        assertEquals("png", im.ext); assertTrue(im.smaller)
        assertEquals(Color.RED, BitmapFactory.decodeByteArray(im.bytes, 0, im.bytes.size).at(0.25f, 0.5f))
    }

    private fun docx(pic: ByteArray): ByteArray {
        val rel = "http://schemas.openxmlformats.org/package/2006/relationships"; val off = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val a = "http://schemas.openxmlformats.org/drawingml/2006"
        val doc = "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:wp=\"$a/wordprocessingDrawing\" xmlns:a=\"$a/main\" xmlns:pic=\"$a/picture\" xmlns:r=\"$off\"><w:body><w:p><w:r><w:t>Before</w:t></w:r></w:p>" +
            "<w:p><w:r><w:drawing><wp:inline><wp:extent cx=\"2540000\" cy=\"2540000\"/><wp:docPr id=\"1\" name=\"x\"/><a:graphic><a:graphicData uri=\"$a/picture\"><pic:pic><pic:nvPicPr><pic:cNvPr id=\"1\" name=\"x\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"p1\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"2540000\" cy=\"2540000\"/></a:xfrm><a:prstGeom prst=\"rect\"/></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>" +
            "<w:sectPr><w:pgSz w:w=\"12000\" w:h=\"16000\"/><w:pgMar w:left=\"1000\" w:right=\"1000\" w:top=\"1000\" w:bottom=\"1000\"/></w:sectPr></w:body></w:document>"
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((n, s) in listOf(
                "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"wmf\" ContentType=\"image/x-wmf\"/></Types>".toByteArray(),
                "_rels/.rels" to "<Relationships xmlns=\"$rel\"><Relationship Id=\"a\" Type=\"$off/officeDocument\" Target=\"word/document.xml\"/></Relationships>".toByteArray(),
                "word/_rels/document.xml.rels" to "<Relationships xmlns=\"$rel\"><Relationship Id=\"p1\" Type=\"$off/image\" Target=\"media/image1.wmf\"/></Relationships>".toByteArray(),
                "word/document.xml" to doc.toByteArray(), "word/media/image1.wmf" to pic,
            )) { z.putNextEntry(ZipEntry(n)); z.write(s); z.closeEntry() }
        }
        return out.toByteArray()
    }

    @Test fun aWordFileShowsItAndKeepsIt() {
        val pic = wmf(); val m = Formats.readDoc(docx(pic).inputStream(), "docx")
        val pages = ArrayList<Bitmap>()
        Docx.layoutPages(m, begin = { Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(Color.WHITE); pages += b }.let { Canvas(it) } }, end = {})
        val px = IntArray(600 * 800).also { pages.single().getPixels(it, 0, 600, 0, 0, 600, 800) }
        // 200 points high, and half of its 200 points is red.
        assertEquals(20_000f, px.count { it == Color.RED }.toFloat(), 900f)
        val saved = ByteArrayOutputStream().also { Docx.write(m, it) }.toByteArray()
        var kept: ByteArray? = null
        ZipInputStream(saved.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; if (e.name.endsWith(".wmf")) kept = z.readBytes() } }
        assertArrayEquals("the file keeps its own picture", pic, kept)
    }
}
