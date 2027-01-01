package `in`.visheshraghuvanshi.voffice.ui

import documents.core.DocStop
import `in`.visheshraghuvanshi.voffice.office.plainPlace
import `in`.visheshraghuvanshi.voffice.office.tabGaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A tab shows as a gap up to its stop ("1What you want to achieve" had none), and the text keeps its length. */
class TabGapTest {
    @Test fun tabShowsAsWideSpaceAndKeepsLength() {
        val t = "1\tWhat you want to achieve"
        val shown = showTabs(t)
        assertEquals(t.length, shown.length)
        assertFalse('\t' in shown)
        assertEquals('\u2003', shown[1])
    }

    /** Each letter is 10 points wide here. */
    private fun gaps(t: String, vararg stops: DocStop, from: Float = 0f, width: Float = 400f) =
        tabGaps(t, plainPlace().copy(stops = stops.toList()), from, 36f, width) { a, b -> (b - a) * 10f }.map { it.at to it.width }

    @Test fun aTabGoesToItsStop() {
        assertEquals(listOf(1 to 26f), gaps("1\tWhat"))
        assertEquals(listOf(1 to 26f, 3 to 26f), gaps("1\t2\t3"))
        assertEquals("the first line starts later", listOf(1 to 22f), gaps("1\tx", from = 40f))
        assertEquals("a line that came from the file", listOf(1 to 26f, 4 to 26f), gaps("1\t\n1\t"))
        assertEquals(listOf(1 to 190f), gaps("1\tx", DocStop(200f, 0u, "")))
        assertEquals("a right stop", listOf(1 to 160f), gaps("1\txyz", DocStop(200f, 2u, ".")))
        assertEquals("a centre stop", listOf(1 to 170f), gaps("1\tabcd", DocStop(200f, 1u, "")))
        assertEquals("a decimal stop", listOf(1 to 170f), gaps("1\t12.345", DocStop(200f, 3u, "")))
        // At the edge the text gets one point of room, so that it stays on its line.
        assertEquals(listOf(1 to 359f), gaps("1\txyz", DocStop(400f, 2u, "")))
    }
}
