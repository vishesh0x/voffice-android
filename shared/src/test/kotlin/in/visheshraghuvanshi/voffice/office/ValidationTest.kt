package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Data validation: what is refused, list choices, moving with edits, undo, and .xlsx / .ods. */
class ValidationTest {
    private fun sheet() = Sheet("S").also { s ->
        listOf("Red", "", "Green", "Red", "Blue").forEachIndexed { r, v -> s.set(r, 5, v) }
        s.validations += Validation(1, 0, 20, 0, Validation.LIST, items = listOf("Yes", "No"))
        s.validations += Validation(1, 1, 20, 1, Validation.WHOLE, CondRule.BETWEEN, "1", "10", error = "1 to 10 only")
        s.validations += Validation(1, 2, 20, 2, Validation.DECIMAL, CondRule.GE, "0.5")
        s.validations += Validation(1, 3, 20, 3, Validation.TEXT_LENGTH, CondRule.LE, "5")
        s.validations += Validation(1, 4, 20, 4, Validation.LIST, v1 = "=\$F\$1:\$F\$5")
    }

    @Test fun refusesWhatBreaksTheRule() {
        val s = sheet()
        assertNull(s.refusal(1, 0, "yes")); assertNotNull(s.refusal(1, 0, "Perhaps"))
        assertNull(s.refusal(1, 1, "10")); assertNotNull(s.refusal(1, 1, "11")); assertNotNull("not whole", s.refusal(1, 1, "2.5")); assertNotNull(s.refusal(1, 1, "ten"))
        assertNull(s.refusal(1, 2, "0.5")); assertNotNull(s.refusal(1, 2, "0.49"))
        assertNull(s.refusal(1, 3, "hello")); assertNotNull(s.refusal(1, 3, "hello!"))
        assertNull("clearing a cell is allowed", s.refusal(1, 1, "")); assertNull("formulas are not checked", s.refusal(1, 1, "=A1*100"))
        assertNull("outside the range", s.refusal(0, 1, "99"))
        assertEquals("1 to 10 only", s.refusal(2, 1, "0")?.error)
        assertEquals(listOf("Red", "Green", "Blue"), s.choices(s.validationFor(1, 4)!!))
        assertNull(s.refusal(1, 4, "blue")); assertNotNull(s.refusal(1, 4, "Pink"))
    }

    @Test fun movesWithEditsAndUndo() {
        val s = sheet(); val snap = s.snapshot()
        s.insertRow(0); assertEquals(2, s.validations[0].r1)
        s.deleteCol(0); assertEquals(4, s.validations.size); assertEquals(Validation.WHOLE, s.validations[0].kind)
        s.restore(snap); assertEquals(5, s.validations.size); assertEquals(1, s.validations[0].r1)
    }

    @Test fun survivesXlsxAndOds() {
        val s = sheet()
        for (out in listOf("x.xlsx", "x.ods")) {
            val bytes = java.io.ByteArrayOutputStream().also { Formats.writeSheet(Workbook(mutableListOf(s)), out, it) }.toByteArray()
            val back = Formats.readSheet(bytes.inputStream(), out.substringAfter('.')).sheets[0]
            assertEquals(out, s.validations.toList(), back.validations.toList())
        }
    }

    @Test fun whatAPersonTypesBecomesANumberWithItsFormat() {
        val s = Sheet("S")
        listOf("24/12/2026", "5%", "₹1,200.50", "14:30", "plain", "00123", "7").forEachIndexed { r, t -> s.enter(r, 0, t) }
        assertEquals(46380.0, s.value(0, 0)); assertEquals(0.05, s.value(1, 0)); assertEquals(1200.5, s.value(2, 0))
        assertEquals("₹1,200.50", s.shown(2, 0)); assertEquals("5%", s.shown(1, 0))
        assertEquals("5%", s.editable(1, 0)); assertEquals("plain", s.editable(4, 0)); assertEquals(7.0, s.value(6, 0))
        s.setFmt(7, 0, CellFmt(num = CellFmt.TEXT)); s.enter(7, 0, "5%")
        assertEquals("5%", s.value(7, 0))
        // A cell that has a format keeps it.
        s.setFmt(8, 0, CellFmt(num = 1)); s.enter(8, 0, "50%"); assertEquals("0.50", s.shown(8, 0))
    }

    @Test fun rulesWithDatesAndFormulasAreChecked() {
        val s = Sheet("S"); s.set(0, 1, "10")
        s.validations += Validation(0, 0, 0, 0, Validation.DATE, CondRule.GE, "46000")
        s.validations += Validation(1, 0, 5, 0, Validation.FORMULA, v1 = "=A2>B$1")
        s.validations += Validation(6, 0, 6, 0, Validation.WHOLE, CondRule.BETWEEN, "=B1", "20")
        assertNull(s.refusal(0, 0, "24/12/2026")); assertNotNull(s.refusal(0, 0, "24/12/2001")); assertNotNull(s.refusal(0, 0, "soon"))
        assertNull(s.refusal(2, 0, "11")); assertNotNull(s.refusal(2, 0, "9"))
        assertNull(s.refusal(6, 0, "15")); assertNotNull(s.refusal(6, 0, "9"))
        s.set(0, 1, "8"); assertNull(s.refusal(6, 0, "9"))
    }
}
