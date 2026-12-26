package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Conditional formats: which cells they pick, how they move with edits, undo, and that they survive .xlsx and .ods. */
class CondFormatTest {
    private val red = 0xFFFFC7CE.toInt(); private val green = 0xFFC6EFCE.toInt()

    private fun sheet() = Sheet("S").also { s ->
        listOf("120", "40", "=A1+A2", "", "Late fee", "yes", "abc").forEachIndexed { r, v -> s.set(r, 0, v) }
    }

    @Test fun picksTheRightCells() {
        val s = sheet()
        s.cond += CondRule(0, 0, 9, 0, CondRule.GT, "100", fill = red)
        s.cond += CondRule(0, 0, 9, 0, CondRule.BETWEEN, "50", "30", fill = green)   // bounds in either order
        assertEquals(red, s.condLook(0, 0)?.fill?.toInt())
        assertEquals(green, s.condLook(1, 0)?.fill?.toInt())
        assertEquals("formula results count", red, s.condLook(2, 0)?.fill?.toInt())
        assertNull("empty cells only meet the blank rules", s.condLook(3, 0))
        assertNull("text is not greater than a number", s.condLook(4, 0))
        assertNull("outside the range", s.condLook(0, 1))
        val t = sheet()
        t.cond += CondRule(0, 0, 9, 0, CondRule.CONTAINS, "LATE", bold = true)
        t.cond += CondRule(0, 0, 9, 0, CondRule.EQ, "Yes", color = red)
        t.cond += CondRule(0, 0, 9, 0, CondRule.BLANK, fill = green)
        assertEquals(true, t.condLook(4, 0)?.bold); assertEquals(red, t.condLook(5, 0)?.color?.toInt()); assertEquals(green, t.condLook(3, 0)?.fill?.toInt())
        assertEquals("an expression operand never matches here", false, CondRule.meets(CondRule.GT, "=B1", "", 5.0, "5"))
    }

    @Test fun formulasBarsAndIconsComeFromTheCore() {
        val s = sheet(); val other = Sheet("Limits").also { it.set(0, 0, "100") }
        val wb = Workbook(mutableListOf(s, other))
        s.cond += CondRule(0, 0, 3, 0, 0, "=\$A1>Limits!\$A\$1", fill = red, kind = CondRule.KIND_FORMULA)
        s.cond += CondRule(0, 0, 2, 0, 0, fill = green, kind = CondRule.KIND_DATA_BAR)
        s.cond += CondRule(0, 0, 2, 0, 1, kind = CondRule.KIND_ICON_SET)
        assertEquals(listOf(red, 0, red), (0..2).map { s.condLook(it, 0)?.fill?.toInt() })
        assertEquals(1f, s.condLook(2, 0)!!.barTo); assertEquals(2, s.condLook(2, 0)!!.icon); assertEquals(0, s.condLook(1, 0)!!.icon)
        other.set(0, 0, "130")
        assertEquals("a change on another sheet", listOf(0, 0, red), (0..2).map { s.condLook(it, 0)?.fill?.toInt() })
        s.cond.removeAt(0)
        assertEquals(0, s.condLook(2, 0)?.fill?.toInt())
        assertEquals(2, wb.sheets.size)
    }

    @Test fun movesWithRowsColumnsAndUndo() {
        val s = sheet(); s.cond += CondRule(1, 0, 4, 2, CondRule.NOT_BLANK, fill = red)
        val snap = s.snapshot()
        s.insertRow(0); assertEquals(2 to 5, s.cond[0].r1 to s.cond[0].r2)
        s.deleteCol(1); assertEquals(0 to 1, s.cond[0].c1 to s.cond[0].c2)
        s.cond.clear(); s.restore(snap); assertEquals(1, s.cond.size); assertEquals(1, s.cond[0].r1)
        for (r in 1..4) s.deleteRow(1)
        assertEquals("a rule whose rows are all deleted goes", 0, s.cond.size)
    }

    @Test fun survivesXlsxAndOds() {
        val s = sheet()
        s.cond += CondRule(0, 0, 6, 0, CondRule.GT, "100", fill = red, color = 0xFF9C0006.toInt(), bold = true)
        s.cond += CondRule(0, 0, 6, 0, CondRule.EQ, "He said \"no\"", fill = green)
        s.cond += CondRule(4, 0, 4, 3, CondRule.CONTAINS, "fee")
        for (out in listOf("x.xlsx", "x.ods")) {
            val bytes = java.io.ByteArrayOutputStream().also { Formats.writeSheet(Workbook(mutableListOf(s)), out, it) }.toByteArray()
            val back = Formats.readSheet(bytes.inputStream(), out.substringAfter('.')).sheets[0]
            assertEquals(out, s.cond.toList(), back.cond.toList())
            assertEquals(out, red, back.condLook(0, 0)?.fill?.toInt())
        }
    }
}
