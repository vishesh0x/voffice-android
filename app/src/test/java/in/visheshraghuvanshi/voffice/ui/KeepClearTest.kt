package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The scroll that brings the text cursor above the toolbar that floats over the page. */
class KeepClearTest {
    @Test fun theCursorRestsAboveTheBar() {
        assertEquals("in view already", 0f, distanceClearOf(100f, 300f, 40f, 1000f), 0f)
        assertEquals("under the bar: up, to rest on it", 50f, distanceClearOf(100f, 910f, 40f, 1000f), 0f)
        assertEquals("under the keyboard: up", 640f, distanceClearOf(100f, 1500f, 40f, 1000f), 0f)
        assertEquals("above the view: down", -200f, distanceClearOf(100f, -200f, 40f, 1000f), 0f)
        assertEquals("taller than the view stays", 0f, distanceClearOf(100f, -50f, 2000f, 1000f), 0f)
        assertEquals("a low window has no room to give", 0f, distanceClearOf(100f, 130f, 40f, 180f), 0f)
    }
}
