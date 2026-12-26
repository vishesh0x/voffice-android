package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What the editors do not show stays in a file through an edit and a save, and the rest of a workbook follows its cells. */
class FileStaysWholeTest {
    private fun zip(vararg parts: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z -> parts.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }.toByteArray()

    private fun part(b: ByteArray, name: String): String? = ZipInputStream(ByteArrayInputStream(b)).use { z ->
        generateSequence { z.nextEntry }.firstOrNull { it.name == name }?.let { String(z.readBytes()) }
    }

    private val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private val main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private val pkg = "http://schemas.openxmlformats.org/package/2006"

    private fun book() = zip(
        "[Content_Types].xml" to "$head<Types xmlns=\"$pkg/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/><Override PartName=\"/xl/tables/table1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.table+xml\"/></Types>",
        "_rels/.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>",
        "xl/workbook.xml" to "$head<workbook xmlns=\"$main\" xmlns:r=\"$rel\"><bookViews><workbookView activeTab=\"1\"/></bookViews><sheets><sheet name=\"Data\" sheetId=\"1\" r:id=\"rId1\"/><sheet name=\"Sum\" sheetId=\"2\" r:id=\"rId2\"/></sheets><definedNames><definedName name=\"Prices\">Data!\$B\$2:\$B\$4</definedName></definedNames></workbook>",
        "xl/_rels/workbook.xml.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet2.xml\"/><Relationship Id=\"rId3\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>",
        "xl/styles.xml" to "$head<styleSheet xmlns=\"$main\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Georgia\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFFFFF00\"/></patternFill></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"3\"><xf/><xf fontId=\"1\" applyFont=\"1\"/><xf fillId=\"2\" applyFill=\"1\"/></cellXfs></styleSheet>",
        "xl/worksheets/sheet1.xml" to "$head<worksheet xmlns=\"$main\" xmlns:r=\"$rel\"><cols><col min=\"4\" max=\"4\" width=\"9\" style=\"2\" customWidth=\"1\"/></cols><sheetData>" +
            "<row r=\"1\"><c r=\"A1\" s=\"1\" t=\"inlineStr\"><is><t>Item</t></is></c><c r=\"B1\" t=\"inlineStr\"><is><t>Price</t></is></c></row>" +
            "<row r=\"2\"><c r=\"A2\" t=\"inlineStr\"><is><t>Pen</t></is></c><c r=\"B2\"><v>2</v></c></row>" +
            "<row r=\"3\"><c r=\"A3\" t=\"inlineStr\"><is><t>Ink</t></is></c><c r=\"B3\"><v>3</v></c></row>" +
            "<row r=\"4\"><c r=\"A4\" t=\"inlineStr\"><is><t>Pad</t></is></c><c r=\"B4\"><v>4</v></c></row></sheetData>" +
            "<pageMargins left=\"0.3\" right=\"0.3\" top=\"1.25\" bottom=\"0.5\" header=\"0.3\" footer=\"0.3\"/><pageSetup orientation=\"landscape\"/><tableParts count=\"1\"><tablePart r:id=\"rId1\"/></tableParts></worksheet>",
        "xl/worksheets/_rels/sheet1.xml.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/table\" Target=\"../tables/table1.xml\"/></Relationships>",
        "xl/tables/table1.xml" to "$head<table xmlns=\"$main\" id=\"1\" name=\"Goods\" displayName=\"Goods\" ref=\"A1:B4\"><autoFilter ref=\"A1:B4\"/><tableColumns count=\"2\"><tableColumn id=\"1\" name=\"Item\"/><tableColumn id=\"2\" name=\"Price\"/></tableColumns></table>",
        "xl/worksheets/sheet2.xml" to "$head<worksheet xmlns=\"$main\"><sheetData><row r=\"1\"><c r=\"A1\"><f>Data!B4*2</f><v>8</v></c><c r=\"B1\"><f>SUM(Goods[Price])</f><v>9</v></c><c r=\"C1\"><f>SUM(Prices)</f><v>9</v></c></row></sheetData></worksheet>",
    )

    @Test
    fun aWorkbookKeepsWhatTheGridDoesNotShow() {
        val wb = RustCore.readXlsx(book())
        val (data, sum) = wb.sheets
        assertEquals("the tab of the file", 1, wb.active)
        assertEquals("a formula with an Excel Table", 9.0, sum.value(0, 1))
        assertEquals("the format of a whole column", 0xFFFFFF00.toInt(), data.fmtOf(20, 3).fill)
        data.set(1, 1, "10")
        assertEquals(17.0, sum.value(0, 1))
        val out = RustCore.writeXlsx(wb)
        val xml = part(out, "xl/worksheets/sheet1.xml")!!
        assertTrue(xml, "top=\"1.25\"" in xml && "landscape" in xml && "tablePart " in xml)
        assertTrue(ZipInputStream(ByteArrayInputStream(out)).use { z -> generateSequence { z.nextEntry }.any { it.name.startsWith("xl/tables/") } })
        assertTrue("the font of the cell", "Georgia" in part(out, "xl/styles.xml")!!)
        val again = RustCore.readXlsx(out)
        assertEquals(0xFFFFFF00.toInt(), again.sheets[0].fmtOf(20, 3).fill)
        assertEquals(1, again.active)
        // A cell in the coloured column can lose the colour.
        data.setFmt(2, 3, CellFmt())
        assertEquals(0, RustCore.readXlsx(RustCore.writeXlsx(wb)).sheets[0].fmtOf(2, 3).fill)
    }

    @Test
    fun aNewRowMovesTheWholeWorkbookAndUndoTakesItBack() {
        val wb = RustCore.readXlsx(book())
        val (data, sum) = wb.sheets
        val before = data.snapshot()
        data.insertRow(1)
        assertEquals("=Data!B5*2", sum.raw(0, 0))
        assertEquals("Data!\$B\$3:\$B\$5", wb.names["Prices"])
        assertEquals(listOf(8.0, 9.0, 9.0), (0..2).map { sum.value(0, it) })
        assertTrue("A1:B5" in part(RustCore.writeXlsx(wb), "xl/tables/table1.xml")!!)
        val after = data.snapshot()
        data.restore(before)
        assertEquals("=Data!B4*2", sum.raw(0, 0))
        assertEquals("Data!\$B\$2:\$B\$4", wb.names["Prices"])
        assertEquals(listOf(8.0, 9.0, 9.0), (0..2).map { sum.value(0, it) })
        assertTrue("A1:B4" in part(RustCore.writeXlsx(wb), "xl/tables/table1.xml")!!)
        data.restore(after)
        assertEquals("=Data!B5*2", sum.raw(0, 0))
        assertEquals(listOf(8.0, 9.0, 9.0), (0..2).map { sum.value(0, it) })
    }

    @Test
    fun anUndoOfANewRowTakesTheChartsBack() {
        val s = Sheet("A").also { it.set(3, 0, "1"); it.set(4, 0, "2") }
        val wb = Workbook(mutableListOf(s, Sheet("B")))
        s.charts += ChartSpec(0, 3, 0, 4, 0, false, "C"); s.colWidths[1] = 20f
        val before = s.snapshot()
        s.insertRow(0); s.insertCol(0)
        assertEquals(4, s.charts[0].r1); assertEquals(20f, s.colWidths[2])
        s.restore(before)
        assertEquals(3, s.charts[0].r1); assertEquals(mapOf(1 to 20f), s.colWidths.toMap())
        assertEquals(2, wb.sheets.size)
    }

    @Test
    fun aRenamedSheetKeepsItsNamesAndCopies() {
        val wb = RustCore.readXlsx(book())
        wb.renameSheet(wb.sheets[0], "Shop list")
        assertEquals("'Shop list'!\$B\$2:\$B\$4", wb.names["Prices"])
        assertEquals(listOf(8.0, 9.0, 9.0), (0..2).map { wb.sheets[1].value(0, it) })
        wb.duplicateSheet(0)
        val out = RustCore.writeXlsx(wb)
        val back = RustCore.readXlsx(out)
        assertEquals(listOf("Shop list", "Shop list (2)", "Sum"), back.sheets.map { it.name })
        assertTrue("landscape" in part(out, "xl/worksheets/sheet2.xml")!!)
        assertEquals(9.0, back.sheets[2].value(0, 1))
    }

    private val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    private fun letter() = zip(
        "[Content_Types].xml" to "$head<Types xmlns=\"$pkg/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
        "_rels/.rels" to "$head<Relationships xmlns=\"$pkg/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
        "word/document.xml" to "$head<w:document xmlns:w=\"$w\"><w:body>" +
            "<w:p><w:pPr><w:tabs><w:tab w:val=\"right\" w:pos=\"9000\"/></w:tabs></w:pPr><w:r><w:t>Date </w:t></w:r><w:fldSimple w:instr=\" DATE \\@ &quot;d MMMM&quot; \"><w:r><w:t>1 May</w:t></w:r></w:fldSimple></w:p>" +
            "<w:p><w:r><w:t>Hello there</w:t></w:r></w:p>" +
            "<w:sdt><w:sdtPr><w:alias w:val=\"Client\"/><w:tag w:val=\"client\"/><w:text/></w:sdtPr><w:sdtContent><w:p><w:r><w:t>Acme</w:t></w:r></w:p></w:sdtContent></w:sdt>" +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr></w:body></w:document>",
    )

    @Test
    fun aDocumentKeepsWhatTheEditorDoesNotShow() {
        val m = RustDoc.readDocx(letter())
        m.paras[0].setText(m.paras[0].text + ", Pune")
        m.paras[1].setText("Hello all")
        m.restore(m.snapshot())   // an undo makes new paragraphs from the same state
        val xml = part(RustDoc.writeDocx(m), "word/document.xml")!!
        assertTrue(xml, "9000" in xml && "DATE" in xml && "Pune" in xml && "Hello all" in xml && "client" in xml)
        assertFalse(xml, "Hello there" in xml)
        assertTrue("DATE" in part(RustDoc.writeDocx(m.accepted()), "word/document.xml")!!)
    }

    @Test
    fun hiddenTextDoesNotGoIntoPlainText() {
        val m = DocModel(listOf(Para(PStyle.BODY, listOf(Run("Price"), Run(" secret", hidden = true))), Para(PStyle.BODY, listOf(Run("gone", hidden = true))).also { it.hidden = true }, Para(PStyle.BODY, "end")))
        assertEquals("Price\nend", Docx.toPlain(m).trim())
        assertFalse("secret" in Docx.toMarkdown(m) || "gone" in Docx.toMarkdown(m))
    }

    @Test
    fun aCsvFileKeepsItsForm() {
        val text = "Name;Price\r\nPen;1,50\r\n00123;2,75\r\n"
        val wb = Formats.readSheet(ByteArrayInputStream(byteArrayOf(-17, -69, -65) + text.toByteArray()), "csv")
        assertEquals("a number", 1.5, wb.sheets[0].value(1, 1))
        assertEquals("text stays text", "00123", wb.sheets[0].shown(2, 0))
        val out = ByteArrayOutputStream().also { Formats.writeSheet(wb, "prices.csv", it) }.toByteArray()
        assertEquals("\uFEFF" + text, String(out))
        val tabs = Formats.readSheet(ByteArrayInputStream("a\tb\n1\t2\n".toByteArray()), "csv")
        assertEquals("a\tb\n1\t2\n", String(ByteArrayOutputStream().also { Formats.writeSheet(tabs, "t.tsv", it) }.toByteArray()))
    }

    @Test
    fun oldFilesOpenAsTheirModernKind() {
        val slk = "ID;PWXL;N;E\nC;Y1;X1;K\"Pen\"\nC;Y1;X2;K12.5\nE\n".toByteArray()
        val f = Formats.detect("list.slk") { ByteArrayInputStream(slk) }
        val s = Formats.readSheet(ByteArrayInputStream(slk), f).sheets[0]
        assertEquals("Pen", s.shown(0, 0)); assertEquals(12.5, s.value(0, 1))
        val html = "<html><body><table><tr><td>A</td><td>5</td></tr></table></body></html>".toByteArray()
        val g = Formats.detect("report.xls") { ByteArrayInputStream(html) }
        assertEquals("xls", g)
        assertEquals(5.0, Formats.readSheet(ByteArrayInputStream(html), g).sheets[0].value(0, 1))
        assertNull(documents.core.modernPackage(html))
    }
}
