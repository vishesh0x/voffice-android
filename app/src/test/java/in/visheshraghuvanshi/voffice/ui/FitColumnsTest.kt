package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Virek kit's timeline table has a narrow first column; on a phone its words broke ("Wee k 0"). A column is now never
 *  narrower than its widest word; the room comes from the wider columns, and the table scrolls only when there is none. */
class FitColumnsTest {
    private fun near(a: List<Float>, b: List<Float>) = a.zip(b).forEach { (x, y) -> assertEquals(y, x, 0.01f) }

    @Test fun sharesWhenWordsFit() = near(fitColumns(listOf(1f, 3f), listOf(10f, 10f), 400f), listOf(100f, 300f))

    @Test fun narrowColumnTakesRoomFromWideOnes() {
        val w = fitColumns(listOf(0.1f, 0.9f), listOf(80f, 50f), 400f)
        near(w, listOf(80f, 320f))
        assertEquals(400f, w.sum(), 0.01f)
    }

    @Test fun tooManyWordsMakeTheTableWider() {
        val w = fitColumns(listOf(1f, 1f, 1f), listOf(200f, 200f, 200f), 300f)
        // Each column keeps its word (capped at 60% of the width): the table is wider than the page and scrolls.
        near(w, listOf(180f, 180f, 180f))
    }

    @Test fun emptyTable() = assertEquals(emptyList<Float>(), fitColumns(emptyList(), emptyList(), 300f))
}

class FitColumnsHostileTest {
    @Test fun hugeFiniteSharesDoNotOverflow() {
        val w = fitColumns(listOf(1e38f, 1e38f), listOf(10f, 10f), 300f)
        assertEquals(2, w.size)
        assertTrue(w.all { it.isFinite() && it >= 0f })
        assertEquals(300f, w.sum(), 1f)
        assertEquals(w[0], w[1], 1f)
    }

    @Test fun hostileSharesAndWidthsStayFinite() {
        val cases = listOf(
            fitColumns(listOf(Float.POSITIVE_INFINITY, 1f), listOf(Float.NaN, -5f), 300f),
            fitColumns(listOf(Float.NaN, -1f), listOf(1e38f, 10f), 300f),
            fitColumns(listOf(1f, 1f), listOf(10f, 10f), 0f),
            fitColumns(listOf(1f, 1f), listOf(10f, 10f), Float.NaN),
        )
        cases.forEach { w -> assertTrue(w.all { it.isFinite() && it >= 0f }) }
    }
}
