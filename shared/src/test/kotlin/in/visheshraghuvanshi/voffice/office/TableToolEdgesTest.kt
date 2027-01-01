package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The table tools on rows of different length and on cells that are not there any more. */
class TableToolEdgesTest {
    @Test fun mergeIntoAShortRowKeepsTheText() {
        val t = TableData(listOf(listOf("A"), listOf("B", "C", "D")))
        t.mergeCells(0, 2, 2, 1)
        assertEquals("D", t.cells[0][2]); assertEquals("", t.cells[1][2]); assertEquals(2 to 1, t.spanAt(0, 2))
    }

    @Test fun aCellThatIsNotThereIsNotMerged() {
        for ((r, c) in listOf(5 to 0, 0 to 9, -1 to 0, 0 to -1)) {
            val t = TableData(listOf(listOf("A", "B"), listOf("C", "D")))
            t.mergeCells(r, c, 2, 2); t.splitCell(r, c)
            assertTrue("$r, $c", t.spans.isEmpty()); assertEquals(listOf("A", "B"), t.cells[0].toList())
        }
        TableData(emptyList()).mergeCells(0, 0, 2, 2)
    }

    /** The keys of a list on the screen must differ: an identity hash can come twice in a long document. */
    @Test fun eachParagraphAndCommentHasItsOwnNumber() {
        val n = 200_000
        assertEquals(n, (1..n).mapTo(HashSet()) { Para().id }.size)
        assertEquals(1000, (1..1000).mapTo(HashSet()) { Comment("", "", "", null).id }.size)
    }
}
