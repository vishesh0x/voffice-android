package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Virek invoices have a logo over cell B2; Sheets dropped it. A sheet picture now comes through a read, a duplicate and a save. */
class SheetPictureTest {
    private val logo = SheetPicture(1, 1, 0, 0, 1_676_400, 257_175, byteArrayOf(-119, 80, 78, 71, 1, 2, 3), "png")

    @Test fun pictureSurvivesASave() {
        val s = Sheet("Invoice")
        s.set(0, 0, "x")
        s.pictures += logo
        val back = RustCore.readXlsx(RustCore.writeXlsx(Workbook(mutableListOf(s))))
        assertEquals(listOf(logo), back.sheets[0].pictures.toList())
    }

    @Test fun duplicateKeepsThePicture() {
        val s = Sheet("Invoice")
        s.pictures += logo
        val wb = Workbook(mutableListOf(s)).also { s.book = it }
        val copy = wb.duplicateSheet(0)!!
        assertEquals(listOf(logo), copy.pictures.toList())
    }
}
