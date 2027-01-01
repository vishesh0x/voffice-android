package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.TableData
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** Tables of Word files stand where the file has them, with the sizes, lines and room of their rows and cells, in print and in the editor. */
@Config(sdk = [36], qualifiers = "w412dp-h1000dp-mdpi")
class WordTablesTest : ScreenTestBase() {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"; private val pink = "FF00FF"; private val yellow = "FFFF00"; private val sky = "00C8FF"
    private fun m(rgb: String, text: String = "MM") = "<w:r><w:rPr><w:color w:val=\"$rgb\"/><w:sz w:val=\"44\"/></w:rPr><w:t>$text</w:t></w:r>"
    private val tight = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
    /** A cell of [w] twentieths of a point. */
    private fun cell(w: Int, inner: String = p(""), fill: String? = null, more: String = "") =
        "<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/>$more${fill?.let { "<w:shd w:val=\"clear\" w:fill=\"$it\"/>" } ?: ""}</w:tcPr>$inner</w:tc>"
    private fun row(vararg cells: String, pr: String = "") = "<w:tr>${if (pr.isEmpty()) "" else "<w:trPr>$pr</w:trPr>"}${cells.joinToString("")}</w:tr>"
    private fun table(grid: List<Int>, pr: String, vararg rows: String) =
        "<w:tbl><w:tblPr><w:tblW w:w=\"${grid.sum()}\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/>$pr</w:tblPr><w:tblGrid>${grid.joinToString("") { "<w:gridCol w:w=\"$it\"/>" }}</w:tblGrid>${rows.joinToString("")}</w:tbl>"
    private fun high(pt: Int, rule: String = "exact") = "<w:trHeight w:val=\"${pt * 20}\" w:hRule=\"$rule\"/>"
    private fun of(b: Bitmap, rgb: String): Rect = box(b, rgb) ?: throw AssertionError("no $rgb")

    /** 300 points wide, 50 from the margin (a file without a version has the text there, and the cell starts 10 before it): three columns; a cell over two columns, one over two rows, and a text with its own places. */
    private val placed = table(listOf(2000, 1000, 3000), "<w:tblInd w:w=\"1200\" w:type=\"dxa\"/><w:tblCellMar><w:left w:w=\"200\" w:type=\"dxa\"/></w:tblCellMar>",
        row(cell(3000, fill = red, more = "<w:gridSpan w:val=\"2\"/>"), cell(3000, fill = blue), pr = high(40)),
        row(cell(2000, fill = green, more = "<w:vMerge w:val=\"restart\"/>"), cell(1000), cell(3000, p(m(pink), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:ind w:left=\"400\"/></w:pPr>")), pr = high(50, "atLeast")),
        row(cell(2000, more = "<w:vMerge/>"), cell(1000), cell(3000, fill = yellow, more = "<w:tcBorders><w:bottom w:val=\"single\" w:sz=\"32\" w:color=\"$sky\"/></w:tcBorders>"), pr = high(30)))

    private fun check(b: Bitmap, x0: Float, k: Float) {
        fun x(pt: Int) = x0 + pt * k
        fun same(what: String, l: Int, r: Int, h: Int, got: Rect) {
            assertEquals("$what, left", x(l), got.left.toFloat(), 2.5f); assertEquals("$what, right", x(r), got.right.toFloat(), 2.5f); assertEquals("$what, height", h * k, got.height().toFloat(), 2.5f)
        }
        same("over two columns", 100, 250, 40, of(b, red)); same("third column", 250, 400, 40, of(b, blue))
        same("over two rows", 100, 200, 80, of(b, green)); same("last row, over its line", 250, 400, 26, of(b, yellow))
        same("the line of one cell", 250, 400, 4, of(b, sky))
        assertEquals("text in a cell", x(280), of(b, pink).left.toFloat(), 3.5f)
        assertEquals("rows one under the other", of(b, red).bottom.toFloat(), of(b, green).top.toFloat(), 1.5f)
    }

    @Test fun inPrint() = check(pages(read(placed + p(t("x")))).single(), 0f, 1f)

    @Test fun inTheEditor() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "table.docx").apply { writeBytes(docx(p(t("Line")).repeat(6) + placed + p(t("x")))) }
        shot("doc-table-place") { WordScreen(Uri.fromFile(f), {}, {}) }
        check(rule.onRoot().captureToImage().asAndroidBitmap(), 10f, 392 / 600f)
    }

    private fun foot(m: DocModel) = m.looks.page.sane().let { it.hPt - it.bottom }.toInt() + 2

    /** An outer table with a margin of 10 in its cells: in the second cell stand a word, a table of two cells and a word. */
    private val inner = table(listOf(2000, 4000), "<w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>", row(cell(2000), cell(4000,
        p(m(pink), tight) + table(listOf(1000, 2000), "<w:tblInd w:w=\"400\" w:type=\"dxa\"/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>", row(cell(1000, fill = red), cell(2000, p(m(green), tight), fill = blue), pr = high(40))) + p(m(yellow), tight))))

    private fun checkInner(b: Bitmap, x0: Float, k: Float) {
        val r = of(b, red); val u = of(b, blue)
        assertEquals(x0 + 170 * k, r.left.toFloat(), 2.5f); assertEquals(50 * k, r.width().toFloat(), 2.5f); assertEquals(100 * k, u.width().toFloat(), 2.5f); assertEquals(40 * k, u.height().toFloat(), 2.5f)
        assertTrue("the word before is over it", of(b, pink).bottom <= r.top + 1); assertTrue("its own word is in it", of(b, green).let { u.contains(it) }); assertTrue("the word after is under it", of(b, yellow).top >= r.bottom)
    }

    @Test fun aTableInACellInPrint() = checkInner(pages(read(inner + p(t("x")))).single(), 0f, 1f)

    @Test fun aTableInACellInTheEditor() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "inner.docx").apply { writeBytes(docx(p(t("Line")).repeat(6) + inner + p(t("x")))) }
        shot("doc-table-inner") { WordScreen(Uri.fromFile(f), {}, {}) }
        checkInner(rule.onRoot().captureToImage().asAndroidBitmap(), 10f, 392 / 600f)
    }

    private fun shape(rgb: String, place: String): String {
        val art = "<wp:extent cx=\"508000\" cy=\"254000\"/>%s<wp:docPr id=\"1\" name=\"s\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"508000\" cy=\"254000\"/></a:xfrm><a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"$rgb\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic>"
        return "<w:r><w:drawing>" + (if (place.isEmpty()) "<wp:inline>${art.format("")}</wp:inline>" else "<wp:anchor behindDoc=\"0\" layoutInCell=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>$place${art.format("<wp:wrapNone/>")}</wp:anchor>") + "</w:drawing></w:r>"
    }
    /** A shape in the text of the first cell, and one 30 from the left and 10 under the top of the paragraph of the second. */
    private val drawn = table(listOf(2000, 4000), "<w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>", row(cell(2000, p(shape(red, ""), tight), fill = green),
        cell(4000, p(shape(blue, "<wp:positionH relativeFrom=\"column\"><wp:posOffset>381000</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>127000</wp:posOffset></wp:positionV>"), tight), fill = yellow), pr = high(60)))

    private fun checkDrawn(b: Bitmap, x0: Float, k: Float) {
        val top = of(b, green).top
        near("in the text", Rect((x0 + 50 * k).toInt(), top, (x0 + 90 * k).toInt(), (top + 20 * k).toInt()), of(b, red))
        near("at its place", Rect((x0 + 180 * k).toInt(), (top + 10 * k).toInt(), (x0 + 220 * k).toInt(), (top + 30 * k).toInt()), of(b, blue))
    }

    @Test fun shapesInCellsInPrint() = checkDrawn(pages(read(drawn + p(t("x")))).single(), 0f, 1f)

    @Test fun shapesInCellsInTheEditor() {
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "art.docx").apply { writeBytes(docx(p(t("Line")).repeat(6) + drawn + p(t("x")))) }
        shot("doc-table-art") { WordScreen(Uri.fromFile(f), {}, {}) }
        checkDrawn(rule.onRoot().captureToImage().asAndroidBitmap(), 10f, 392 / 600f)
    }

    @Test fun aPictureInACellThatThePhoneCannotReadStaysInTheFile() {
        val gif = "GIF89a".toByteArray() + byteArrayOf(10, 0, 10, 0, 0, 0, 0, 1, 2, 3)   // a size, and then nothing that can be drawn
        val pic = "<w:r><w:drawing><wp:inline><wp:extent cx=\"127000\" cy=\"127000\"/><wp:docPr id=\"1\" name=\"p\"/><a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:nvPicPr><pic:cNvPr id=\"1\" name=\"p\"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:embed=\"g\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:prstGeom prst=\"rect\"/></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
        val m = Formats.readDoc(docx(table(listOf(6000), "", row(cell(6000, p(t("Before")) + p(pic) + p(t("After"))))) + p(t("x")), pictures = mapOf("g" to gif)).inputStream(), "docx")
        val cell = m.paras[0].table!!
        assertEquals(listOf("Before", "", "After"), `in`.visheshraghuvanshi.voffice.office.shownInCell(cell.rich.values.single(), m.kept).map { it.text })
        pages(m)   // it has to go on without the picture
        m.paras.last().runs = listOf(Run("changed"))
        val out = ByteArrayOutputStream().also { Docx.write(m, it) }.toByteArray()
        val parts = HashMap<String, ByteArray>(); java.util.zip.ZipInputStream(out.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; parts[e.name] = z.readBytes() } }
        assertTrue("the picture is in the file", parts.values.any { it.contentEquals(gif) })
        val xml = String(parts["word/document.xml"]!!)
        assertTrue("and in the cell", Regex("<w:tc>.*Before.*<w:drawing.*After.*</w:tc>", RegexOption.DOT_MATCHES_ALL).containsMatchIn(xml))
        assertEquals("with no more lines", 4, Regex("<w:p[ >]").findAll(xml).count())
    }

    @Test fun aRowThatIsHigherThanThePageGoesOn() {
        val lines = (1..60).joinToString("") { p(m(if (it == 60) blue else green, "M$it"), tight) }
        for (file in listOf(true, false)) {
            val m = if (file) read(table(listOf(6000), "", row(cell(6000, lines)))) else DocModel(listOf(Para().also { q -> q.table = TableData(listOf(listOf(""))) ; q.table!!.cells[0][0] = (1..200).joinToString("\n") { "M$it" } }))
            val all = pages(m)
            assertTrue("pages: ${all.size}", all.size >= 2)
            if (file) { assertNull(box(all.first(), blue)); assertNotNull("the last line", box(all.last(), blue)) }
            for ((n, b) in all.dropLast(1).withIndex()) assertEquals("nothing in the lower margin of page $n of ${all.size}, file $file", 0, (0 until b.width).count { x -> ((if (file) 752 else foot(m)) until b.height).any { y -> b.getPixel(x, y) != Color.WHITE } })
        }
    }

    @Test fun aRowStaysWholeWhereTheFileAsksForIt() {
        fun doc(pr: String) = read((1..12).joinToString("") { p(m(green), tight) } + table(listOf(6000), "", row(cell(6000, (1..18).joinToString("") { p(m(blue), tight) }), pr = pr)))
        assertNotNull("it starts on the first page", box(pages(doc("")).first(), blue))
        assertNull("it goes to the next one", box(pages(doc("<w:cantSplit/>")).first(), blue))
    }

    @Test fun theHeaderRowComesAgainOnEachPage() {
        val b = pages(read(table(listOf(6000), "", row(cell(6000, fill = red), pr = "<w:tblHeader/>" + high(30)), *Array(40) { row(cell(6000, p(m(blue), tight))) })))
        assertTrue(b.size >= 2)
        for (page in b) { assertEquals(50, of(page, red).top); assertEquals(30f, of(page, red).height().toFloat(), 1f); assertTrue(of(page, blue).top >= 80) }
    }

    @Test fun aTableInTheMiddleAndOneFromTheRight() {
        val mid = pages(read(table(listOf(2000, 2000), "<w:jc w:val=\"center\"/>", row(cell(2000, fill = red), cell(2000, fill = blue), pr = high(20))) + p(""))).single()
        assertEquals(200f, of(mid, red).left.toFloat(), 1.5f); assertEquals(400f, of(mid, blue).right.toFloat(), 1.5f)
        val right = pages(read(table(listOf(2000, 3000), "<w:bidiVisual/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar>", row(cell(2000, fill = red), cell(3000, fill = blue), pr = high(20))) + p(""))).single()
        assertEquals("the first column is at the right", 550f, of(right, red).right.toFloat(), 1.5f); assertEquals(450f, of(right, blue).right.toFloat(), 1.5f)
    }
}
