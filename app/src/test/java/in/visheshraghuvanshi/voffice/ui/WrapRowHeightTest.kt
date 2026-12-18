package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.office.Sheet
import org.junit.Assert.assertEquals
import org.junit.Test

/** A row with no height of its own grows to fit its wrapped text (website-prospects.xlsx: notes and links were cut off). */
class WrapRowHeightTest {
    private fun sheet() = Sheet("S").apply {
        set(0, 0, "short"); set(0, 1, "a long note that wraps"); set(1, 1, "plain text"); set(2, 1, "wrapped but fixed")
        for (r in 0..2) setFmt(r, 1, fmtOf(r, 1).copy(wrap = true))
        setFmt(1, 1, fmtOf(1, 1).copy(wrap = false))
        rowHeights[2] = 15f
    }
    // One "line" per 5 characters, 10 px each.
    private val h: (Int, String) -> Float = { _, t -> ((t.length + 4) / 5) * 10f }

    @Test fun wrappedTextSetsTheRowHeight() {
        val s = sheet()
        assertEquals(50f, wrapRowHeight(s, 0, 10, { c -> s.raw(0, c) }, h), 0f)
    }

    @Test fun noWrapOrOwnHeightGivesZero() {
        val s = sheet()
        assertEquals(0f, wrapRowHeight(s, 1, 10, { c -> s.raw(1, c) }, h), 0f)
        assertEquals(0f, wrapRowHeight(s, 2, 10, { c -> s.raw(2, c) }, h), 0f)
    }

    @Test fun mergedAndHiddenCellsDoNotCount() {
        val s = sheet(); s.merge(0, 1, 0, 2)
        assertEquals(0f, wrapRowHeight(s, 0, 10, { c -> s.raw(0, c) }, h), 0f)
        val t = sheet(); t.setColsHidden(1, 1, true)
        assertEquals(0f, wrapRowHeight(t, 0, 10, { c -> t.raw(0, c) }, h), 0f)
    }
}
