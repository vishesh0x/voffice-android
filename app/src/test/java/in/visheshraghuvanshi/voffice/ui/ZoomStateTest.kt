package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pan-and-zoom for PDF pages (single page and book view), pictures and slides. */
class ZoomStateTest {
    private fun page() = ZoomState().apply { boxW = 1000f; boxH = 2000f; panY = true }

    @Test fun zoomKeepsTheTappedPointUnderTheFinger() {
        val z = page()
        val at = Offset(800f, 300f)
        z.zoomTo(2.5f, at)
        // The page point under the finger, before: (800 - 500, 300 - 1000) from the centre; after zoom it must map back to the same place.
        val sx = 500f + (at.x - 500f - z.offsetX) / z.scale * z.scale + z.offsetX
        assertEquals(at.x, sx, 0.5f)
        assertEquals(800f - 500f - (800f - 500f) * 2.5f, z.offsetX, 0.5f)
        assertEquals(300f - 1000f - (300f - 1000f) * 2.5f, z.offsetY, 0.5f)
    }

    @Test fun panStaysInsideThePage() {
        val z = page(); z.zoomTo(2f)
        z.panBy(5000f, -5000f)
        assertEquals(500f, z.offsetX, 0.01f); assertEquals(-1000f, z.offsetY, 0.01f)
    }

    @Test fun listsPanOnlySideways() {
        val z = ZoomState().apply { boxW = 1000f; boxH = 2000f; panY = false }
        z.zoomTo(2f); z.panBy(10f, 300f)
        assertEquals(0f, z.offsetY, 0f)
    }

    private fun list() = ZoomState().apply { boxW = 1000f; boxH = 2000f; panY = false; zoomTo(2f) }

    @Test fun aZoomedListScrollsWhileItCan() {
        val z = list(); var scrolled = 0f
        z.dragList(-200f) { scrolled += it; it }
        assertEquals(100f, scrolled, 0.01f)  // 200 px on screen at 2x is 100 px of the list
        assertEquals(0f, z.offsetY, 0f)
    }

    @Test fun theTopOfTheFirstPageCanBeReached() {
        // At the top the list cannot scroll back, so the drag pans the zoomed view down (up to half the extra height).
        val z = list()
        z.dragList(300f) { 0f }
        assertEquals(300f, z.offsetY, 0.01f)
        z.dragList(5000f) { 0f }
        assertEquals(1000f, z.offsetY, 0.01f)
        // A drag back first undoes that pan, then scrolls the list.
        var scrolled = 0f
        z.dragList(-1200f) { scrolled += it; it }
        assertEquals(0f, z.offsetY, 0.01f); assertEquals(100f, scrolled, 0.01f)
    }

    @Test fun theEndOfTheLastPageCanBeReached() {
        val z = list(); var scrolled = 0f
        // The list has only 50 px left to scroll: those are used, the rest pans the view up.
        z.dragList(-400f) { d -> val used = minOf(d, 50f - scrolled); scrolled += used; used }
        assertEquals(50f, scrolled, 0.01f)
        assertEquals(-300f, z.offsetY, 0.01f)
    }

    @Test fun zoomingAListAtTheTopKeepsThePointUnderTheFingers() {
        val z = ZoomState().apply { boxW = 1000f; boxH = 2000f; panY = false }
        z.zoomTo(2f, Offset(500f, 100f))
        assertEquals(900f, z.offsetY, 0.5f)
    }

    @Test fun doubleTapZoomsInThenBack() {
        val z = page()
        z.toggle(Offset(250f, 500f)); assertEquals(2.5f, z.scale, 0.001f)
        z.toggle(Offset(250f, 500f)); assertEquals(1f, z.scale, 0f); assertEquals(0f, z.offsetX, 0f); assertEquals(0f, z.offsetY, 0f)
        z.zoomTo(9f); assertEquals(5f, z.scale, 0f)
        z.zoomTo(1.01f); assertEquals(1f, z.scale, 0f)
    }
}
