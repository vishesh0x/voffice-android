package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Editing on the slide itself, on a phone, with a template of the user's kind: the boxes of a slide are only named on it, their
 * place, look and words are in the layout. A tap on such a box did nothing before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class SlideEditingTest : ScreenTestBase() {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private var root: View? = null

    private fun open(f: File, name: String) {
        shot(name) { val v = LocalView.current; SideEffect { root = v.rootView }; DeckScreen(Uri.fromFile(f), onBack = {}) }
        rule.onNodeWithContentDescription(str(R.string.edit_text_slides)).performClick(); settle()
    }
    private fun find(v: View?): SlideEditText? = when (v) { is SlideEditText -> v; is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }; else -> null }
    private val field: SlideEditText? get() = rule.runOnIdle { find(root) }
    private fun type(t: String) { rule.runOnIdle { val c = find(root)!!.onCreateInputConnection(EditorInfo())!!; t.forEach { c.commitText(it.toString(), 1) } }; settle(4) }
    private fun picture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/SlideEditingTest-$name.png")
    /** Reads a saved file. It is also left in build/outputs/slide-editing, for check_interop.sh to open it in LibreOffice. */
    private fun read(f: File) = f.also { it.copyTo(File("build/outputs/slide-editing", "${name.methodName}.pptx"), overwrite = true) }.inputStream().use { PptxDoc(readZip(it)) }
    @get:Rule val name = org.junit.rules.TestName()
    private fun save() { rule.onNodeWithText(str(R.string.save)).performClick(); settle(30) }

    @Test fun anEmptyPlaceTakesTextWithTheLookOfItsLayout() {
        val f = template(ctx.filesDir)
        open(f, "template"); picture("template-edit")
        rule.onNodeWithContentDescription(str(R.string.tap_add_title)).performClick(); settle()
        assertNotNull("a tap on the empty title opens it", field)
        type("Joins\nin SQL"); picture("template-typed")
        // Bold is on from the layout; italic for the word at the caret only.
        rule.runOnIdle { find(root)!!.setSelection(7) }; settle(4)
        rule.onNodeWithContentDescription(str(R.string.italic)).performScrollTo().performClick(); settle(4)
        rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle()
        assertNull(field)
        // Undo takes the italic away, then the words; redo brings them back.
        repeat(2) { rule.onNodeWithContentDescription(str(R.string.undo)).performClick(); settle(5) }
        rule.onNodeWithContentDescription(str(R.string.tap_add_title)).assertExists()
        repeat(2) { rule.onNodeWithContentDescription(str(R.string.redo)).performClick(); settle(5) }
        picture("template-done"); save()
        val title = read(f).deck().slides[0].shapes.first { sh -> sh.lines.any { it.words == "Joins" } }
        assertNull("it is no empty place any more", title.place)
        assertEquals(listOf("Joins", "in SQL"), title.lines.map { it.words })
        assertEquals(40f, title.lines[0].sizePt, 0.1f); assertTrue(title.lines[0].bold); assertEquals(0xFF112233.toInt(), title.lines[0].color)
        assertFalse(title.lines[0].italic)
        assertEquals(listOf(true, false), title.lines[1].runs.map { it.italic })
        // The layout and the other parts are as they were.
        val was = readZip(template(ctx.filesDir).inputStream()); val now = readZip(f.inputStream())
        assertEquals(was.keys, now.keys)
        assertEquals(emptyList<String>(), was.keys.filter { "slideLayout" in it || "slideMaster" in it || "theme" in it }.filterNot { was[it].contentEquals(now[it]) })
    }

    /** Enter in the middle and at the end, bullets that go on, and an empty item that ends the list. */
    @Test fun enterMakesLinesAndListsGoOn() {
        val f = template(ctx.filesDir)
        open(f, "lines")
        rule.onNodeWithContentDescription(str(R.string.tap_add_text)).performClick(); settle()
        type("One"); rule.onNodeWithContentDescription(str(R.string.bulleted_list)).performScrollTo().performClick(); settle(4)
        type("\nTwo\n\nEnd"); picture("lines-typed")
        assertEquals("One\nTwo\nEnd", field!!.text.toString())
        rule.runOnIdle { find(root)!!.setSelection(1) }; type("\n")
        assertEquals("O\nne\nTwo\nEnd", field!!.text.toString())
        rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle(); save()
        val l = read(f).deck().slides[0].shapes.first { sh -> sh.lines.any { it.words == "Two" } }.lines
        assertEquals(listOf("O", "ne", "Two", "End"), l.map { it.words })
        assertEquals(listOf(Lists.BULLET, Lists.BULLET, Lists.BULLET, Lists.NONE), l.map { it.list })
    }

    /** A tap on words puts the caret where the tap was, and the words do not move when they open for typing. */
    @Test fun aTextOpensAtTheTapAndLooksTheSame() {
        val f = copyOf("launch.pptx"); val d = read(f); val o = d.objects(0).first { it.label == "Product launch" }
        open(f, "tap")
        val box = rule.onNodeWithContentDescription("Product launch")
        box.performTouchInput { click(center) }; settle()
        val v = field!!
        assertTrue("caret ${v.selectionStart}", v.selectionStart in 1 until v.text.length)
        picture("tap-open")
        type("X"); rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle(); save()
        val words = read(f).deck().slides[0].shapes.first { it.key == o.key }.lines.first().words
        assertEquals("Product launch", words.replace("X", "")); assertEquals(1, words.count { it == 'X' })
    }

    /** A new text box opens for typing; one that stays empty goes away again. */
    @Test fun aNewTextBoxOpensAndAnEmptyOneGoes() {
        val f = copyOf("launch.pptx"); val n = read(f).objects(0).size
        open(f, "new-box")
        rule.onNodeWithContentDescription(str(R.string.text_box)).performClick(); settle(); assertNotNull(field)
        rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle()
        rule.onNodeWithContentDescription(str(R.string.text_box)).performClick(); settle(); type("नमस्ते दुनिया")
        picture("new-box-typed")
        rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle(); save()
        val s = read(f); assertEquals(n + 1, s.objects(0).size); assertEquals("नमस्ते दुनिया", s.objects(0).last().label)
    }

    /** New slide offers the layouts of the file, and the slide made with one has their empty places. */
    @Test fun aNewSlideUsesALayoutOfTheFile() {
        val f = template(ctx.filesDir)
        open(f, "new-slide")
        rule.onNodeWithContentDescription(str(R.string.new_slide)).performClick(); settle(5)
        rule.onNodeWithText(str(R.string.layouts_of_this_file)).assertExists()
        rule.onNodeWithText("Lesson").performClick(); settle(); picture("new-slide-made"); save()
        val d = read(f).deck(); assertEquals(3, d.slides.size)
        assertEquals(listOf("title", "body", "pic", "tbl"), d.slides[1].shapes.mapNotNull { it.place })
        assertEquals("Topic of the lesson", d.slides[1].shapes.first { it.place == "title" }.prompt)
    }

    /** The words of a general layout only say what goes in a box: they are picked whole, so typing takes their place. */
    @Test fun sampleWordsGoWhenTypingStarts() {
        val f = copyOf("launch.pptx"); open(f, "samples")
        rule.onNodeWithContentDescription(str(R.string.new_slide)).performClick(); settle(5)
        rule.onAllNodesWithText(str(R.string.layout_title_only), ignoreCase = true).onLast().performClick(); settle()
        rule.onNode(hasTestTag("obj:text") and hasContentDescription(str(R.string.ph_title))).performClick(); settle(); type("Agenda")
        rule.onNodeWithContentDescription(str(R.string.done)).performClick(); settle(); save()
        assertEquals(listOf("Agenda"), read(f).deck().slides[1].shapes.flatMap { it.lines }.map { it.words })
    }

    /** An empty place for a table asks for the size, and the table stands in that place. */
    @Test fun aTableFillsItsPlace() {
        val f = template(ctx.filesDir)
        open(f, "table-place")
        rule.onNodeWithContentDescription(str(R.string.tap_add_table)).performClick(); settle()
        rule.onNodeWithText(str(R.string.table_rows_cols, 3, 2)).performClick(); settle(); picture("table-place-filled"); save()
        val d = read(f); val t = d.objects(0).single { it.kind == "table" }
        assertEquals(7500000f / 12192000f, t.x, 0.01f); assertEquals(3500000f / 6858000f, t.y, 0.01f)
        assertTrue("the place is taken", d.deck().slides[0].shapes.none { it.place == "tbl" })
    }

    /** Two fingers bring the slide nearer and do not move the objects on it; a tap finds its text there too. */
    @Test fun twoFingersZoomTheSlide() {
        val f = template(ctx.filesDir)
        open(f, "zoom")
        fun width() = rule.onNodeWithContentDescription(str(R.string.tap_add_title)).fetchSemanticsNode().size.width
        val before = width()
        rule.onNodeWithTag("slide-stage").performTouchInput { pinch(center + Offset(-60f, 0f), center + Offset(-260f, 0f), center + Offset(60f, 0f), center + Offset(260f, 0f)) }; settle()
        assertTrue("$before -> ${width()}", width() > before * 1.5f)
        rule.onNodeWithContentDescription(str(R.string.undo)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(str(R.string.tap_add_text)).performClick(); settle(); assertNotNull(field); type("Near"); picture("zoom-typed")
    }

    companion object {
        /** A file with two slides that have only empty places; the title and the body are placed and drawn by the layout. */
        fun template(dir: File): File {
            val ns = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
            fun place(id: Int, ph: String, x: Int, y: Int, w: Int, h: Int, look: String, words: String) =
                "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Place $id\"/><p:cNvSpPr/><p:nvPr><p:ph $ph/></p:nvPr></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm>" +
                    "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr><p:txBody><a:bodyPr/><a:lstStyle><a:lvl1pPr marL=\"0\" indent=\"0\"><a:buNone/>$look</a:lvl1pPr></a:lstStyle><a:p><a:r><a:rPr/><a:t>$words</a:t></a:r></a:p></p:txBody></p:sp>"
            fun tree(s: String) = "<p:cSld name=\"Lesson\"><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>$s</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>"
            fun look(sz: Int, c: String) = "<a:defRPr sz=\"$sz\" b=\"1\"><a:solidFill><a:srgbClr val=\"$c\"/></a:solidFill></a:defRPr>"
            fun empty(id: Int, ph: String, body: Boolean) = "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"P$id\"/><p:cNvSpPr/><p:nvPr><p:ph $ph/></p:nvPr></p:nvSpPr><p:spPr/>" + (if (body) "<p:txBody><a:bodyPr/><a:lstStyle/><a:p/></p:txBody>" else "") + "</p:sp>"
            val b = ByteArrayOutputStream(); Pptx.write(Deck(listOf(SlideM(emptyList()), SlideM(emptyList()))), b)
            val z = LinkedHashMap(readZip(b.toByteArray().inputStream()))
            val layout = place(2, "type=\"title\" hasCustomPrompt=\"1\"", 1000000, 500000, 6000000, 1500000, look(4000, "112233"), "Topic of the lesson") +
                place(3, "type=\"body\" idx=\"10\"", 1000000, 2500000, 5500000, 3000000, look(2400, "445566"), "Click to edit") +
                place(4, "type=\"pic\" idx=\"11\"", 7500000, 500000, 4000000, 2500000, "", "Picture") +
                place(5, "type=\"tbl\" idx=\"12\"", 7500000, 3500000, 4000000, 2500000, "", "Table")
            z[z.keys.first { it.startsWith("ppt/slideLayouts/slideLayout") }] = "<p:sldLayout $ns>${tree(layout)}</p:sldLayout>".toByteArray()
            val slide = empty(2, "type=\"title\"", true) + empty(3, "type=\"body\" idx=\"10\"", true) + empty(4, "type=\"pic\" idx=\"11\"", false) + empty(5, "type=\"tbl\" idx=\"12\"", false)
            for (n in 1..2) z["ppt/slides/slide$n.xml"] = "<p:sld $ns>${tree(slide)}</p:sld>".toByteArray()
            val f = File(dir, "template-${System.nanoTime()}.pptx")
            ZipOutputStream(f.outputStream()).use { o -> z.forEach { (n, v) -> o.putNextEntry(ZipEntry(n)); o.write(v); o.closeEntry() } }
            return f
        }
    }
}
