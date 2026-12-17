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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.visheshraghuvanshi.voffice.ui.PagedReader
import `in`.visheshraghuvanshi.voffice.ui.ReadMode
import `in`.visheshraghuvanshi.voffice.ui.ZoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A finger moves a zoomed PDF page in every layout: on the first page of the page list (where the list cannot scroll back), on the
 * last page, and in single-page view, where a push past the edge of the zoomed page turns the page.
 */
class PdfPanTest : ScreenTestBase() {
    private var current by mutableIntStateOf(0)
    private val zoom = ZoomState()

    private fun reader(mode: ReadMode, count: Int = 5, start: Int = 0) {
        current = start
        rule.setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFFEDEAE4)) {
                    PagedReader(count, mode, start, null, { current = it }, zoom, Modifier.fillMaxSize()) { i, _, m ->
                        Box(m.aspectRatio(0.707f).background(Color.White).border(1.dp, Color(0xFFBBBBBB)), contentAlignment = Alignment.Center) {
                            Text("Page ${i + 1}", fontSize = 40.sp)
                        }
                    }
                }
            }
        }
        settle()
    }

    private fun drag(from: Offset, to: Offset) {
        rule.onNodeWithTag("pdf-pages").performTouchInput { swipe(Offset(width * from.x, height * from.y), Offset(width * to.x, height * to.y), 400) }
        settle()
    }

    private fun zoomIn() { rule.runOnIdle { zoom.zoomTo(2.2f) }; settle() }

    @Test fun theFirstPageMovesDownWhenZoomed() {
        reader(ReadMode.Continuous)
        zoomIn()
        val top = zoom.offsetY
        drag(Offset(0.5f, 0.3f), Offset(0.5f, 0.7f))
        assertTrue("the zoomed first page moves down, offset ${zoom.offsetY} (was $top)", zoom.offsetY > top + 100f)
        assertEquals(0, current)
        // And back up: the pan is undone first, then the list scrolls on.
        drag(Offset(0.5f, 0.8f), Offset(0.5f, 0.1f))
        drag(Offset(0.5f, 0.8f), Offset(0.5f, 0.1f))
        assertTrue("the list scrolls after the pan is undone, offset ${zoom.offsetY}", zoom.offsetY <= 0.5f)
    }

    @Test fun sidewaysPanWorksOnTheFirstPage() {
        reader(ReadMode.Continuous)
        zoomIn()
        drag(Offset(0.3f, 0.5f), Offset(0.8f, 0.5f))
        assertTrue("the zoomed page moves right, offset ${zoom.offsetX}", zoom.offsetX > 100f)
    }

    @Test fun theLastPageMovesUpWhenZoomed() {
        reader(ReadMode.Continuous, count = 3, start = 2)
        zoomIn()
        repeat(4) { drag(Offset(0.5f, 0.85f), Offset(0.5f, 0.1f)) }
        assertTrue("the end of the last page can be reached, offset ${zoom.offsetY}", zoom.offsetY < -100f)
        assertEquals(2, current)
    }

    @Test fun aZoomedSinglePageTurnsAtItsEdge() {
        reader(ReadMode.Single)
        zoomIn()
        // First the page pans to its right edge (and does not turn), then a further push turns to page 2.
        drag(Offset(0.9f, 0.5f), Offset(0.1f, 0.5f))
        assertEquals(0, current)
        assertTrue("the page is at its right edge, offset ${zoom.offsetX}", zoom.offsetX < -100f)
        drag(Offset(0.9f, 0.5f), Offset(0.1f, 0.5f))
        assertEquals(1, current)
        assertEquals(1f, zoom.scale, 0f)  // a new page starts at its whole size
        // A small pan on a zoomed page does not turn it.
        zoomIn()
        drag(Offset(0.5f, 0.5f), Offset(0.45f, 0.5f))
        assertEquals(1, current)
        // At the left edge, a push to the right goes back to page 1.
        drag(Offset(0.1f, 0.5f), Offset(0.9f, 0.5f))
        drag(Offset(0.1f, 0.5f), Offset(0.9f, 0.5f))
        assertEquals(0, current)
    }

    @Test fun aZoomedSinglePageMovesUpAndDown() {
        reader(ReadMode.Single)
        zoomIn()
        drag(Offset(0.5f, 0.3f), Offset(0.5f, 0.7f))
        assertTrue("the zoomed page moves down, offset ${zoom.offsetY}", zoom.offsetY > 100f)
        assertEquals(0, current)
    }
}
