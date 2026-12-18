package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.office.Sheet
import org.junit.Assert.assertEquals
import org.junit.Test

/** A long text shows over the empty cells after it (the Virek invoices' "BILL TO" in a narrow column showed "BILL…"). */
class TextSpillTest {
    @Test fun spillsOverEmptyCellsOnly() {
        val s = Sheet("S").apply { set(0, 1, "BILL TO"); set(0, 4, "CLIENT GSTIN"); set(1, 1, "next"); set(1, 2, "x") }
        assertEquals(3, textSpill(s, 0, 1, 20))   // C and D are empty; E has a value
        assertEquals(1, textSpill(s, 1, 1, 20))   // C has a value: no spill
        assertEquals(19, textSpill(s, 0, 4, 20))  // to the last column
        s.merge(0, 2, 0, 3)
        assertEquals(1, textSpill(s, 0, 1, 20))   // a merged range is not empty space
    }
}
