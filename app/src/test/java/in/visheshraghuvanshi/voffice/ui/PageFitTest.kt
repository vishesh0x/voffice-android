package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageFitTest {
    @Test fun fitWidthZoomsATallPageUntilItFillsTheWidth() {
        // A 1000 x 1000 cell and an A4 page (0.707): the page shows 707 wide, so the zoom is 1000 / 707.
        assertEquals(1000f / 707f, fitWidthScale(1000f, 1000f, 0.707f), 1e-3f)
        // A wide page already fills the width.
        assertEquals(1f, fitWidthScale(1000f, 1000f, 1.5f), 0f)
        // Never more than 5x, and nothing odd for empty sizes.
        assertEquals(5f, fitWidthScale(1000f, 10f, 0.5f), 0f)
        assertEquals(1f, fitWidthScale(0f, 1000f, 0.707f), 0f)
    }

    @Test fun fitPageMakesOnePageAsTallAsTheViewer() {
        assertEquals(707f, fitPageWidth(1000f, 1000f, 0.707f), 1e-3f)
        assertEquals(800f, fitPageWidth(800f, 2000f, 0.707f), 0f)
        assertEquals(800f, fitPageWidth(800f, 2000f, 0f), 0f)
    }
}
