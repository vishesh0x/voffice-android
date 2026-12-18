package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.core.ThemeMode
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.layoutPages
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import `in`.visheshraghuvanshi.voffice.ui.LocalWin
import `in`.visheshraghuvanshi.voffice.ui.rememberWinInfo
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Look check of a local folder of real files (KIT_DIR, for example a client's document kit): each file opened in its
 * screen as a user opens it from Files, and the print pages of each Word file, as pictures in build/outputs/kit.
 * KIT_ONLY=part keeps only the files whose name has that part. Without KIT_DIR the test does not run, and no file is
 * kept in the repository.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h2400dp-xhdpi")
class KitLookTest(private val name: String) {
    @get:Rule val rule = createComposeRule()
    companion object {
        private val dir = System.getenv("KIT_DIR")?.let(::File)?.takeIf { it.isDirectory }
        private val only = System.getenv("KIT_ONLY")
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun files(): List<Array<Any>> = dir?.listFiles()?.filter { it.isFile && (only == null || it.name.contains(only)) }
            ?.sortedBy { it.name }?.map { arrayOf<Any>(it.name) } ?: listOf(arrayOf<Any>("none"))
    }
    private val out get() = File("build/outputs/kit").apply { mkdirs() }

    @Test fun screen() = open("screen")

    /** A sheet on a wide screen, to see more columns. */
    @Config(qualifiers = "w1280dp-h900dp-mdpi")
    @Test fun wide() { assumeTrue(name.endsWith(".xlsx")); open("wide") }

    private fun open(kind: String) {
        assumeTrue(dir != null)
        val f = File(dir, name)
        rule.setContent {
            VofficeTheme(ThemeMode.LIGHT, dynamic = false) {
                CompositionLocalProvider(LocalWin provides rememberWinInfo()) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { AppNav(Uri.fromFile(f), {}) }
                }
            }
        }
        repeat(40) { rule.waitForIdle(); Thread.sleep(60); rule.mainClock.advanceTimeBy(100) }
        rule.onRoot().captureRoboImage("${out.absolutePath}/$kind-${f.nameWithoutExtension}.png")
        assertTrue("$name shows an error", rule.onAllNodes(hasText("Can’t", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test fun pages() {
        assumeTrue(dir != null && name.endsWith(".docx"))
        val f = File(dir, name)
        val m = f.inputStream().use { Formats.readDoc(it, "docx") }
        val pages = ArrayList<android.graphics.Bitmap>()
        Docx.layoutPages(m, begin = { _ ->
            val b = android.graphics.Bitmap.createBitmap((m.looks.page.wPt * 1.5f).toInt(), (m.looks.page.hPt * 1.5f).toInt(), android.graphics.Bitmap.Config.ARGB_8888)
            b.eraseColor(android.graphics.Color.WHITE); pages += b; android.graphics.Canvas(b).also { it.scale(1.5f, 1.5f) }
        }, end = {})
        pages.take(4).forEachIndexed { k, b -> File(out, "page-${f.nameWithoutExtension}-${k + 1}.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
