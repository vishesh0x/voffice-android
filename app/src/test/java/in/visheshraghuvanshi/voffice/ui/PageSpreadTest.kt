package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** A tap on a page in Pages side by side goes back to the first paragraph that starts on that page. */
class PageSpreadTest {
    @Test fun firstParagraphOfAPage() {
        val pages = intArrayOf(1, 1, 1, 2, 2, 4)
        assertEquals(0, firstParaOn(pages, 1))
        assertEquals(3, firstParaOn(pages, 2))
        // No paragraph starts on page 3: the long paragraph that runs over it from page 2.
        assertEquals(4, firstParaOn(pages, 3))
        assertEquals(5, firstParaOn(pages, 4))
        // A page after the last start: the last paragraph.
        assertEquals(5, firstParaOn(pages, 9))
        assertEquals(0, firstParaOn(IntArray(0), 1))
    }
}
