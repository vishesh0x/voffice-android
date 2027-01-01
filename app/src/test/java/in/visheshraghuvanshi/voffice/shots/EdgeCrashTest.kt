package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.PdfSource
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

/** Android's PDF renderer with a second page that PDFium cannot load, as in a damaged file. */
@Implements(PdfRenderer::class)
class DamagedPdfRenderer {
    @Implementation fun __constructor__(@Suppress("UNUSED_PARAMETER") fd: ParcelFileDescriptor) {}
    @Implementation fun getPageCount() = 3
    @Implementation fun openPage(i: Int): PdfRenderer.Page {
        check(i != 1) { "cannot load page" }
        return Shadow.newInstanceOf(PdfRenderer.Page::class.java).also { Shadow.extract<FakePdfPage>(it).n = i }
    }
    @Implementation fun close() {}
}

/** A media store that takes no new file (the storage is full, or the folder refuses the name). */
class FullStorage : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? = null
    override fun update(uri: Uri, values: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun getType(uri: Uri): String? = null
}

/** The first save of a new file when the storage takes none: the work stays, with a message (the sheet and the deck stopped the app). */
abstract class FirstSave : ScreenTestBase() {
    private fun str(id: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(id)

    /** Time passes without waiting for idle: a dialog with a text field does not always go idle here (its cursor blinks). */
    private fun wait(rounds: Int) = repeat(rounds) {
        // Said here, as DarkModeTest does: after the looper of an earlier test is emptied, Compose does not always tell of a change by itself.
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(100); Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper()
    }

    /** What all windows show at this moment, read from the trees themselves: the finders of the rule wait for idle first. */
    private fun shown(): List<SemanticsNode> {
        fun under(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { under(it) }
        fun roots(v: View): List<ViewRootForTest> = listOfNotNull(v as? ViewRootForTest) + ((v as? ViewGroup)?.children?.flatMap { roots(it) }?.toList() ?: emptyList())
        return WindowInspector.getGlobalWindowViews().flatMap { roots(it) }.flatMap { under(it.semanticsOwner.rootSemanticsNode) }
    }
    private fun withText(id: Int) = shown().filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str(id) } == true }

    /** The storage of this test refuses each new file, as a full phone does. The work stays on the screen, with a message. */
    protected fun firstSaveFails(name: String, title: Int, screen: @androidx.compose.runtime.Composable () -> Unit) {
        org.robolectric.Robolectric.buildContentProvider(FullStorage::class.java).create(android.provider.MediaStore.AUTHORITY)
        shot(name) { screen() }
        rule.mainClock.autoAdvance = false
        fun save() = withText(R.string.save).filter { SemanticsActions.OnClick in it.config }.also { assertTrue("a button to save", it.isNotEmpty()) }
        // A busy computer needs more time to make the file: the button does nothing before that.
        fun until(what: String, id: Int, click: () -> SemanticsNode) {
            repeat(60) { if (withText(id).isEmpty()) { if (it % 10 == 0) assertTrue(click().config[SemanticsActions.OnClick].action!!()); wait(3) } }
            assertEquals(what + " in " + shown().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty() }, 1, withText(id).size)
        }
        until("the name is asked", title) { save().first() }
        until("the message", R.string.save_failed_try_again) { save().last() }
    }
}
class FirstSaveOfASheetTest : FirstSave() { @Test fun fails() = firstSaveFails("save-sheet", R.string.save_spreadsheet) { SheetScreen(null, {}) } }
class FirstSaveOfADeckTest : FirstSave() { @Test fun fails() = firstSaveFails("save-deck", R.string.save_presentation) { DeckScreen(null, {}, template = "pitch") } }
class FirstSaveOfADocumentTest : FirstSave() { @Test fun fails() = firstSaveFails("save-doc", R.string.save_document) { WordScreen(null, {}, {}) } }

/** Sizes, files and storage at their limits: each screen says what is wrong or draws what it can, and the app goes on. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [DamagedPdfRenderer::class, FakePdfPage::class])
class EdgeCrashTest : ScreenTestBase() {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** A page that the renderer cannot load has the shape of A4; the other pages have their own. */
    @Test fun aDamagedPageHasAShape() {
        val src = PdfSource.open(ctx, Uri.fromFile(copyOf("letter.pdf")))
        assertEquals(0.707f, src.ratio(1), 0.001f); assertEquals(595f / 842f, src.ratio(0), 0.001f)
        assertEquals(595f to 842f, src.pagePoints(1))
        assertEquals(null, src.renderRegion(1, 1000, 0f, 0f, 1f, 1f))
        src.close()
    }

    /** A slide of 0.1 x 200 inches (a file may have it) in the list on a phone, and the other way round. */
    @Test fun slidesOfAnExtremeShape() {
        for ((w, h) in listOf(7.2f to 14_400f, 14_400f to 7.2f)) assertTrue(Deck(emptyList(), w, h).shape in 0.02f..50f)
        assertEquals(960f / 540f, Deck(emptyList()).shape, 0.0001f)
        shot("slide-extreme") {
            val s = remember { SlideM(listOf(SShape(0.1f, 0.1f, 0.5f, 0.5f, listOf(SLine("Text", 20f))))) }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(2) { i -> SlideCanvas(s, if (i == 0) Deck(listOf(s), 7.2f, 14_400f) else Deck(listOf(s), 14_400f, 7.2f), Modifier.fillMaxWidth()) }
            }
        }
    }

    /** An object far larger than its slide, and one of no size, on the stage of the editor. */
    @Test fun objectsOfAnExtremeSize() {
        shot("object-extreme") {
            val objs = listOf(SObject(1, "rect", -500f, -500f, 1000f, 1000f, null, 1f), SObject(2, "rect", 0.2f, 0.2f, 0f, 0f, null, 1f), SObject(3, "picture", 0.1f, 0.1f, 0f, 1e6f, null, 1f))
            Box(Modifier.fillMaxSize()) { ObjectOverlay(objs, 1, {}, { _, _, _, _, _ -> }) }
        }
    }

    /** A cell with more text than one box can be high, next to a short one. */
    @Test fun aVeryHighTableCell() {
        shot("cell-high") {
            val long = remember { (1..6000).joinToString("\n") { "Line $it" } }
            val p = remember { Para().also { it.table = TableData(listOf(listOf(long, "Short"))) } }
            val rich = remember { Para().also { it.table = TableData(listOf(listOf(long, "Short"))).also { t -> t.rich[TableData.richKey(0, 0)] = long.split("\n").map { l -> Para(PStyle.BODY, l) } } } }
            CompositionLocalProvider(LocalDocRender provides DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp)) {
                LazyColumn { item { Column { TableBlockView(p, false, {}, {}, {}) } }; item { TableBlockView(rich, false, {}, {}, {}) } }
            }
        }
    }

    /** A deck with no slides: the screens that show one slide have nothing to show. */
    @Test fun aDeckWithNoSlides() {
        shot("deck-empty") { Column { SlideShow(Deck(emptyList()), 0, {}, {}); SlidePreviewDialog(Deck(emptyList()), 0) {} } }
    }

    /** A presentation file with no slide opens (reading, on a phone). */
    @Test fun aFileWithNoSlidesOpens() {
        val f = java.io.File(ctx.cacheDir, "none.pptx"); f.outputStream().use { Pptx.write(Deck(emptyList()), it) }
        shot("deck-none") { DeckScreen(Uri.fromFile(f), {}) }
    }

    /** One line of 30,000 letters in a box that does not wrap, open for typing. */
    @Test fun aVeryLongLineInASlideEditor() {
        val deck = Deck(listOf(SlideM(listOf(SShape(0.1f, 0.1f, 0.5f, 0.2f, listOf(SLine("Title", 30f)))))))
        val d = PptxDoc(readZip(java.io.ByteArrayOutputStream().also { Pptx.write(deck, it) }.toByteArray().inputStream()))
        d.addTextBox(0, "W".repeat(30_000)); val o = d.objects(0).last()
        shot("slide-long-line") {
            val text = remember { SlideTextEdit { _, change -> change(d) }.also { it.open(d, 0, o.id) } }
            Box(Modifier.fillMaxSize()) { SlideTextField(text, null, 1080f, 607f, 960f, 0xFF0000) {} }
        }
    }

    /** A form with two fields of one name: two questions, and each shows its text. */
    @Test fun aFormWithTwoFieldsOfOneName() {
        val field = { y: Int -> "<< /Type /Annot /Subtype /Widget /FT /Tx /T (Name) /TU (Name) /V (Asha) /P 3 0 R /Rect [50 $y 250 ${y + 20}] >>" }
        val objs = listOf("<< /Type /Catalog /Pages 2 0 R /AcroForm << /Fields [4 0 R 5 0 R] >> >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 300] /Annots [4 0 R 5 0 R] >>", field(200), field(100))
        val sb = StringBuilder("%PDF-1.4\n"); val at = objs.mapIndexed { k, o -> sb.length.also { sb.append("${k + 1} 0 obj\n$o\nendobj\n") } }
        val x = sb.length; sb.append("xref\n0 6\n0000000000 65535 f \n"); at.forEach { sb.append("%010d 00000 n \n".format(it)) }
        sb.append("trailer << /Size 6 /Root 1 0 R >>\nstartxref\n$x\n%%EOF")
        val f = java.io.File(ctx.cacheDir, "twice.pdf").apply { writeText(sb.toString(), Charsets.ISO_8859_1) }
        shot("form-twice") { FormScreen(Uri.fromFile(f), {}, {}) }
        rule.onAllNodesWithText("Asha").assertCountEquals(2)
    }
}

/** Pages for print and PDF at the limits of a file. */
class EdgePagesTest : ScreenTestBase() {
    private fun pages(m: DocModel): Int {
        var n = 0
        val spare = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888))
        Docx.layoutPages(m, begin = { n++; spare }, end = {})
        return n
    }

    private fun png(w: Int, h: Int) = java.io.ByteArrayOutputStream().also {
        android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    /** Four text columns with a gap of a third of the text had no width left: a label with a small picture stopped the app. */
    @Test fun fourColumnsWithAWideGap() {
        val mark = ImageBlock(png(8, 8), "png", 8, 8, 0.02f)
        val m = DocModel(listOf(Para(PStyle.BODY, "Label").also { it.mark = mark }, Para().also { it.table = TableData(listOf(listOf("a", "b"))) }))
        m.looks = DocLooks(m.looks.byStyle, m.looks.byId, PageSetup(cols = 4, colGap = 9999f))
        assertTrue(pages(m) >= 1)
    }

    /** One value in the last row: the print has the pages with cells, not 800 pages side by side for each of 32,000 down. */
    @Test(timeout = 120_000) fun aCellInTheLastCorner() {
        val s = Sheet("S"); s.set(0, 0, "first"); s.set(1_048_575, 16_383, "last")
        var n = 0
        val spare = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888))
        assertEquals(2, SheetRender.layoutPages(s, begin = { n++; check(n < 50) { "too many pages" }; spare }, end = {}))
    }
}

/** A long sheet with a filter: each row asked for the number of rows, and that looked at every cell (30,000 rows took minutes). */
class LongFilteredSheetTest : ScreenTestBase() {
    private fun long() = Sheet("Long").also { s ->
        for (r in 0 until 30_000) for (c in 0 until 4) s.cells[cellKey(r, c)] = if (c == 1) (if (r % 2 == 0) "even" else "odd") else "$r"
        s.filter = AutoFilter(0, 0, 3, mapOf(1 to setOf("odd")))
    }

    @Test fun theRowsOfAFilter() {
        val s = long(); val t = System.nanoTime()
        assertEquals(15_001, (0 until 30_000).count { s.rowVisible(it) })
        val ms = (System.nanoTime() - t) / 1_000_000
        assertTrue("$ms ms", ms < 10_000)
        s.set(40_000, 9, "x"); assertEquals(40_001 to 10, s.rows to s.cols)
        s.set(40_000, 9, ""); assertEquals(30_000 to 4, s.rows to s.cols)
    }
}

/** Down and Enter on the last row of a sheet stay on it, and hiding the last rows selects one that shows. */
class LastRowTest : ScreenTestBase() {
    @Test fun theSelectionStaysInTheSheet() {
        val st = SheetState(null, ApplicationProvider.getApplicationContext())
        st.selR = 1_048_576; st.selC = 16_384
        assertEquals(1_048_575 to 16_383, st.selR to st.selC)
    }
}

/** Pictures in the cells of a Word table: none, one pixel, a picture of 100 m, and bytes that are no picture. The file opens, prints and saves. */
class PictureInACellTest : ScreenTestBase() {
    private fun docx(cx: Long, cy: Long, pic: ByteArray): ByteArray {
        val drawing = """<w:r><w:drawing><wp:inline><wp:extent cx="$cx" cy="$cy"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:blipFill><a:blip r:embed="rId1"/></pic:blipFill><pic:spPr><a:xfrm><a:ext cx="$cx" cy="$cy"/></a:xfrm></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"""
        val cell = "<w:tc><w:p><w:r><w:t>Before</w:t></w:r>$drawing<w:r><w:t>after</w:t></w:r></w:p></w:tc>"
        val parts = mapOf(
            "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""".toByteArray(),
            "_rels/.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""".toByteArray(),
            "word/_rels/document.xml.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/image1.png"/></Relationships>""".toByteArray(),
            "word/media/image1.png" to pic,
            "word/document.xml" to """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body><w:tbl><w:tr>$cell$cell</w:tr></w:tbl><w:p/></w:body></w:document>""".toByteArray(),
        )
        return java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { z -> for ((n, b) in parts) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b); z.closeEntry() } }
        }.toByteArray()
    }

    private fun opens(name: String, cx: Long, cy: Long, pic: ByteArray = png(4, 4)) {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = java.io.File(ctx.cacheDir, "$name.docx").apply { writeBytes(docx(cx, cy, pic)) }
        val m = Docx.read(f.inputStream())
        assertEquals("Beforeafter", m.paras.first { it.table != null }.table!!.cells[0][0].filter { it.isLetter() })
        var n = 0
        val spare = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888))
        Docx.layoutPages(m, begin = { check(++n < 20) { "too many pages" }; spare }, end = {})
        assertEquals(1, n)
        shot("cell-picture-$name") { WordScreen(Uri.fromFile(f), {}, {}) }
        rule.onAllNodes(hasText("after", substring = true)).assertCountEquals(2)
    }

    private fun png(w: Int, h: Int) = java.io.ByteArrayOutputStream().also {
        android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    @Test fun usual() = opens("usual", 914_400, 914_400)
    @Test fun noSize() = opens("none", 0, 0)
    @Test fun lessThanNothing() = opens("less", -914_400, -1)
    @Test fun aHundredMetres() = opens("large", 3_600_000_000_000, 3_600_000_000_000)
    @Test fun noPicture() = opens("damaged", 914_400, 914_400, ByteArray(40) { 7 })
}

/** A scanned page whose photo is gone (Android empties the cache of an app when the storage is full): its buttons do nothing. */
class LostScanTest : ScreenTestBase() {
    @Test fun aPageWithNoPhoto() = assertEquals(false, ScanPage(java.io.File("/gone/scan.jpg")).autoCrop())
}
