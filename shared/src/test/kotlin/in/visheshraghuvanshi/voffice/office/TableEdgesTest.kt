package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A table with its own lines draws each one where the file puts it (the Virek kit: dark top rule, light lines inside, no
 *  sides), not a black box round every cell. */
class TableEdgesTest {
    private val none = TableEdge(0f, 0)
    private val top = TableEdge(1f, 0xFF15140F.toInt())
    private val inside = TableEdge(0.5f, 0xFFD9D5CB.toInt())
    private val bottom = TableEdge(0.5f, 0xFFD9D5CB.toInt())

    private fun table() = TableData(List(3) { List(3) { "x" } }).also { it.lines = listOf(top, none, bottom, none, inside, inside) }

    @Test fun outerAndInsideLinesGoToTheRightCells() {
        val t = table()
        assertEquals(listOf(top, none, none, none), t.cellEdges(0, 0))
        assertEquals(listOf(inside, inside, none, none), t.cellEdges(1, 1))
        assertEquals(listOf(inside, inside, bottom, none), t.cellEdges(2, 2))
        // A cell that spans to the last row and column takes the outer lines.
        assertEquals(listOf(inside, inside, bottom, none), t.cellEdges(1, 1, rs = 2, cs = 2))
    }

    @Test fun linesOffAndNoOwnLines() {
        val t = table(); t.borders = false
        assertEquals(List(4) { none }, t.cellEdges(1, 1))
        assertNull(TableData(listOf(listOf("a"))).cellEdges(0, 0))
    }

    @Test fun linesSurviveUndoCopies() {
        val t = table()
        assertEquals(t.lines, t.copy().lines)
    }
}
