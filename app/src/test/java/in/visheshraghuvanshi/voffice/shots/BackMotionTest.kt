package `in`.visheshraghuvanshi.voffice.shots

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.core.ThemeMode
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import `in`.visheshraghuvanshi.voffice.ui.LocalWin
import `in`.visheshraghuvanshi.voffice.ui.rememberWinInfo
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What Back does between tabs: the frames in the middle of a Back gesture, and where Back goes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class BackMotionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun settle(n: Int = 20) { repeat(n) { rule.waitForIdle(); Thread.sleep(30); rule.mainClock.advanceTimeBy(100) } }
    private fun cap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/${javaClass.simpleName}-$name.png")

    private fun app() {
        rule.setContent {
            VofficeTheme(ThemeMode.LIGHT, dynamic = false) {
                CompositionLocalProvider(LocalWin provides rememberWinInfo()) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { AppNav(null, {}) }
                }
            }
        }
        settle()
    }
    private fun widthOf(text: String) = rule.onAllNodesWithText(text).onFirst().fetchSemanticsNode().boundsInRoot.width
    private fun back(name: String, mid: () -> Unit = {}) {
        val d = rule.activity.onBackPressedDispatcher
        assertTrue("the app handles Back", d.hasEnabledCallbacks())
        rule.runOnUiThread { d.dispatchOnBackStarted(BackEventCompat(10f, 1000f, 0f, BackEventCompat.EDGE_LEFT)) }
        settle(2)
        for (p in listOf(0.25f, 0.5f, 0.75f)) {
            rule.runOnUiThread { d.dispatchOnBackProgressed(BackEventCompat(10f + 600f * p, 1000f, p, BackEventCompat.EDGE_LEFT)) }
            settle(3)
            cap("$name-gesture-${(p * 100).toInt()}")
            mid()
        }
        rule.runOnUiThread { d.onBackPressed() }
        settle()
        cap("$name-after-back")
    }

    /** Tab to tab: a Back gesture must not scale the leaving tab (it fades and moves a little, at full size). */
    @Test fun backGestureBetweenTabsDoesNotShrinkTheScreen() {
        app()
        rule.onAllNodesWithText("Tools")[0].performClick()
        settle()
        cap("tools")
        val full = widthOf("Merge")
        back("tools") {
            val now = runCatching { widthOf("Merge") }.getOrNull()
            if (now != null) assertEquals("Tools is drawn at full size during the gesture (no shrinking box)", full, now, 0.5f)
        }
        assertTrue("Back from Tools lands on Files", rule.onAllNodesWithText("Search files and their text").fetchSemanticsNodes().isNotEmpty())
    }

    /** A file opened from its row grows out of that row, and a Back gesture takes it back into the row. */
    @Test fun aFileGrowsOutOfItsRowAndGoesBackIntoIt() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = java.io.File(ctx.filesDir, "report.docx").apply { writeBytes(this@BackMotionTest.javaClass.classLoader!!.getResourceAsStream("corpus/report.docx")!!.readBytes()) }
        runBlocking { ctx.prefs.addRecent(DocEntry(android.net.Uri.fromFile(f).toString(), "report.docx", f.length(), System.currentTimeMillis())) }
        app()
        cap("files")
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithText("report.docx").onLast().performClick()
        val frames = mutableListOf<Float>()
        for (ms in listOf(40L, 100L, 160L, 240L)) {
            rule.mainClock.advanceTimeBy(ms - (frames.size.let { if (it == 0) 0L else listOf(40L, 100L, 160L, 240L)[it - 1] }))
            Thread.sleep(30)
            cap("open-$ms")
        }
        rule.mainClock.autoAdvance = true
        settle(30)
        cap("open-done")
        back("doc")
        assertTrue("Back from the file lands on Files", rule.onAllNodesWithText("report.docx").fetchSemanticsNodes().isNotEmpty())
    }
}
