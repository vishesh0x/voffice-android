package `in`.visheshraghuvanshi.voffice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.ThemeMode
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.ui.*
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A picture of each screen in the app's own window, upright and sideways, light and dark, and with the keyboard, to look at how the
 * screens keep clear of the system bars, the camera cut-out and the keyboard. Only on request, as it takes minutes:
 * `am instrument -e edge <name of the folder>`. Next to the pictures, report.txt lists what can be pressed but is under a bar.
 */
@RunWith(AndroidJUnit4::class)
class EdgeToEdgeOnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = ins.targetContext
    private val args = InstrumentationRegistry.getArguments()
    /** For a slow emulator: -e pace 4 waits four times as long. -e only word,sheet takes only these screens, and word-sideways only that way. */
    private val pace = args.getString("pace")?.toLongOrNull() ?: 1
    private val only = args.getString("only")?.split(',')?.toSet()
    private fun pause(ms: Long) = SystemClock.sleep(ms * pace)
    private var content by mutableStateOf<@Composable () -> Unit>({})
    private var theme by mutableStateOf(ThemeMode.LIGHT)
    private var round by mutableStateOf(0)
    private lateinit var dir: File
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun asset(name: String): Uri = Uri.fromFile(File(ctx.cacheDir, name).also { f -> ins.context.assets.open(name).use { i -> f.outputStream().use { i.copyTo(it) } } })
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    private fun show(c: @Composable () -> Unit) { ins.runOnMainSync { content = c; round++ }; pause(700); settled(); pause(300) }

    /** Waits until the picture stops to change, as an emulator can need seconds for one screen. */
    private fun settled() {
        val drawn = java.util.concurrent.CountDownLatch(1)
        scenario.onActivity { a -> a.window.decorView.let { v -> v.viewTreeObserver.registerFrameCommitCallback { drawn.countDown() }; v.invalidate() } }
        drawn.await(20, java.util.concurrent.TimeUnit.SECONDS)
        var last: Bitmap? = null; val end = SystemClock.uptimeMillis() + 15_000 * pace
        while (SystemClock.uptimeMillis() < end) {
            pause(500)
            val now = ins.uiAutomation.takeScreenshot()?.copy(Bitmap.Config.ARGB_8888, false)
            if (now != null && last != null && now.sameAs(last)) return
            last = now
        }
    }

    private fun shot(name: String) {
        settled()
        val b = ins.uiAutomation.takeScreenshot() ?: return
        val soft = b.copy(Bitmap.Config.ARGB_8888, false)
        val w = if (soft.width < soft.height) 420 else 840
        Bitmap.createScaledBitmap(soft, w, soft.height * w / soft.width, true).let { s -> File(dir, "$name.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
        // What can be pressed, with its middle under a bar, the cut-out or the keyboard.
        var bars = emptyList<Pair<String, Rect>>()
        scenario.onActivity { a ->
            val v = a.window.decorView; val i = WindowInsetsCompat.toWindowInsetsCompat(v.rootWindowInsets ?: return@onActivity)
            bars = listOf("status bar" to WindowInsetsCompat.Type.statusBars(), "navigation bar" to WindowInsetsCompat.Type.tappableElement(), "cut-out" to WindowInsetsCompat.Type.displayCutout(), "keyboard" to WindowInsetsCompat.Type.ime())
                .flatMap { (n, t) -> val e = i.getInsets(t); listOf(n to Rect(0, 0, v.width, e.top), n to Rect(0, v.height - e.bottom, v.width, v.height), n to Rect(0, 0, e.left, v.height), n to Rect(v.width - e.right, 0, v.width, v.height)) }
                .filter { !it.second.isEmpty }
        }
        OnScreen.fresh(); pause(300)
        val under = OnScreen.nodes().filter { it.packageName == ctx.packageName && it.isVisibleToUser && (it.isClickable || it.isEditable) }.mapNotNull { n ->
            val r = Rect().also(n::getBoundsInScreen)
            bars.firstOrNull { it.second.contains(r.centerX(), r.centerY()) }?.let { "${it.first}: ${n.contentDescription ?: n.text ?: n.className} $r" }
        }
        // Where the parts that scroll end: above the keyboard.
        val ends = OnScreen.nodes().filter { it.packageName == ctx.packageName && it.isVisibleToUser && it.isScrollable }.map { n -> Rect().also(n::getBoundsInScreen).bottom }
        // The background of the two bars, as the corner of the screen shows it: the same colour as the page, no black or grey band.
        fun at(x: Int, y: Int) = "#%06x".format(soft.getPixel(x, y) and 0xFFFFFF)
        val band = "colours: under the status bar ${at(soft.width / 2, 3)}, middle ${at(4, soft.height / 2)}, over the navigation bar ${at(soft.width / 4, soft.height - 3)}, icons at the top ${ink(soft)}, scroll areas end at $ends"
        File(dir, "report.txt").appendText("$name $band ${bars.map { it.first + it.second.toShortString() }}\n" + under.joinToString("") { "    $it\n" })
    }

    /** The darkest and the lightest pixel of the left part of the status bar, where the clock is: icons that show differ from the page. */
    private fun ink(b: Bitmap): String {
        val lum = (0 until b.width / 3 step 2).flatMap { x -> (0 until minOf(b.height / 12, 200) step 2).map { y -> androidx.core.graphics.ColorUtils.calculateLuminance(b.getPixel(x, y)) } }
        return "%.2f to %.2f".format(lum.min(), lum.max())
    }

    /** Presses the first text field, so that the keyboard opens. */
    private fun keyboard(last: Boolean = false) {
        OnScreen.fresh(); pause(300)
        val f = OnScreen.nodes().filter { it.packageName == ctx.packageName && it.isEditable && it.isVisibleToUser }.let { if (last) it.lastOrNull() else it.firstOrNull() } ?: return
        val r = Rect().also(f::getBoundsInScreen)
        OnScreen.shell("input tap ${r.centerX()} ${r.centerY()}"); pause(1200)
    }
    private fun closeKeyboard() { scenario.onActivity { a -> androidx.core.view.WindowCompat.getInsetsController(a.window, a.window.decorView).hide(WindowInsetsCompat.Type.ime()) }; pause(600) }
    private fun tap(id: Int, vararg a: Any) = OnScreen.look(str(id, *a), wait = 6000)?.let { OnScreen.press(it); pause(800) }

    private fun tour(way: String) {
        fun one(name: String, more: () -> Unit = {}, shell: Boolean = false, c: @Composable () -> Unit) = if (only != null && name !in only && "$name-$way" !in only) Unit else runCatching { show { if (shell) c() else NavShell(null, {}, {}) { c() } }; shot("$name-$way"); more(); closeKeyboard() }
            .onFailure { File(dir, "report.txt").appendText("$name-$way FAILED $it\n") }.let { }
        val pdf = asset("letter.pdf"); val docx = asset("report.docx"); val xlsx = asset("sales.xlsx"); val pptx = asset("launch.pptx")
        val photo = File(ctx.cacheDir, "photo.jpg").apply { outputStream().use { Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF6B5A48.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        val scan = ScanViewModel().apply { pages.add(ScanPage(photo)) }
        one("home", { keyboard(); shot("home-keyboard-$way"); closeKeyboard(); tap(R.string.create_or_open); shot("home-create-$way") }, shell = true) { AppNav(null, {}) }
        one("scans", shell = true) { NavShell(Dest.Scan, {}, {}) { ScansScreen({}, {}, {}) } }
        one("tools", shell = true) { NavShell(Dest.Tools, {}, {}) { ToolsScreen({ _, _ -> }, {}) } }
        one("tool", { keyboard(last = true); shot("tool-keyboard-$way") }) { ToolScreen(Tool.PROTECT, pdf, {}, {}) }
        one("settings", shell = true) { NavShell(Dest.Settings, {}, {}) { SettingsScreen() } }
        one("onboarding") { OnboardingScreen {} }
        one("lock") { LockScreen({}, {}) }
        one("pdf", { tap(R.string.more_actions); shot("pdf-menu-$way") }) { PdfViewerScreen(pdf, {}, { _, _ -> }) }
        one("annotate") { AnnotateScreen(pdf, onBack = {}, onSaved = {}) }
        one("redact") { RedactScreen(pdf, {}, {}) }
        one("organize") { PageOrganizerScreen(pdf, {}, {}) }
        one("form", { keyboard(last = true); shot("form-keyboard-$way") }) { FormScreen(asset("form.pdf"), {}, {}) }
        one("reading-view") { ReadingView(pdf, 0) {} }
        one("word", { keyboard(last = true); shot("word-keyboard-$way") }) { WordScreen(docx, {}, {}) }
        one("sheet", { tap(R.string.edit); keyboard(last = true); shot("sheet-keyboard-$way") }) { SheetScreen(xlsx, {}) }
        one("slides", { tap(R.string.edit_text_slides); shot("slides-edit-$way") }) { DeckScreen(pptx, {}) }
        one("slide-show", { tap(R.string.present); shot("slide-show-on-$way"); OnScreen.shell("input keyevent KEYCODE_ESCAPE") }) { DeckScreen(pptx, {}) }
        one("image") { ImageScreen(Uri.fromFile(photo), {}, {}, {}) }
        one("scan-edit", { tap(R.string.crop); shot("scan-crop-$way") }) { ScanEditScreen(scan, {}, {}, {}) }
        one("camera") { ScanScreen(scan, {}, {}) }
        one("trash") { TrashDialog({}, {}) }
        one("licences") { LicencesDialog {} }
        one("signature-sheet", { tap(R.string.draw_signature); shot("signature-pad-$way") }) { SignatureSheet(0xFF000000.toInt(), {}, {}, {}) }
        one("comments", { keyboard(last = true); shot("comments-keyboard-$way") }) { CommentsSheet(androidx.compose.runtime.remember { `in`.visheshraghuvanshi.voffice.office.DocModel(listOf(`in`.visheshraghuvanshi.voffice.office.Para())) }, 0, {}, {}, {}) }
        one("name-dialog", { keyboard(); shot("name-dialog-keyboard-$way") }) { NameDialog(R.string.add_bookmark_here, R.string.bookmark_name, "", {}, {}) }
        one("blank") {}
    }

    @Test fun pictures() {
        val name = args.getString("edge"); assumeTrue("only on request", name != null)
        dir = File(ctx.getExternalFilesDir(null), "edge/$name").apply { deleteRecursively(); mkdirs() }
        runBlocking { ctx.prefs.setOnboarded(true) }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.onActivity { a ->
                a.setContent {
                    VofficeTheme(theme, dynamic = false) {
                        CompositionLocalProvider(LocalWin provides rememberWinInfo()) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { key(round) { content() } } }
                    }
                }
            }
            for ((way, turn, mode) in listOf(Triple("upright", android.app.UiAutomation.ROTATION_FREEZE_0, ThemeMode.LIGHT), Triple("sideways", android.app.UiAutomation.ROTATION_FREEZE_90, ThemeMode.DARK))) {
                ins.uiAutomation.setRotation(turn); ins.runOnMainSync { theme = mode }; pause(1500)
                tour(way)
            }
        } finally { quietly { ins.uiAutomation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_0) }; scenario.close() }
    }
}
