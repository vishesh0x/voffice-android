package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.office.DocLooks
import `in`.visheshraghuvanshi.voffice.office.HfArt
import `in`.visheshraghuvanshi.voffice.office.ImageBlock
import `in`.visheshraghuvanshi.voffice.office.Look
import `in`.visheshraghuvanshi.voffice.office.SChart
import `in`.visheshraghuvanshi.voffice.office.SShape
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.office.TableData
import `in`.visheshraghuvanshi.voffice.office.TableEdge
import `in`.visheshraghuvanshi.voffice.ui.DocRender
import `in`.visheshraghuvanshi.voffice.ui.DocRuler
import `in`.visheshraghuvanshi.voffice.ui.HeaderFooterStrip
import `in`.visheshraghuvanshi.voffice.ui.ImageBlockView
import `in`.visheshraghuvanshi.voffice.ui.SheetEnd
import `in`.visheshraghuvanshi.voffice.ui.SlideBitmaps
import `in`.visheshraghuvanshi.voffice.ui.LocalDocRender
import `in`.visheshraghuvanshi.voffice.ui.PaperRow
import `in`.visheshraghuvanshi.voffice.ui.TableBlockView
import `in`.visheshraghuvanshi.voffice.ui.docTextStyle
import `in`.visheshraghuvanshi.voffice.ui.fitColumns
import `in`.visheshraghuvanshi.voffice.ui.runSpan
import `in`.visheshraghuvanshi.voffice.ui.safePad
import `in`.visheshraghuvanshi.voffice.ui.safePt
import `in`.visheshraghuvanshi.voffice.ui.spacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Hostile values from a document file must not crash the Word page. The Play crash was a negative
 * paragraph indent or spacing inside a rich table cell: Compose padding rejects negative values.
 * The same class of value reaches the page through cell padding, merges, text direction and
 * column widths, so each path gets a render test here.
 */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class TableEdgeTest : ScreenTestBase() {

    private fun showTable(name: String, selected: Boolean = false, make: () -> Para) =
        showTables(name, selected, listOf(make))

    private fun showTables(name: String, selected: Boolean = false, makes: List<() -> Para>) {
        shot(name) {
            val paras = remember { makes.map { it() } }
            val render = remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }
            CompositionLocalProvider(LocalDocRender provides render) {
                Column(Modifier.padding(16.dp).background(render.paper).padding(16.dp)) {
                    paras.forEach { TableBlockView(it, selected, {}, {}, {}) }
                }
            }
        }
    }

    private fun richPara(text: String, indent: Float, before: Float?, after: Float?): Para =
        Para(PStyle.BODY, text).also { it.indent = indent; it.before = before; it.after = after }

    private fun tableWithRich(cell: Para, cellText: String = cell.text): Para =
        Para().also { p ->
            p.table = TableData(listOf(listOf(cellText, "Plain"))).also { t ->
                t.rich[TableData.richKey(0, 0)] = listOf(cell)
            }
        }

    /** The reported crash: negative indent and spacing in a rich cell. */
    @Test fun richCellNegativeIndentAndSpacing() {
        showTable("table-rich-negative") { tableWithRich(richPara("Cell text", -36f, -12f, -6f)) }
        rule.onNodeWithText("Cell text").assertIsDisplayed()
    }

    /** Not a number, infinite and huge values take the same padding path. */
    @Test fun richCellHostileNumbers() {
        showTable("table-rich-hostile") {
            tableWithRich(richPara("Cell text", Float.NaN, Float.POSITIVE_INFINITY, 1e9f))
        }
        rule.onNodeWithText("Cell text").assertIsDisplayed()
    }

    /** A bullet paragraph in a cell with an out-of-range list level. */
    @Test fun richCellBulletLevelOutOfRange() {
        showTable("table-rich-bullet") {
            val cell = Para(PStyle.BULLET, "Item").also { it.level = 99; it.indent = -18f }
            tableWithRich(cell, "Item")
        }
    }

    /** Run size and character spacing from the file: huge and not a number. */
    @Test fun richCellRunHostileSizeAndSpacing() {
        showTable("table-rich-run") {
            val cell = Para(PStyle.BODY, listOf(Run("Cell text", size = 1e9f, spacing = Float.NaN, doubleStrike = true)))
            tableWithRich(cell, "Cell text")
        }
    }

    /** Cell padding from the file: negative, not a number and huge. */
    @Test fun cellPaddingHostileValues() {
        showTables("table-pad", makes = listOf(-5f, Float.NaN, Float.POSITIVE_INFINITY, 1e9f).map { pad ->
            { Para().also { p -> p.table = TableData(listOf(listOf("A", "B"))).also { it.cellPad = pad } } }
        })
    }

    /** Merge spans from the file can be zero, negative or larger than the table. */
    @Test fun mergeSpansOutOfRange() {
        showTables("table-span", makes = listOf(0 to 0, -2 to -3, 99 to 99).map { span ->
            {
                Para().also { p ->
                    p.table = TableData(listOf(listOf("A", "B"), listOf("C", "D"))).also {
                        it.spans[TableData.richKey(0, 0)] = span
                    }
                }
            }
        })
    }

    /** Text direction and vertical alignment outside their known values, with the tools open. */
    @Test fun cellDirectionAndAlignOutOfRange() {
        showTable("table-dir", selected = true) {
            Para().also { p ->
                p.table = TableData(listOf(listOf("A", "B"))).also { t ->
                    t.textDir[TableData.richKey(0, 0)] = 99
                    t.vAlign[TableData.richKey(0, 0)] = -7
                    t.borderStyle = 99
                }
            }
        }
    }

    /** The file's own cell lines with hostile widths. */
    @Test fun cellEdgeWidthsHostile() {
        showTable("table-edges") {
            Para().also { p ->
                p.table = TableData(listOf(listOf("A", "B"))).also { t ->
                    t.lines = listOf(
                        TableEdge(Float.NaN, 0), TableEdge(-4f, 0), TableEdge(1e9f, 0),
                        TableEdge(Float.POSITIVE_INFINITY, 0), TableEdge(1f, 0), TableEdge(1f, 0),
                    )
                }
            }
        }
    }

    /** Ragged and empty tables must render without a crash. */
    @Test fun raggedAndEmptyTables() {
        showTables("table-ragged", makes = listOf(
            { Para().also { it.table = TableData(listOf(listOf("A"), listOf("B", "C", "D"), emptyList())) } },
            { Para().also { it.table = TableData(emptyList()) } },
        ))
    }

    /** Negative paragraph spacing and indent on the page itself, not only in a table. */
    @Test fun paperRowNegativeSpacingAndIndent() {
        shot("paper-negative") {
            val render = remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }
            CompositionLocalProvider(LocalDocRender provides render) {
                PaperRow(false, { (-20).dp }, (-10).dp, (-12).dp, Float.NaN.dp, -72f) { Text("Page text") }
            }
        }
        rule.onNodeWithText("Page text").assertIsDisplayed()
    }

    /** In Word a negative indent puts the text into the left margin of the page; only the sum may not go below the paper. */
    @Test fun aNegativeIndentHangsInTheMargin() {
        shot("paper-hanging") {
            val render = remember { DocRender(DocLooks.Default, 1f, 72.dp, 24.dp, 24.dp, 24.dp) }
            CompositionLocalProvider(LocalDocRender provides render) {
                Column {
                    PaperRow(false, { 0.dp }, 0.dp, 0.dp, 0.dp, 0f) { Text("At the margin") }
                    PaperRow(false, { 0.dp }, 0.dp, 0.dp, 0.dp, -36f) { Text("In the margin") }
                    PaperRow(false, { 0.dp }, 0.dp, 0.dp, 0.dp, -400f) { Text("Off the paper") }
                    PaperRow(false, { 0.dp }, 0.dp, 0.dp, 0.dp, Float.NaN) { Text("No number") }
                }
            }
        }
        fun left(t: String) = rule.onNodeWithText(t).getUnclippedBoundsInRoot().left.value
        assertEquals(72f, left("At the margin"), 0.5f)
        assertEquals(36f, left("In the margin"), 0.5f)
        assertEquals(0f, left("Off the paper"), 0.5f)
        assertEquals(72f, left("No number"), 0.5f)
    }

    /** Word has text of up to 1638 points: a sign on one page is as large as the file says, on a large zoom too. */
    @Test fun largeTextKeepsItsSize() {
        val r = DocRender(DocLooks.Default, 2f, 24.dp, 24.dp, 24.dp, 24.dp)
        assertEquals(800f, docTextStyle(Look(sizePt = 400f), null, r).fontSize.value, 0.5f)
        assertEquals(800f, runSpan(Run("A", size = 400f), r)!!.fontSize.value, 0.5f)
        // Values that no Word file can have are still held.
        assertTrue(docTextStyle(Look(sizePt = 1e9f), null, r).fontSize.value <= 1638f * 2f)
        assertTrue(runSpan(Run("A", size = Float.POSITIVE_INFINITY), r)?.fontSize?.value.let { it == null || it.isNaN() || it <= 1638f * 2f })
    }

    /** At a large zoom the margins, indents and spaces grow with the text. */
    @Test fun spacesGrowWithTheZoom() {
        assertEquals(800f, 800.dp.safePad().value, 0.001f)
        assertEquals(0f, (-5).dp.safePad().value, 0.001f)
        assertEquals(0f, Float.NaN.dp.safePad().value, 0.001f)
        assertTrue(1e9f.dp.safePad().value <= 20_000f)
        assertEquals(1000f, 1000f.safePt(), 0.001f)
    }

    /** The spacing helper never hands Compose a negative or non-finite padding. */
    @Test fun spacingClampsHostileValues() {
        var top = -1f
        var bottom = -1f
        shot("spacing-clamp") {
            val render = remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }
            val model = remember {
                DocModel(listOf(Para(PStyle.BODY, "Text").also { it.before = -30f; it.after = Float.NaN }))
            }
            CompositionLocalProvider(LocalDocRender provides render) {
                top = spacing(model, 0, top = true).value
                bottom = spacing(model, 0, top = false).value
                Text("Text")
            }
        }
        assertEquals(0f, top, 0.001f)
        assertEquals(0f, bottom, 0.001f)
    }

    /** Column fitting with hostile shares, word widths and available width. */
    @Test fun fitColumnsHostileValues() {
        val cases = listOf(
            Triple(listOf(Float.NaN, -1f, 0f), listOf(Float.NaN, -10f, 1e9f), 300f),
            Triple(listOf(Float.POSITIVE_INFINITY, 1f), listOf(10f, 10f), 300f),
            Triple(listOf(1f, 1f), listOf(10f, 10f), 0f),
            Triple(listOf(1f, 1f), listOf(10f, 10f), Float.NaN),
            Triple(emptyList(), emptyList(), 300f),
        )
        for ((fr, minW, avail) in cases) {
            val w = fitColumns(fr, minW, avail)
            assertEquals(fr.size, w.size)
            assertTrue("widths must be finite and non-negative: $w", w.all { it.isFinite() && it >= 0f })
        }
    }

    /** A small picture, and NaN fraction or crop, selected so the sliders compose. */
    @Test fun imageFractionAndCropHostile() {
        shot("image-hostile") {
            val render = remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }
            val paras = remember {
                listOf(0.05f, 0f, 1.2f, Float.NaN, Float.POSITIVE_INFINITY).map { frac ->
                    Para().also { it.image = ImageBlock(ByteArray(0), "png", 100, 50, frac = frac, cropL = Float.NaN, cropT = Float.POSITIVE_INFINITY) }
                }
            }
            CompositionLocalProvider(LocalDocRender provides render) {
                Column(Modifier.padding(16.dp).background(render.paper)) {
                    paras.forEach { ImageBlockView(it, selected = true, {}, {}, {}) }
                }
            }
        }
    }

    /** Sheet end, ruler and header art with hostile heights, widths and sizes. */
    @Test fun sheetEndRulerAndHeaderHostile() {
        shot("sheet-end-hostile") {
            val render = remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }
            CompositionLocalProvider(LocalDocRender provides render) {
                Column(Modifier.padding(16.dp).background(render.paper)) {
                    Text("Page text")
                    HeaderFooterStrip("Header text", HfArt(ImageBlock(ByteArray(0), "png", 100, 50, frac = Float.NaN), size = Float.POSITIVE_INFINITY)) {}
                    SheetEnd({ Float.NaN.dp }) {}
                    SheetEnd({ (-40f).dp }) {}
                    SheetEnd({ 1e9f.dp }) {}
                    DocRuler(1e9f, -500f, Float.NaN, 1.4f)
                }
            }
        }
        rule.onNodeWithText("Page text").assertIsDisplayed()
    }

    /** An extreme slide ratio must not make a huge bitmap. */
    @Test fun slideBitmapExtremeRatioIsCapped() {
        val slide = SlideM(emptyList())
        val bmp = SlideBitmaps.render(slide, Deck(listOf(slide), wPt = 7.2f, hPt = 14400f), 512)
        assertTrue("height ${bmp.height}", bmp.height <= 4096)
        assertTrue("bytes ${bmp.byteCount}", bmp.byteCount <= 512 * 4096 * 4)
    }

    /** A pie chart with categories and no series draws nothing, and does not throw. */
    @Test fun pieChartWithoutSeriesDoesNotThrow() {
        val slide = SlideM(listOf(SShape(0.1f, 0.1f, 0.5f, 0.4f, chart = SChart(3, listOf("a"), emptyList()))))
        val bmp = SlideBitmaps.render(slide, Deck(listOf(slide)), 256)
        assertTrue(bmp.width > 0)
    }
}
