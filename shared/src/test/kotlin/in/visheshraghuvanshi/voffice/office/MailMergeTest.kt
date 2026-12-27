package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class MailMergeTest {
    private fun letter() = DocModel(listOf(
        Para(PStyle.H1, listOf(Run("Dear "), Run("«First Name»", b = true), Run(","))),
        Para(PStyle.BODY, "Your order «Order» ships to «City». «Unknown» stays."),
        Para().also { it.table = TableData(listOf(listOf("Item", "«Order»"))) },
    )).also { it.header = "For «First Name»" }

    private val csv = "First Name,City,Order\nAsha,Pune,A-1\n,,\nRavi,Delhi,B-2\n"

    @Test fun recordsFromCsv() {
        val (names, recs) = MailMerge.records(Formats.readSheet(ByteArrayInputStream(csv.toByteArray()), "csv").sheets[0])
        assertEquals(listOf("First Name", "City", "Order"), names)
        assertEquals(2, recs.size)
        assertEquals("Ravi", recs[1]["First Name"])
    }

    @Test fun fieldsAndMerge() {
        val m = letter()
        assertEquals(listOf("First Name", "Order", "City", "Unknown"), MailMerge.fields(m))
        val recs = MailMerge.records(Formats.readSheet(ByteArrayInputStream(csv.toByteArray()), "csv").sheets[0]).second
        val out = MailMerge.merge(m, recs)
        // The header has a field, so each letter is a section with a header of its own. A section cannot end in a table, so an empty
        // paragraph follows the table of the first letter.
        assertEquals(7, out.paras.size)
        assertEquals("Dear Asha,", out.paras[0].text)
        assertTrue(out.paras[0].runs.first { it.text == "Asha" }.b)
        assertEquals("Your order A-1 ships to Pune. «Unknown» stays.", out.paras[1].text)
        assertEquals("B-2", out.paras[6].table!!.cells[0][1])
        assertTrue(out.paras[3].sectionBreak && out.paras[3].text.isEmpty())
        assertTrue(out.paras[4].pageBreak)
        assertEquals("Dear Ravi,", out.paras[4].text)
        assertEquals(listOf("For Asha", "For Ravi"), (0..1).map(out::headerOfSection))
        // Without a field in the header, the letters are parted by page breaks alone.
        val plain = MailMerge.merge(letter().also { it.header = "Letter" }, recs)
        assertEquals(6, plain.paras.size)
        assertTrue(plain.paras[3].pageBreak && plain.sections.isEmpty() && plain.header == "Letter")
        assertEquals("For Asha", MailMerge.fillDoc(m, recs[0]).header)
        // The template is unchanged.
        assertEquals("Dear «First Name»,", m.paras[0].text)
    }

    /** Saved as a Word file and as OpenDocument, and read again: each letter still starts a page and has its own header. */
    @Test fun lettersKeepTheirHeadersInFiles() {
        val recs = listOf(mapOf("First Name" to "Asha", "City" to "Pune", "Order" to "A-1"), mapOf("First Name" to "Ravi", "City" to "Delhi", "Order" to "B-2"))
        val out = MailMerge.merge(letter(), recs)
        for ((name, bytes, read) in listOf(
            Triple("merged.docx", RustDoc.writeDocx(out), { b: ByteArray -> RustDoc.readDocx(b) }),
            Triple("merged.odt", RustDoc.writeOdt(out), { b: ByteArray -> RustDoc.readOdt(b) }))) {
            java.io.File("build/$name").also { it.parentFile.mkdirs() }.writeBytes(bytes)
            val back = read(bytes)
            assertEquals(name, listOf("For Asha", "For Ravi"), (0..back.sections.size).map(back::headerOfSection))
            assertEquals(name, "B-2", back.paras.last { it.table != null }.table!!.cells[0][1])
        }
    }

    @Test fun footnotesRenumberPerCopy() {
        val m = DocModel(listOf(Para(PStyle.BODY, "Hi «N»" + Notes.sup(1)))); m.footnotes += "Note for «N»"
        val out = MailMerge.merge(m, listOf(mapOf("N" to "A"), mapOf("N" to "B")))
        assertEquals("Hi B" + Notes.sup(2), out.paras[1].text)
        assertEquals(listOf("Note for A", "Note for B"), out.footnotes.toList())
    }

    @Test fun docxKeepsMergeFields() {
        val out = ByteArrayOutputStream(); Docx.write(letter(), out)
        java.io.File("build/merge.docx").also { it.parentFile.mkdirs() }.writeBytes(out.toByteArray())
        val xml = String(readZip(ByteArrayInputStream(out.toByteArray()))["word/document.xml"]!!)
        assertTrue(xml, "MERGEFIELD &quot;First Name&quot;" in xml)
        val back = Docx.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals("Dear «First Name»,", back.paras[0].text)
        assertEquals(listOf("First Name", "Order", "City", "Unknown"), MailMerge.fields(back))
    }
}
