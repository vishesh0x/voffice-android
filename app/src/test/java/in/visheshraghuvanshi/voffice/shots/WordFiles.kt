package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.layoutPages
import org.junit.Assert.assertTrue
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Small Word files for tests, and where a colour stands on their pages of 600 x 800 points with margins of 50.

internal fun p(inner: String, props: String = "") = "<w:p>$props$inner</w:p>"
internal fun t(s: String) = "<w:r><w:t>$s</w:t></w:r>"

/** The page of a section: 600 x 800 points with margins of 50, a header 20 from the top and a footer 20 from the bottom. */
internal fun section(w: Int = 600, h: Int = 800, more: String = "", heads: String = "", kind: String = "") =
    "<w:sectPr>$heads$kind<w:pgSz w:w=\"${w * 20}\" w:h=\"${h * 20}\"/><w:pgMar w:left=\"1000\" w:right=\"1000\" w:top=\"1000\" w:bottom=\"1000\" w:header=\"400\" w:footer=\"400\"/>$more</w:sectPr>"

internal fun docx(body: String, styles: String = "", numbering: String = "", pictures: Map<String, ByteArray> = emptyMap(), heads: Map<String, String> = emptyMap(), sect: String = "", settings: String = ""): ByteArray {
    val ns = listOf("w" to "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "wp" to "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing",
        "a" to "http://schemas.openxmlformats.org/drawingml/2006/main", "wps" to "http://schemas.microsoft.com/office/word/2010/wordprocessingShape", "r" to "http://schemas.openxmlformats.org/officeDocument/2006/relationships").joinToString(" ") { "xmlns:${it.first}=\"${it.second}\"" }
    val rel = "http://schemas.openxmlformats.org/package/2006/relationships"
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
        for ((n, s) in listOf(
            "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"gif\" ContentType=\"image/gif\"/></Types>",
            "_rels/.rels" to "<Relationships xmlns=\"$rel\"><Relationship Id=\"a\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
            "word/_rels/document.xml.rels" to "<Relationships xmlns=\"$rel\"><Relationship Id=\"s\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/><Relationship Id=\"n\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering\" Target=\"numbering.xml\"/>" + (if (settings.isEmpty()) "" else "<Relationship Id=\"e\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings\" Target=\"settings.xml\"/>") + pictures.keys.joinToString("") { "<Relationship Id=\"$it\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/$it.gif\"/>" }+ heads.keys.joinToString("") { "<Relationship Id=\"$it\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/${if (it[0] == 'f') "footer" else "header"}\" Target=\"$it.xml\"/>" } + "</Relationships>",
            "word/styles.xml" to "<w:styles $ns>$styles</w:styles>",
            "word/numbering.xml" to "<w:numbering $ns>$numbering</w:numbering>",
            "word/document.xml" to "<w:document $ns><w:body>$body${sect.ifEmpty { section() }}</w:body></w:document>",
        )) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
        if (settings.isNotEmpty()) { z.putNextEntry(ZipEntry("word/settings.xml")); z.write("<w:settings $ns>$settings</w:settings>".toByteArray()); z.closeEntry() }
        for ((n, x) in heads) { val tag = if (n[0] == 'f') "ftr" else "hdr"; z.putNextEntry(ZipEntry("word/$n.xml")); z.write("<w:$tag $ns>$x</w:$tag>".toByteArray()); z.closeEntry() }
        for ((n, b) in pictures) { z.putNextEntry(ZipEntry("word/media/$n.gif")); z.write(b); z.closeEntry() }
    }
    return out.toByteArray()
}

internal fun read(body: String, styles: String = "", numbering: String = ""): DocModel = Formats.readDoc(docx(body, styles, numbering).inputStream(), "docx")

internal fun pages(m: DocModel): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    Docx.layoutPages(m, begin = { Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(Color.WHITE); out += b }.let { Canvas(it) } }, end = {})
    return out
}

/** The pages of [m], each in the size of its section. */
internal fun sheets(m: DocModel): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    Docx.layoutPages(m, begin = { throw AssertionError("no size") }, sheet = { _, page -> Bitmap.createBitmap(page.wPt.toInt(), page.hPt.toInt(), Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(Color.WHITE); out += b }.let { Canvas(it) } }, end = {})
    return out
}

/** The box around all points of about this colour. */
internal fun box(b: Bitmap, rgb: String): Rect? {
    val c = Color.parseColor("#$rgb"); var r: Rect? = null
    fun near(a: Int, k: Int) = kotlin.math.abs(a - k) < 40
    val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    for (y in 0 until b.height) for (x in 0 until b.width) { val q = px[y * b.width + x]
        if (near(Color.red(q), Color.red(c)) && near(Color.green(q), Color.green(c)) && near(Color.blue(q), Color.blue(c))) r = r?.also { it.union(x, y); it.right = maxOf(it.right, x + 1); it.bottom = maxOf(it.bottom, y + 1) } ?: Rect(x, y, x + 1, y + 1) }
    return r
}

internal fun near(what: String, want: Rect, got: Rect?, by: Int = 2) {
    assertTrue("$what: $got, not $want", got != null && listOf(want.left - got.left, want.top - got.top, want.right - got.right, want.bottom - got.bottom).all { kotlin.math.abs(it) <= by })
}

