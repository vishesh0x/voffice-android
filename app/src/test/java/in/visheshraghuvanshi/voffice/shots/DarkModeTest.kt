package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.Kind
import `in`.visheshraghuvanshi.voffice.core.NightMode
import `in`.visheshraghuvanshi.voffice.core.ThemeMode
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.*
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.io.File

/** Android's PDF renderer for tests (Robolectric has none): three white A4 pages with a heading, lines of text and a blue box. */
@Implements(PdfRenderer::class)
class FakePdfRenderer {
    @Implementation fun __constructor__(@Suppress("UNUSED_PARAMETER") fd: ParcelFileDescriptor) {}
    @Implementation fun getPageCount() = 3
    @Implementation fun openPage(i: Int): PdfRenderer.Page = Shadow.newInstanceOf(PdfRenderer.Page::class.java).also { Shadow.extract<FakePdfPage>(it).n = i }
    @Implementation fun close() {}
}

@Implements(PdfRenderer.Page::class)
class FakePdfPage {
    var n = 0
    @Implementation fun getWidth() = 595
    @Implementation fun getHeight() = 842
    @Implementation fun close() {}
    @Implementation fun render(b: Bitmap, @Suppress("UNUSED_PARAMETER") clip: Rect?, m: Matrix?, @Suppress("UNUSED_PARAMETER") mode: Int) {
        val c = android.graphics.Canvas(b)
        if (m != null) c.concat(m) else c.scale(b.width / 595f, b.height / 842f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt(); textSize = 26f }
        c.drawText("Page ${n + 1}", 60f, 90f, p)
        p.textSize = 13f
        for (k in 0 until 24) c.drawText("This is a line of text on the page, line ${k + 1} of the letter.", 60f, 130f + k * 20f, p)
        p.color = 0xFF2B5BA6.toInt(); c.drawRect(60f, 640f, 260f, 740f, p)
    }
}

/**
 * The screens and states that the other screen tests do not reach, always in dark mode. White pages stay white there, so what the app
 * draws on a page must not take the dark theme's near-white colours. With -Pshots: build/outputs/dark-mode/<name>.png.
 */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [FakePdfRenderer::class, FakePdfPage::class])
class DarkModeTest : ScreenTestBase() {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    /** The whole window, without waiting for idle: a dialog with a text field never goes idle here (its cursor blinks). */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun snap(name: String, rounds: Int = 12) {
        repeat(rounds) { rule.mainClock.advanceTimeBy(100); Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        if (System.getProperty("roborazzi.test.record") != "true") return
        captureScreenRoboImage(File("build/outputs/dark-mode/$name.png").apply { parentFile!!.mkdirs() })
    }

    private fun dark(name: String, mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        // Shown after setContent, which waits for idle: a dialog with a text field would never let it return.
        val shown = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            VofficeTheme(mode, dynamic = false) {
                androidx.compose.runtime.CompositionLocalProvider(LocalWin provides rememberWinInfo()) {
                    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) { if (shown.value) content() }
                }
            }
        }
        shown.value = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        snap(name, 30)
    }
    private fun tap(m: SemanticsMatcher, name: String, last: Boolean = false) {
        rule.onAllNodes(m).let { if (last) it.onLast() else it.onFirst() }.performClick(); snap(name)
    }
    private fun desc(id: Int, vararg a: Any) = hasContentDescription(str(id, *a))
    private fun text(id: Int) = hasText(str(id))

    // ---------------------------------------------------------------- PDF

    private fun pdf(): Uri = Uri.fromFile(copyOf("letter.pdf"))

    @Test fun pdfViewer() {
        val uri = pdf()
        dark("pdf-viewer") { PdfViewerScreen(uri, {}, { _, _ -> }) }
        rule.onAllNodes(hasContentDescription(str(R.string.page_n, 1))).onFirst().performTouchInput { longClick(Offset(width * 0.2f, height * 0.17f)) }
        snap("pdf-viewer-selection")
        tap(desc(R.string.more_actions), "pdf-viewer-menu", last = true)
    }

    @Test fun pdfInverted() {
        val uri = pdf()
        fun pageMode(m: Int) = kotlinx.coroutines.runBlocking { (ctx.applicationContext as `in`.visheshraghuvanshi.voffice.VofficeApp).prefs.setPageMode(m) }
        pageMode(3)
        try { dark("pdf-invert") { PdfViewerScreen(uri, {}, { _, _ -> }) } }
        finally { pageMode(0) }
    }

    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    @Test fun pdfSidePanel() { val uri = pdf(); dark("pdf-side-panel") { PdfViewerScreen(uri, {}, { _, _ -> }) } }

    @Test fun organizer() {
        val uri = pdf()
        dark("pdf-organizer") { PageOrganizerScreen(uri, {}, {}) }
        tap(hasClickAction() and hasText("2"), "pdf-organizer-selected")
    }

    @Test fun redact() {
        val uri = pdf()
        dark("pdf-redact") { RedactScreen(uri, {}, {}) }
        rule.onAllNodes(hasContentDescription(str(R.string.page_n, 1))).onFirst().performTouchInput { swipe(Offset(width * 0.1f, height * 0.2f), Offset(width * 0.7f, height * 0.3f)) }
        snap("pdf-redact-box")
    }

    @Test fun annotate() {
        val uri = pdf()
        dark("pdf-annotate") { AnnotateScreen(uri, onBack = {}, onSaved = {}) }
        rule.onAllNodes(hasContentDescription(str(R.string.page_n, 1))).onFirst().performTouchInput { swipe(Offset(width * 0.1f, height * 0.2f), Offset(width * 0.7f, height * 0.3f)) }
        snap("pdf-annotate-stroke")
        tap(desc(R.string.signatures), "pdf-annotate-signatures")
    }

    @Test fun form() { val f = File(ctx.filesDir, "form.pdf"); File(javaClass.classLoader!!.getResource("form.pdf")!!.toURI()).copyTo(f, true); dark("pdf-form") { FormScreen(Uri.fromFile(f), {}, {}) } }

    // ---------------------------------------------------------------- scanner

    private fun page(): ScanPage {
        val f = File.createTempFile("scan", ".jpg")
        val b = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF6B5A48.toInt()) }
        android.graphics.Canvas(b).apply {
            drawRect(100f, 120f, 800f, 1080f, Paint().apply { color = 0xFFFDFDFB.toInt() })
            for (k in 0 until 16) drawText("A line on the scanned page", 160f, 240f + k * 48f, Paint().apply { textSize = 34f })
        }
        b.compress(Bitmap.CompressFormat.JPEG, 90, f.outputStream()); return ScanPage(f)
    }

    @Test fun scanReviewAndCrop() {
        val vm = ScanViewModel(); vm.pages.add(page()); vm.pages.add(page())
        dark("scan-review") { ScanEditScreen(vm, {}, {}, {}) }
        tap(text(R.string.crop), "scan-crop")
        // A corner on the edge of the photo, with the finger down: the magnified view.
        rule.onAllNodes(desc(R.string.scanned_page)).onFirst().performTouchInput { down(Offset(8f, 8f)); moveTo(Offset(width * 0.05f, height * 0.06f)); moveTo(Offset(width * 0.11f, height * 0.10f)) }
        snap("scan-crop-magnified")
    }

    @Test fun scanner() { val vm = ScanViewModel(); vm.pages.add(page()); dark("scan-camera") { ScanScreen(vm, {}, {}) } }

    // ---------------------------------------------------------------- slides

    private fun deck(name: String, dark: String) {
        val f = copyOf(name)
        dark(dark) { DeckScreen(Uri.fromFile(f), {}) }
        rule.onNodeWithContentDescription(str(R.string.edit_text_slides)).performClick(); snap("$dark-edit", 25)
    }

    @Test fun slideObjectFrame() {
        deck("launch.pptx", "deck")
        rule.onAllNodes(SemanticsMatcher("object") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("obj:") == true }).onFirst().performClick()
        snap("deck-edit-selected", 20)
    }

    @Test fun darkSlideFrame() {
        dark("deck-dark-slide") { DeckScreen(null, {}, template = "pitch") }
    }

    // ---------------------------------------------------------------- sheets

    @Test fun sheetRange() {
        val f = copyOf("sales.xlsx")
        dark("sheet") { SheetScreen(Uri.fromFile(f), {}) }
        rule.onNodeWithContentDescription("B2", useUnmergedTree = true, substring = false).let { runCatching { it.performClick() } }
        rule.onAllNodesWithText("1", useUnmergedTree = true).onFirst()
        rule.onRoot().performTouchInput { click(Offset(width * 0.2f, height * 0.33f)) }; snap("sheet-cell", 6)
        rule.onRoot().performTouchInput { longClick(Offset(width * 0.75f, height * 0.5f)) }; snap("sheet-range", 8)
        rule.mainClock.autoAdvance = true
        rule.onAllNodes(desc(R.string.fill_colour)).onFirst().performScrollTo()
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(desc(R.string.fill_colour)).onFirst().performClick(); snap("sheet-fill-menu")
    }

    /** The selected range in light mode, and the fill handle, which hid the last digit of a number. */
    @Test fun sheetRangeInLight() {
        val f = copyOf("sales.xlsx")
        dark("sheet-light", ThemeMode.LIGHT) { SheetScreen(Uri.fromFile(f), {}) }
        rule.onRoot().performTouchInput { click(Offset(width * 0.55f, height * 0.33f)) }; snap("sheet-light-cell", 6)
        rule.onRoot().performTouchInput { longClick(Offset(width * 0.75f, height * 0.42f)) }; snap("sheet-light-range", 8)
    }

    @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 2f)
    @Test fun choicesWithVeryLargeText() = dark("choices-large-text") {
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            ConnectedChoice(listOf("System", "Light", "Dark", "AMOLED"), 0, {})
            ConnectedChoice(listOf("As printed", "Sepia", "Dim", "Invert"), 0, {})
            ConnectedChoice(listOf("Standard", "High", "Maximum"), 1, {})
            ConnectedChoice(listOf("Portrait", "Landscape"), 1, {})
        }
    }

    @Test fun slideShowPenBar() {
        val f = copyOf("launch.pptx")
        dark("show") { DeckScreen(Uri.fromFile(f), {}) }
        tap(desc(R.string.present), "show-start"); tap(desc(R.string.pen), "show-pen")
        for (d in listOf(R.string.ink_white, R.string.undo_stroke, R.string.clear_slide_ink)) rule.onNode(desc(d)).assertIsDisplayed()
    }

    @Test fun sheetColours() {
        val sh = Sheet("Colours")
        val wb = Workbook(mutableListOf(sh))
        val inks = listOf(0, 0xFF000000.toInt(), 0xFF1F3864.toInt(), 0xFF7F0000.toInt(), 0xFF00B050.toInt(), 0xFFFFFFFF.toInt(), 0xFF808080.toInt())
        inks.forEachIndexed { i, c -> sh.set(i, 0, "Ink $i"); sh.setFmt(i, 0, CellFmt(color = c)); sh.set(i, 1, "Border"); sh.setFmt(i, 1, CellFmt(borderTop = BorderFmt(2, c), borderBottom = BorderFmt(2, c), borderLeft = BorderFmt(2, c), borderRight = BorderFmt(2, c))) }
        sh.set(8, 0, "White fill"); sh.setFmt(8, 0, CellFmt(fill = 0xFFFFFFFF.toInt())); sh.set(9, 0, "-5"); sh.setFmt(9, 0, CellFmt(num = 15))
        val f = File(ctx.filesDir, "colours.xlsx"); f.outputStream().use { Formats.writeSheet(wb, "colours.xlsx", it) }
        dark("sheet-colours") { SheetScreen(Uri.fromFile(f), {}) }
    }

    /** A cell with black text in the file: the text colour button was black on the dark bar. */
    @Test fun sheetWithBlackText() { val f = copyOf("sales.ods"); dark("sheet-black-text") { SheetScreen(Uri.fromFile(f), {}) } }

    @Test fun savedSignature() {
        val ink = strokesToBitmap(listOf(List(20) { Offset(it * 12f, 60f + (it % 4) * 14f) }), 0xFF1F3864.toInt(), 6f)!!
        SavedSignatures.save(ctx, ink)
        try { dark("signature-saved") { SignatureSheet(0xFF000000.toInt(), {}, {}, {}) } } finally { SavedSignatures.list(ctx).forEach { it.delete() } }
    }

    @Test fun charts() {
        val sh = Sheet("S"); listOf("North" to 12, "South" to 8, "East" to 15).forEachIndexed { i, (a, b) -> sh.set(i, 0, a); sh.set(i, 1, "$b") }
        dark("sheet-charts") { ChartsSheet(sh, {}, {}) }
    }

    // ---------------------------------------------------------------- the rest

    @Test fun reviewCard() = dark("review-card") { Box(Modifier.padding(16.dp).fillMaxSize(), contentAlignment = Alignment.Center) { ReviewCard({}) } }
    @Test fun lock() = dark("lock") { LockScreen({}, {}) }
    @Test fun trash() = dark("trash") { TrashDialog({}, {}) }
    @Test fun licences() = dark("licences") { LicencesDialog {} }
    @Test fun textBox() = dark("doc-text-box-dialog") { TextBoxDialog({ _, _, _ -> }, {}) }
    @Test fun watermark() = dark("doc-watermark-dialog") { WatermarkDialog("DRAFT", {}, {}) }
    @Test fun saveLoss() = dark("save-as") { SaveAsDialog({}, {}) }
    @Test fun home() { withRecents(); dark("home") { AppNav(null, {}) } }
    @Test fun homeAmoled() { withRecents(); dark("home-amoled", ThemeMode.AMOLED) { AppNav(null, {}) } }
    @Test fun cellLines() {
        val grid = androidx.compose.ui.graphics.Color(0xFF141311); val auto = androidx.compose.ui.graphics.Color(0xFFB3AEA4); val black = 0xFF000000.toInt()
        assertEquals("black shows as the automatic line on the dark grid", auto, cellLine(black, grid, auto))
        assertEquals("black stays black on a light fill", androidx.compose.ui.graphics.Color.Black, cellLine(black, androidx.compose.ui.graphics.Color.White, auto))
        for (c in listOf(0xFF1F3864, 0xFF7F0000, 0xFF002060)) assertTrue("%x".format(c), contrast(cellLine(c.toInt(), grid, auto), grid) >= 2f)
        assertTrue("an automatic line shows on a light fill", contrast(cellLine(0, androidx.compose.ui.graphics.Color(0xFFFFF2CC), auto), androidx.compose.ui.graphics.Color(0xFFFFF2CC)) >= 2f)
    }
    @Test fun sheetAmoled() = dark("sheet-amoled", ThemeMode.AMOLED) { SheetScreen(corpus("sales.xlsx"), {}) }
    @Test fun imageViewer() {
        val f = File(ctx.filesDir, "photo.png"); Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }.compress(Bitmap.CompressFormat.PNG, 90, f.outputStream())
        dark("image") { ImageScreen(Uri.fromFile(f), {}, {}, {}) }
    }
    @Test fun wordFormatPanel() {
        val f = copyOf("report.docx")
        dark("doc") { WordScreen(Uri.fromFile(f), {}, {}) }
        rule.onAllNodes(hasSetTextAction()).onFirst().performClick(); snap("doc-typing", 15)
        rule.onAllNodes(desc(R.string.format_line)).let { if (it.fetchSemanticsNodes().isNotEmpty()) { it.onFirst().performClick(); snap("doc-format", 15) } }
    }

    /** The tools under a selected table, picture or text box show on the white page itself. */
    @Test fun wordTableTools() {
        val f = copyOf("report.docx")
        dark("doc-table") { WordScreen(Uri.fromFile(f), {}, {}) }
        rule.onAllNodes(hasText("Pens")).onFirst().performClick(); snap("doc-table-tools", 15)
    }
    /** The dark reading mode: here the page is dark too, so the tools on it take the dark colours. */
    @Test fun wordTableToolsOnADarkPage() {
        val f = copyOf("report.docx")
        dark("doc-dark-page") { WordScreen(Uri.fromFile(f), {}, {}) }
        repeat(2) { rule.onAllNodes(desc(R.string.more_actions)).onLast().performClick(); snap("doc-dark-page", 8)
            rule.onNode(hasText(str(R.string.reading_mode, str(if (it == 0) R.string.reading_paper else R.string.reading_sepia)))).performClick(); snap("doc-dark-page", 8) }
        rule.onAllNodes(hasText("Pens")).onFirst().performClick(); snap("doc-dark-page-table-tools", 15)
    }

    /** On the dark page: a shaded cell keeps its printed ink, a black line of the file is lightened. */
    @Test fun shadedCellsOnADarkPage() = dark("doc-dark-page-shading") {
        val p = androidx.compose.runtime.remember { Para().also { it.table = TableData(listOf(listOf("Shaded", "Plain"), listOf("Shaded too", "Plain too"))).also { t ->
            t.shading[TableData.richKey(0, 0)] = 0xFFDDEBF7.toInt(); t.shading[TableData.richKey(1, 0)] = 0xFFFFF2CC.toInt()
        } } }
        val render = androidx.compose.runtime.remember { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp, mode = 2) }
        assertEquals("a highlight keeps the ink of the file", androidx.compose.ui.graphics.Color(0xFF7F0000), runSpan(Run("x", color = 0xFF7F0000.toInt(), hl = 0xFFFFFF00.toInt()), render)?.color)
        androidx.compose.runtime.CompositionLocalProvider(LocalDocRender provides render) {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp).background(render.paper).padding(16.dp)) { TableBlockView(p, false, {}, {}, {}) }
        }
    }

    @Test fun wordPictureTools() {
        val f = copyOf("report.docx")
        dark("doc-picture") { WordScreen(Uri.fromFile(f), {}, {}) }
        rule.onAllNodes(hasContentDescription(str(R.string.picture)), useUnmergedTree = true).onFirst().performClick(); snap("doc-picture-tools", 15)
    }
    @Test fun wordTextBoxTools() = dark("doc-text-box-tools") {
        val p = androidx.compose.runtime.remember { Para().also { it.textBox = TextBoxBlock(shape = 1, text = "Note", fill = 0xFFDDEBF7.toInt()) } }
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp).background(androidx.compose.ui.graphics.Color.White).padding(16.dp)) { TextBoxBlockView(p, true, {}, {}, {}) }
    }

    @Test fun slidePanels() {
        val f = copyOf("launch.pptx")
        dark("deck-panels") { DeckScreen(Uri.fromFile(f), {}) }
        rule.onNodeWithContentDescription(str(R.string.edit_text_slides)).performClick(); snap("deck-panels-text", 25)
        for (n in listOf("Insert", "Design", "Transition", "Animations")) rule.onAllNodes(hasText(n) and hasClickAction()).let { if (it.fetchSemanticsNodes().isNotEmpty()) { it.onFirst().performScrollTo().performClick(); snap("deck-panels-$n", 12) } }
    }

    /** The system draws the start screen and the text toolbar with the theme that the user chose. */
    @Test fun systemPartsFollowTheChosenTheme() {
        val ui = ctx.getSystemService(android.app.UiModeManager::class.java)
        assertEquals(android.app.UiModeManager.MODE_NIGHT_YES, NightMode.of(ThemeMode.AMOLED))
        assertEquals(android.app.UiModeManager.MODE_NIGHT_AUTO, NightMode.of(ThemeMode.SYSTEM))
        for (t in listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)) { NightMode.follow(ctx, t); assertEquals(NightMode.of(t), Shadow.extract<org.robolectric.shadows.ShadowUIModeManager>(ui).applicationNightMode) }
    }

    // ---------------------------------------------------------------- the file itself

    /**
     * The same change, saved in light mode and in dark mode, gives the same file: no colour of the app gets into it. In the dark run the
     * theme also changes twice between the change and the save, and the change must stay.
     */
    private fun sameFileInLightAndDark(asset: String, screen: @Composable (Uri) -> Unit, change: () -> Unit) {
        val light = copyOf(asset); val dark = copyOf(asset)
        val mode = androidx.compose.runtime.mutableStateOf(ThemeMode.LIGHT)
        val file = androidx.compose.runtime.mutableStateOf<File?>(light)
        rule.setContent {
            VofficeTheme(mode.value, dynamic = false) {
                androidx.compose.runtime.CompositionLocalProvider(LocalWin provides rememberWinInfo()) {
                    file.value?.let { f -> androidx.compose.runtime.key(f.name) { screen(Uri.fromFile(f)) } }
                }
            }
        }
        settle(); change()
        rule.onNodeWithText(str(R.string.save)).performClick(); settle(30)
        file.value = null; settle(5); mode.value = ThemeMode.DARK; file.value = dark
        settle(); change()
        mode.value = ThemeMode.LIGHT; settle(5); mode.value = ThemeMode.AMOLED; settle(5)
        rule.onNodeWithText(str(R.string.save)).performClick(); settle(30)
        fun parts(f: File) = f.inputStream().use { readZip(it) }.filterKeys { it != "docProps/core.xml" }   // it holds the time of the save
        val a = parts(light); val b = parts(dark); val before = parts(copyOf(asset))
        assertEquals(a.keys.sorted(), b.keys.sorted())
        assertEquals("parts that differ", emptyList<String>(), a.keys.filter { !a[it]!!.contentEquals(b[it]!!) })
        assertTrue("the change is in the file", a.keys.any { !a[it]!!.contentEquals(before[it] ?: ByteArray(0)) })
    }

    @Test fun wordFileIsTheSameInDark() = sameFileInLightAndDark("report.docx", { WordScreen(it, {}, {}) }) {
        rule.onNode(hasSetTextAction() and hasText("Second page")).performTextReplacement("Second chapter"); settle()
    }

    @Test fun sheetFileIsTheSameInDark() = sameFileInLightAndDark("sales.xlsx", { SheetScreen(it, {}) }) {
        rule.onNodeWithText("Ink, blue").performClick(); settle()
        val bar = hasSetTextAction() and hasImeAction(androidx.compose.ui.text.input.ImeAction.Done)
        rule.onNode(bar).performTextReplacement("=B2*10"); rule.onNode(bar).performImeAction(); settle()
    }

    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    @Test fun slideFileIsTheSameInDark() = sameFileInLightAndDark("launch.pptx", { DeckScreen(it, {}) }) {
        rule.onNodeWithContentDescription(str(R.string.more_actions)).performClick(); settle(5)
        rule.onNodeWithText(str(R.string.edit_text_slides)).performClick(); settle()
        rule.onNode(hasSetTextAction() and hasText("Product launch")).performTextReplacement("Launch 2027"); settle()
    }
}
