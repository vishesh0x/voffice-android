package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.ui.PagedReader
import `in`.visheshraghuvanshi.voffice.ui.ReadMode
import `in`.visheshraghuvanshi.voffice.ui.ZoomState
import `in`.visheshraghuvanshi.voffice.ui.mostVisible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The page counter of the PDF viewer follows the page on screen: while scrolling the page list, page by page and spread by spread,
 * after "go to page", and when the layout changes. The pages are plain A4-shaped boxes (Robolectric has no PdfRenderer), drawn by the
 * same reader the viewer uses.
 */
class PageCounterTest : ScreenTestBase() {
    private var current by mutableIntStateOf(0)
    private var mode by mutableStateOf(ReadMode.Continuous)
    private var jump by mutableStateOf<Pair<Int, Long>?>(null)
    private val count = 10

    private fun go(p: Int) { current = p; jump = p to System.nanoTime() }

    private fun label() = if (mode == ReadMode.TwoUp && current + 1 < count) "${current + 1}–${current + 2} / $count" else "${current + 1} / $count"

    private fun reader() {
        rule.setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFFEDEAE4)) {
                    Box(Modifier.fillMaxSize()) {
                        val zoom = remember { ZoomState() }
                        PagedReader(count, mode, current, jump, { current = it }, zoom, Modifier.fillMaxSize()) { i, _, m ->
                            Box(m.aspectRatio(0.707f).background(Color.White).border(1.dp, Color(0xFFBBBBBB)), contentAlignment = Alignment.Center) {
                                Text("Page ${i + 1}", fontSize = 40.sp, color = Color(0xFF444444))
                            }
                        }
                        Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp), shape = MaterialTheme.shapes.extraLarge, color = Color(0xFF303030)) {
                            Text(label(), color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp).testTag("counter"))
                        }
                    }
                }
            }
        }
        settle()
    }

    private fun capture(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/${javaClass.simpleName}-$name.png")

    @Test fun scrollingThePageListMovesTheCounter() {
        reader()
        assertEquals(0, current)
        capture("list-top")
        // Slow drags (no fling): each moves the list by most of a screen, about one and a half A4 pages on a phone.
        fun drag() { rule.onNodeWithTag("pdf-pages").performTouchInput { swipeUp(bottom * 0.9f, top + bottom * 0.1f, 3000) }; settle() }
        drag()
        assertTrue("one drag moves past page 1, the counter shows ${current + 1}", current in 1..2)
        val seen = mutableListOf(current)
        repeat(3) { drag(); seen += current }
        assertTrue("the counter goes up with every drag: $seen", seen.zipWithNext().all { (a, b) -> b > a })
        val mid = current
        assertTrue("after four drags the counter shows ${mid + 1}", mid in 3..8)
        capture("list-scrolled")
        repeat(10) { rule.onNodeWithTag("pdf-pages").performTouchInput { swipeUp(bottom * 0.9f, top + bottom * 0.1f, 200) }; settle(5) }
        settle()
        assertEquals("at the end of the list the counter shows the last page", count - 1, current)
    }

    @Test fun goToPageScrollsTheListAndKeepsTheCounter() {
        reader()
        rule.runOnIdle { go(6) }
        settle()
        assertEquals(6, current)
        capture("list-go-to-7")
    }

    @Test fun bookViewCountsPagesNotSpreadsAndKeepsThePlaceWhenTheLayoutChanges() {
        reader()
        rule.runOnIdle { go(6) }
        settle()
        rule.runOnIdle { mode = ReadMode.TwoUp }
        settle()
        assertEquals("page 7 opens in the spread 7–8", 6, current)
        capture("book-7-8")
        rule.onNodeWithTag("pdf-pages").performTouchInput { swipeLeft() }
        settle()
        assertEquals("the next spread is 9–10", 8, current)
        rule.runOnIdle { mode = ReadMode.Single }
        settle()
        assertEquals("single pages open at page 9", 8, current)
        rule.onNodeWithTag("pdf-pages").performTouchInput { swipeLeft() }
        settle()
        assertEquals(9, current)
        rule.runOnIdle { mode = ReadMode.TwoUp }
        settle()
        assertEquals("page 10 is alone in the last spread", 8, current)
        rule.runOnIdle { mode = ReadMode.Continuous }
        settle()
        assertEquals("the page list opens at the same page", 8, current)
        capture("list-after-book")
    }

    /** Slides on a phone: after scrolling to the last slide, Play starts the show there (it started at the slide at the top before). */
    @Test fun playStartsAtTheSlideOnScreen() {
        shot("deck-top") { `in`.visheshraghuvanshi.voffice.ui.DeckScreen(corpus("launch.pptx"), {}) }
        repeat(6) { rule.onRoot().performTouchInput { swipeUp(bottom * 0.85f, bottom * 0.25f, 3000) }; settle(10) }
        settle()
        assertEquals("the list shows slide 5 once", 1, rule.onAllNodesWithText("5 / 5").fetchSemanticsNodes().size)
        rule.onNodeWithContentDescription("Present").performClick()
        settle()
        capture("deck-play-from-end")
        assertEquals("the show opens at slide 5", 2, rule.onAllNodesWithText("5 / 5").fetchSemanticsNodes().size)
    }

    @Test fun theMostVisiblePageWins() {
        // Viewport 0..1000; page 1 shows 200 px, page 2 shows 800 px.
        assertEquals(1, mostVisible(listOf(Triple(0, -600, 800), Triple(1, 212, 800)), 0, 1000))
        assertEquals(0, mostVisible(listOf(Triple(0, 0, 800), Triple(1, 812, 800)), 0, 1000))
        assertEquals(0, mostVisible(emptyList(), 0, 1000))
    }
}
