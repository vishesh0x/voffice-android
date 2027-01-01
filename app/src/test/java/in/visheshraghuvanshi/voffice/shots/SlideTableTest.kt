package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.DeckScreen
import `in`.visheshraghuvanshi.voffice.ui.SlideEditText
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Tables of a slide look as the file says, each cell opens on the slide, and a text box grows with its text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class SlideTableTest : ScreenTestBase() {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private var root: View? = null
    @get:Rule val name = org.junit.rules.TestName()

    private fun open(f: File, name: String) {
        shot(name) { val v = LocalView.current; SideEffect { root = v.rootView }; DeckScreen(Uri.fromFile(f), onBack = {}) }
        rule.onNodeWithContentDescription(str(R.string.edit_text_slides)).performClick(); settle()
    }
    private fun find(v: View?): SlideEditText? = when (v) { is SlideEditText -> v; is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }; else -> null }
    private val field: SlideEditText? get() = rule.runOnIdle { find(root) }
    private fun type(t: String) { rule.runOnIdle { val c = find(root)!!.onCreateInputConnection(EditorInfo())!!; t.forEach { c.commitText(it.toString(), 1) } }; settle(4) }
    private fun picture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/SlideTableTest-$name.png")
    private fun read(f: File) = f.also { it.copyTo(File("build/outputs/slide-editing", "${name.methodName}.pptx"), overwrite = true) }.inputStream().use { PptxDoc(readZip(it)) }
    private fun save() { rule.onNodeWithText(str(R.string.save)).performClick(); settle(30) }
    private fun done() { rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle() }

    private val emu = 12700
    private fun cell(t: String, pr: String = "", sz: Int = 1200) = "<a:tc><a:txBody><a:bodyPr/><a:lstStyle/><a:p>" +
        (if (t.isEmpty()) "<a:endParaRPr lang=\"en-US\" sz=\"$sz\"/>" else "<a:r><a:rPr lang=\"en-US\" sz=\"$sz\"/><a:t>$t</a:t></a:r>") + "</a:p></a:txBody><a:tcPr>$pr</a:tcPr></a:tc>"
    private fun fill(c: String) = "<a:solidFill><a:srgbClr val=\"$c\"/></a:solidFill>"
    /** A table at 100, 100 points on a slide of 960 x 540: columns of 100 and 300 points, rows of 40. Its style has no lines. */
    private fun file(vararg rows: String): File {
        val deck = File(javaClass.classLoader!!.getResource("corpus/launch.pptx")!!.toURI())
        val z = LinkedHashMap(deck.inputStream().use { readZip(it) })
        val t = "<p:graphicFrame><p:nvGraphicFramePr><p:cNvPr id=\"4\" name=\"Table 4\"/><p:cNvGraphicFramePr/><p:nvPr/></p:nvGraphicFramePr><p:xfrm><a:off x=\"${100 * emu}\" y=\"${100 * emu}\"/><a:ext cx=\"${400 * emu}\" cy=\"${40 * rows.size * emu}\"/></p:xfrm>" +
            "<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/table\"><a:tbl><a:tblPr><a:tableStyleId>{2D5ABB26-0587-4C30-8999-92F81FD0307C}</a:tableStyleId></a:tblPr><a:tblGrid><a:gridCol w=\"${100 * emu}\"/><a:gridCol w=\"${300 * emu}\"/></a:tblGrid>" +
            rows.joinToString("") { "<a:tr h=\"${40 * emu}\">$it</a:tr>" } + "</a:tbl></a:graphicData></a:graphic></p:graphicFrame>"
        z["ppt/slides/slide1.xml"] = ShowOnScreen.slide(t).toByteArray()
        z["ppt/presentation.xml"] = z["ppt/presentation.xml"]!!.decodeToString().replace(Regex("<p:sldSz[^>]*/>"), "<p:sldSz cx=\"${960 * emu}\" cy=\"${540 * emu}\"/>").toByteArray()
        val f = File(ctx.filesDir, "table-${System.nanoTime()}.pptx")
        ZipOutputStream(f.outputStream()).use { o -> z.forEach { (n, v) -> o.putNextEntry(ZipEntry(n)); o.write(v); o.closeEntry() } }
        return f
    }
    /** The slide with one pixel for a point. */
    private fun draw(d: Deck, k: Int = 1): Bitmap = Bitmap.createBitmap(960 * k, 540 * k, Bitmap.Config.ARGB_8888).also { Pptx.draw(Canvas(it), d.slides[0], 960f * k, 540f * k, d.wPt) }
    private val red = 0xFFFF0000.toInt(); private val green = 0xFF00FF00.toInt(); private val blue = 0xFF0000FF.toInt(); private val white = 0xFFFFFFFF.toInt()

    @Test fun aTableHasTheWidthsColoursAndLinesOfItsFile() {
        val line = "<a:lnB w=\"${4 * emu}\">${fill("0000FF")}</a:lnB>"
        val b = draw(read(file(cell("", fill("FF0000")) + cell("", fill("00FF00")), cell("") + cell("", line))).deck())
        assertEquals("the narrow column", red, b.getPixel(195, 120)); assertEquals("the wide column", green, b.getPixel(205, 120)); assertEquals(green, b.getPixel(495, 120))
        assertEquals("beside the table", white, b.getPixel(505, 120)); assertEquals("a cell with no fill", white, b.getPixel(150, 160))
        assertEquals("the line under one cell", blue, b.getPixel(300, 180)); assertEquals("no line under the other", white, b.getPixel(150, 180))
        assertEquals("no lines between the cells", white, b.getPixel(200, 160))
    }

    @Test fun aRowIsAsHighAsItsText() {
        val long = List(40) { "word" }.joinToString(" ")
        val b = draw(read(file(cell(long) + cell(""), cell("", fill("FF0000")) + cell("", fill("FF0000")))).deck(), 2)
        val top = (0 until b.height).first { b.getPixel(800, it) == red } / 2
        // 40 words of 12 points in 85 points: two or three in a row, so 14 to 20 rows of 14.4 points and the space around them.
        assertTrue("the second row starts at $top", top in 300..400)
        assertEquals("and has its own height", red, b.getPixel(800, (top + 38) * 2)); assertEquals(white, b.getPixel(800, (top + 43) * 2))
    }

    /** A cell that covers others has one fill and one text, and a cell with words of two looks shows both. */
    @Test fun aMergedCellIsOneBox() {
        val merged = cell("", fill("FF0000")).replaceFirst("<a:tc>", "<a:tc gridSpan=\"2\">") + cell("", fill("00FF00")).replaceFirst("<a:tc>", "<a:tc hMerge=\"1\">")
        val b = draw(read(file(merged, cell("") + cell(""))).deck())
        assertEquals(red, b.getPixel(150, 120)); assertEquals(red, b.getPixel(400, 120))
    }

    @Test fun aCellOpensOnTheSlide() {
        val f = file(cell("Name") + cell("Kind"), cell("Ada") + cell(""))
        open(f, "cell")
        val table = rule.onNodeWithTag("obj:table")
        fun at(x: Float, y: Float) = Offset(table.fetchSemanticsNode().size.width * x, table.fetchSemanticsNode().size.height * y)
        // A tap on words opens the cell there; a tap on an empty cell of the selected table too.
        table.performTouchInput { click(at(0.1f, 0.75f)) }; settle()
        assertEquals("Ada", field!!.text.toString()); picture("cell-open")
        rule.runOnIdle { find(root)!!.setSelection(3) }; type(" L"); assertEquals("Ada L", field!!.text.toString())
        table.performTouchInput { click(at(0.35f, 0.75f)) }; settle()
        assertEquals("", field!!.text.toString()); type("Key\nand more\nand more"); picture("cell-typed")
        rule.runOnIdle { val v = find(root)!!; v.onKeyDown(KeyEvent.KEYCODE_TAB, KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_TAB, 0, KeyEvent.META_SHIFT_ON)) }; settle()
        assertEquals("Shift and Tab go one cell back", "Ada L", field!!.text.toString())
        done(); assertNull(field); picture("cell-done"); save()
        val d = read(f); assertEquals(listOf(listOf("Name", "Kind"), listOf("Ada L", "Key\nand more\nand more")), d.tableCells(0, d.objects(0).single { it.kind == "table" }.id))
        // Three rows of 12 points do not fit in 40 points: the row and the frame are higher in the file too.
        assertTrue("the frame is ${d.objects(0)[0].h * 540}", d.objects(0)[0].h * 540 > 84f)
        assertEquals(2, d.deck().slides[0].shapes.single { it.grid != null }.grid!!.cells[0].size)
    }

    /** A change of one cell is one step of undo, and a cell that only opens changes nothing. */
    @Test fun aCellThatOnlyOpensChangesNothing() {
        val f = file(cell("Name") + cell("Kind"), cell("Ada") + cell(""))
        open(f, "cell-undo")
        rule.onNodeWithTag("obj:table").performTouchInput { click(Offset(width * 0.1f, height * 0.25f)) }; settle()
        assertEquals("Name", field!!.text.toString()); done()
        rule.onNodeWithContentDescription(str(R.string.undo)).assertIsNotEnabled()
        rule.onNodeWithTag("obj:table").performTouchInput { click(Offset(width * 0.1f, height * 0.25f)) }; settle()
        type("XY"); done()
        rule.onNodeWithContentDescription(str(R.string.undo)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.undo)).assertIsNotEnabled()
    }

    @Test fun aTextBoxGrowsWithItsText() {
        val f = copyOf("launch.pptx"); open(f, "grow")
        rule.onNodeWithContentDescription(str(R.string.text_box)).performClick(); settle()
        type("One"); done(); save()
        fun box() = read(f).let { d -> d.objects(0).last() to d.deck() }
        val (one, deck) = box(); val k = deck.hPt
        assertTrue("one row of 24 points: ${one.h * k}", one.h * k in 30f..42f)
        rule.onNodeWithContentDescription("One").performClick(); settle(); rule.runOnIdle { find(root)!!.let { it.setSelection(it.text.length) } }
        type("\nTwo\nThree"); picture("grow-typed"); done(); save()
        val three = box().first
        assertEquals("the top stays", one.y, three.y, 0.001f); assertTrue("three rows: ${three.h * k}", three.h * k in 86f..115f)
        // One row less: the box is smaller again.
        rule.onNode(hasContentDescription("One", substring = true) and SemanticsMatcher("an object of the slide") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("obj:") == true }).performClick(); settle(); rule.runOnIdle { find(root)!!.let { it.setSelection(it.text.length); it.text.delete(7, it.text.length) } }; settle(4)
        done(); save(); val two = box().first
        assertTrue("two rows: ${two.h * k}", two.h * k in 58f..78f)
    }
}
