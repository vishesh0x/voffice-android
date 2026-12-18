package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Virek kit's invoice title ("INVOICE", 20 pt) showed at the normal size. Cell font sizes now come through. */
class SheetFontSizeTest {
    @Test fun sizesSurviveXlsxAndOds() {
        val s = Sheet("S")
        s.set(0, 0, "INVOICE"); s.setFmt(0, 0, CellFmt(bold = true, size = 40))
        s.set(1, 0, "Plain")
        val wb = Workbook(mutableListOf(s))
        for (back in listOf(RustCore.readXlsx(RustCore.writeXlsx(wb)), RustCore.readOds(RustCore.writeOds(wb)))) {
            assertEquals(40, back.sheets[0].fmtOf(0, 0).size)
            assertEquals(0, back.sheets[0].fmtOf(1, 0).size)
        }
    }

    @Test fun scaleAgainstElevenPoints() {
        assertEquals(1f, CellFmt().sizeScale)
        assertEquals(40 / 22f, CellFmt(size = 40).sizeScale)
    }
}
