package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.ChartSpec
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.SheetPicture
import `in`.visheshraghuvanshi.voffice.office.SheetRender
import `in`.visheshraghuvanshi.voffice.office.Workbook
import `in`.visheshraghuvanshi.voffice.office.readSheet
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Charts and shapes over the cells of a sheet, on the screen and in print. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class SheetOverTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** The pages of the print, a pixel to a point. */
    private fun pages(s: Sheet): List<Bitmap> {
        val out = ArrayList<Bitmap>()
        SheetRender.layoutPages(s, begin = { Canvas(Bitmap.createBitmap(842, 595, Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(Color.WHITE); out += b }) }, end = {})
        return out
    }

    /** Where the pixels that [take] are. */
    private fun box(b: Bitmap, take: (Int) -> Boolean): Rect? {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        var r: Rect? = null
        px.forEachIndexed { i, c -> if (take(c)) { val x = i % b.width; val y = i / b.width; r?.union(x, y, x + 1, y + 1) ?: run { r = Rect(x, y, x + 1, y + 1) } } }
        return r
    }
    private val red = { c: Int -> Color.red(c) > 200 && Color.green(c) < 40 && Color.blue(c) < 40 }
    /** A colour of a chart: the cells are black, white and grey. */
    private val strong = { c: Int -> maxOf(Color.red(c), Color.green(c), Color.blue(c)) - minOf(Color.red(c), Color.green(c), Color.blue(c)) > 60 }

    private fun near(what: String, want: Int, got: Int, by: Int = 2) = assertTrue("$what: $got, and $want is right", kotlin.math.abs(want - got) <= by)

    /** A red box without text from column [c1], row [r1] to the start of column [c2], row [r2], and columns of 10 characters. */
    private fun file(c1: Int, r1: Int, c2: Int, r2: Int, freeze: String = "", look: String = "<a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"FF0000\"/></a:solidFill><a:ln><a:noFill/></a:ln>"): File {
        val x = "http://schemas.openxmlformats.org"; val rel = "$x/officeDocument/2006/relationships"
        fun rels(vararg l: Triple<String, String, String>) = "<Relationships xmlns=\"$x/package/2006/relationships\">" + l.joinToString("") { (id, k, to) -> "<Relationship Id=\"$id\" Type=\"$rel/$k\" Target=\"$to\"/>" } + "</Relationships>"
        fun corner(tag: String, c: Int, r: Int) = "<xdr:$tag><xdr:col>$c</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>$r</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:$tag>"
        val parts = mapOf(
            "[Content_Types].xml" to "<Types xmlns=\"$x/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
                "<Override PartName=\"/xl/drawings/drawing1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/></Types>",
            "_rels/.rels" to rels(Triple("a", "officeDocument", "xl/workbook.xml")),
            "xl/workbook.xml" to "<workbook xmlns=\"$x/spreadsheetml/2006/main\" xmlns:r=\"$rel\"><sheets><sheet name=\"S\" sheetId=\"1\" r:id=\"a\"/></sheets></workbook>",
            "xl/_rels/workbook.xml.rels" to rels(Triple("a", "worksheet", "worksheets/sheet1.xml")),
            "xl/worksheets/sheet1.xml" to "<worksheet xmlns=\"$x/spreadsheetml/2006/main\" xmlns:r=\"$rel\"><sheetViews><sheetView workbookViewId=\"0\">$freeze</sheetView></sheetViews><cols><col min=\"1\" max=\"20\" width=\"10\" customWidth=\"1\"/></cols>" +
                "<sheetData><row r=\"1\"><c r=\"A1\"><v>1</v></c><c r=\"B1\"><v>2</v></c></row></sheetData><drawing r:id=\"d\"/></worksheet>",
            "xl/worksheets/_rels/sheet1.xml.rels" to rels(Triple("d", "drawing", "../drawings/drawing1.xml")),
            "xl/drawings/drawing1.xml" to "<xdr:wsDr xmlns:xdr=\"$x/drawingml/2006/spreadsheetDrawing\" xmlns:a=\"$x/drawingml/2006/main\"><xdr:twoCellAnchor>${corner("from", c1, r1)}${corner("to", c2, r2)}" +
                "<xdr:sp macro=\"\" textlink=\"\"><xdr:nvSpPr><xdr:cNvPr id=\"2\" name=\"Box\"/><xdr:cNvSpPr/></xdr:nvSpPr><xdr:spPr>$look</xdr:spPr></xdr:sp><xdr:clientData/></xdr:twoCellAnchor></xdr:wsDr>",
        )
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z -> for ((n, t) in parts) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        return File(ctx.filesDir, "over-${System.nanoTime()}.xlsx").also { it.writeBytes(b.toByteArray()) }
    }
    private fun read(f: File) = Formats.readSheet(ctx, Uri.fromFile(f), f.name)

    private fun sales(): Sheet = Workbook(mutableListOf(Sheet("S"))).let { wb ->
        val s = wb.sheets[0]
        for (r in 0..3) { s.set(r, 0, "P$r"); s.set(r, 1, "${r + 2}") }
        s
    }

    @Test fun aShapeInPrintCoversTheCellsOfTheFile() {
        val s = read(file(1, 2, 3, 5)).sheets[0]
        val b = box(pages(s).single(), red)!!
        // Margin 28, row numbers 30, columns of 80 points; the column letters and each row are 16 points high.
        near("left", 138, b.left); near("right", 298, b.right); near("top", 76, b.top); near("bottom", 124, b.bottom)
    }

    @Test fun aShapeFarFromTheCellsHasItsPage() {
        val s = read(file(12, 70, 13, 72)).sheets[0]
        val p = pages(s)
        assertEquals("the page with the cells and the one with the shape", 2, p.size)
        assertNull(box(p[0], red)); assertNotNull(box(p[1], red))
    }

    @Test fun aShapeOverTheEndOfAPageGoesOnOnTheNext() {
        // 32 rows to a page: 595 - 56 - 16 = 523 points, and 523 / 16 = 32.
        val p = pages(read(file(1, 30, 2, 35)).sheets[0])
        assertEquals(2, p.size)
        val (a, b) = p.map { box(it, red)!! }
        near("two rows on the first page", 32, a.height()); near("three rows on the second", 48, b.height()); near("under the letters", 44, b.top)
    }

    @Test fun aChartPrintsWithTheValuesOfTheCells() {
        val s = sales()
        assertNull(box(pages(s).single(), strong))
        s.charts += ChartSpec(0, 0, 0, 3, 1, false, "Sales")
        val one = pages(s).first { box(it, strong) != null }
        val high = box(one, strong)!!
        for (r in 0..3) s.set(r, 1, "0")
        val none = pages(s).mapNotNull { box(it, strong) }.maxOfOrNull { it.height() } ?: 0
        assertTrue("columns of zero are not $high high: $none", none < high.height() / 2)
    }

    @Test fun aPicturePrints() {
        val s = sales()
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        s.pictures += SheetPicture(1, 1, 0, 0, 40L * 12700, 20L * 12700, png, "png")
        val b = box(pages(s).single(), red)!!
        near("width in points", 40, b.width()); near("height in points", 20, b.height()); near("top: margin, letters, one row", 60, b.top)
    }

    @Test fun aShapeShowsOverTheCells() {
        shot("shape") { SheetScreen(Uri.fromFile(file(0, 2, 2, 5)), {}) }; settle()
        val b = box(rule.onRoot().captureToImage().asAndroidBitmap(), red)!!
        val a = rule.onAllNodes(hasText("A")).fetchSemanticsNodes().first().boundsInRoot
        // Two columns of 10 characters, and three rows of 40 dp at 2 pixels to a dp.
        near("left", a.left.toInt(), b.left, 6); near("width", 2 * a.width.toInt(), b.width(), 8); near("height", 240, b.height(), 8)
    }

    /** A shape far on the right of the cells: the grid has the columns to scroll to it. */
    @Test fun theGridReachesAShapeOnTheRight() {
        shot("far") { SheetScreen(Uri.fromFile(file(30, 2, 32, 5)), {}) }; settle()
        val right = `in`.visheshraghuvanshi.voffice.ui.reachOf(read(file(30, 2, 32, 5)).sheets[0].overCells())
        assertEquals(34, right.second)
    }

    /** In the frozen rows and columns a shape stays; under them the cells of the sheet scroll. */
    @Test fun aShapeInFrozenRowsStaysOnThem() {
        shot("frozen") { SheetScreen(Uri.fromFile(file(1, 0, 2, 1, "<pane xSplit=\"2\" ySplit=\"2\" topLeftCell=\"C3\" state=\"frozen\"/>")), {}) }; settle()
        val b = box(rule.onRoot().captureToImage().asAndroidBitmap(), red)
        assertNotNull("the shape on row 1", b)
        near("a row of 40 dp", 80, b!!.height(), 8)
    }

    /** The chart is on the right of the cells: a wide screen shows both. */
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun aChartShowsOverTheCells() {
        val f = File(ctx.filesDir, "chart-${System.nanoTime()}.xlsx")
        val s = sales(); s.charts += ChartSpec(0, 0, 0, 3, 1, false, "Sales")
        f.outputStream().use { Formats.writeSheet(Workbook(mutableListOf(s)), f.name, it) }
        shot("chart") { SheetScreen(Uri.fromFile(f), {}) }; settle()
        assertNotNull("the columns of the chart", box(rule.onRoot().captureToImage().asAndroidBitmap()) { c -> Color.blue(c) > 120 && Color.blue(c) - Color.red(c) > 60 })
    }
}
