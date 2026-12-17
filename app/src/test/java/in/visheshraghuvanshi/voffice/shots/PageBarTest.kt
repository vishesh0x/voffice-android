package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.ui.PAGE_BAR_IDLE_MS
import `in`.visheshraghuvanshi.voffice.ui.PagedReader
import `in`.visheshraghuvanshi.voffice.ui.PdfPageBar
import `in`.visheshraghuvanshi.voffice.ui.ReadMode
import `in`.visheshraghuvanshi.voffice.ui.ZoomState
import `in`.visheshraghuvanshi.voffice.ui.rememberPageBar
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme
import `in`.visheshraghuvanshi.voffice.core.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * The PDF viewer's page bar gets small when the pages scroll or nobody uses it, hides on a tap on the page, and comes back; book view
 * uses the whole reading area. The same reader and bar as the viewer, with plain A4-shaped pages (Robolectric has no PdfRenderer).
 */
class PageBarTest : ScreenTestBase() {
    private var current by mutableIntStateOf(0)
    private var mode by mutableStateOf(ReadMode.Continuous)
    private val count = 10
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun viewer() {
        rule.setContent {
            VofficeTheme(ThemeMode.LIGHT, dynamic = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(Modifier.fillMaxSize()) {
                        val zoom = remember { ZoomState() }
                        val bar = rememberPageBar("test")
                        PagedReader(count, mode, current, null, { current = it }, zoom, Modifier.fillMaxSize(), bar::tap, bar::scrolled) { i, _, m ->
                            Box(m.aspectRatio(0.707f).background(Color.White).border(1.dp, Color(0xFFBBBBBB)).testTag("page-$i"), contentAlignment = Alignment.Center) {
                                Text("Page ${i + 1}", fontSize = 28.sp, color = Color(0xFF444444))
                            }
                        }
                        PdfPageBar(bar, true, Modifier.align(Alignment.BottomCenter),
                            label = if (mode == ReadMode.TwoUp && current + 1 < count) "${current + 1}–${current + 2} / $count" else "${current + 1} / $count",
                            searching = false, canPrev = current > 0, canNext = current < count - 1,
                            onPrev = { current = (current - 1).coerceAtLeast(0) }, onNext = { current = (current + 1).coerceAtMost(count - 1) }, onCount = {}, modeButton = null)
                    }
                }
            }
        }
        settle()
    }

    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/${javaClass.simpleName}-$name.png")
    private fun has(desc: String) = rule.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
    private fun hasText(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private val prev get() = ctx.getString(`in`.visheshraghuvanshi.voffice.R.string.previous_page)

    @Test fun theBarGetsSmallWhenIdleAndOpensAgainOnATap() {
        viewer()
        assertTrue("the bar starts open", has(prev))
        capture("full")
        rule.mainClock.advanceTimeBy(PAGE_BAR_IDLE_MS + 500); settle(5)
        assertTrue("after a short time the bar is small: no page buttons", !has(prev))
        assertTrue("the small bar still shows the page count", hasText("1 / 10"))
        capture("small")
        rule.onNodeWithText("1 / 10").performClick(); settle(3)
        assertTrue("a tap on the small count opens the bar", has(prev))
    }

    @Test fun scrollingMakesTheBarSmall() {
        viewer()
        assertTrue(has(prev))
        rule.onNodeWithTag("pdf-pages").performTouchInput { swipeUp(startY = bottom * 0.7f, endY = bottom * 0.4f, durationMillis = 1500) }
        settle(3)
        assertTrue("scrolling the pages makes the bar small", !has(prev))
        assertTrue("the count is still there", rule.onAllNodesWithText("/ 10", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aTapOnThePageHidesTheBarAndAnotherBringsItBack() {
        viewer()
        rule.onNodeWithTag("pdf-pages").performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(400); settle(4)
        assertEquals("a tap on the page hides the bar", 0, rule.onAllNodesWithTag("pdf-page-bar").fetchSemanticsNodes().size)
        capture("hidden")
        rule.onNodeWithTag("pdf-pages").performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(400); settle(4)
        assertTrue("another tap brings it back, open", has(prev))
    }

    private fun bookPage(): androidx.compose.ui.geometry.Rect = rule.onNodeWithTag("page-0").fetchSemanticsNode().boundsInRoot
    private fun root() = rule.onRoot().fetchSemanticsNode().boundsInRoot

    /** Phone, portrait: the two pages share the width, each close to half of it. */
    @Test fun bookViewFillsAPhoneInPortrait() {
        mode = ReadMode.TwoUp; viewer(); capture("book-phone-portrait")
        val p = bookPage(); val r = root()
        assertTrue("each page is close to half the width: ${p.width} of ${r.width}", p.width >= r.width * 0.47f)
    }

    /** Phone, landscape: the pages are as tall as the area allows. */
    @Config(qualifiers = "w915dp-h412dp-xxhdpi")
    @Test fun bookViewFillsAPhoneInLandscape() {
        mode = ReadMode.TwoUp; viewer(); capture("book-phone-landscape")
        val p = bookPage(); val r = root()
        assertTrue("the pages fill the height: ${p.height} of ${r.height}", p.height >= r.height * 0.95f)
    }

    /** Tablet, landscape. */
    @Config(qualifiers = "w1280dp-h800dp-xhdpi")
    @Test fun bookViewFillsATablet() {
        mode = ReadMode.TwoUp; viewer(); capture("book-tablet")
        val p = bookPage(); val r = root()
        assertTrue("the pages fill the height: ${p.height} of ${r.height}", p.height >= r.height * 0.95f)
    }
}
