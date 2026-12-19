package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Sheet files as other programs write them, opened through the app's own path (Formats.readSheet, the Kotlin sheet model and the
 * engine). The full list of cases is tested in voffice-core (tests/sheet_robustness.rs); these check that the results reach the app.
 */
class SheetFilesFromOtherProgramsTest {
    private fun xlsx(sheetData: String, extra: Map<String, String> = emptyMap()): ByteArray {
        val parts = linkedMapOf(
            "_rels/.rels" to """<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="S" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/worksheets/sheet1.xml" to """<?xml version="1.0"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$sheetData</sheetData></worksheet>""",
        )
        parts.putAll(extra)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> for ((n, t) in parts) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        return out.toByteArray()
    }

    private fun open(bytes: ByteArray, ext: String = "xlsx") = Formats.readSheet(ByteArrayInputStream(bytes), ext)

    @Test fun textThatLooksLikeANumberStaysText() {
        val sst = """<?xml version="1.0"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>00123</t></si><si><t>TRUE</t></si></sst>"""
        val s = open(xlsx("""<row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1"><f>LEN(A1)</f></c></row>""", mapOf("xl/sharedStrings.xml" to sst))).sheets[0]
        assertEquals("00123", s.display(0, 0))
        assertEquals("00123", s.value(0, 0))
        assertEquals("TRUE", s.value(0, 1))
        assertEquals("5", s.display(0, 2))
        // Saved again and read back, it is still the same text. (A CSV file has no types: there 00123 is a number, as in Excel.)
        for (ext in listOf("xlsx", "ods")) {
            val o = ByteArrayOutputStream(); Formats.writeSheet(Workbook(mutableListOf(s)), "x.$ext", o)
            assertEquals(ext, "00123", open(o.toByteArray(), ext).sheets[0].value(0, 0))
        }
    }

    @Test fun formulaLinkedToAnotherFileShowsItsSavedValue() {
        val wb = open(xlsx("""<row r="1"><c r="A1"><f>[1]Prices!B2*2</f><v>84</v></c><c r="B1"><f>A1+1</f></c></row>"""))
        val s = wb.sheets[0]
        assertEquals("84", s.display(0, 0))
        assertEquals("85", s.display(0, 1))
        // Saved as .xlsx, the value goes with it.
        val o = ByteArrayOutputStream(); Formats.writeSheet(wb, "x.xlsx", o)
        assertEquals("84", open(o.toByteArray()).sheets[0].display(0, 0))
        // A row inserted above moves the saved value with its cell.
        s.insertRow(0)
        assertEquals("84", s.display(1, 0))
        // A new formula in the cell drops the saved value.
        s.set(1, 0, "=[1]Prices!B3")
        assertEquals(true, s.value(1, 0) is SheetErr)
    }

    @Test fun csvWithAQuoteInsideAFieldKeepsItsRows() {
        val s = open("size,item\n5\" pipe,copper\n12\",steel\n".toByteArray(), "csv").sheets[0]
        assertEquals(3, s.rows)
        assertEquals("5\" pipe", s.raw(1, 0))
        assertEquals("steel", s.raw(2, 1))
    }
}
