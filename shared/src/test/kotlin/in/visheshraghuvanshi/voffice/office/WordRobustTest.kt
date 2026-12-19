package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Word files from the world that went wrong in the app (voffice-robustness/word.md): what the shared code does with them. */
class WordRobustTest {
    private val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    private fun zip(vararg parts: Pair<String, String>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z -> for ((n, s) in parts) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() } }
        return bos.toByteArray()
    }

    private fun read(name: String, bytes: ByteArray): DocModel {
        val format = Formats.detect(name) { bytes.inputStream() }
        return Formats.readDoc(bytes.inputStream(), format)
    }

    private fun text(m: DocModel) = m.paras.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }

    /** word.md 2.1, 11.1: a damaged main part shows its text and is marked damaged (the editor then opens it as a copy). */
    @Test fun aDamagedDocxIsMarkedDamaged() {
        val cut = zip("word/document.xml" to "<w:document xmlns:w=\"$w\"><w:body><w:p><w:r><w:t>kept</w:t></w:r></w:p><w:p><w:r><w:t>cut he")
        val m = read("cut.docx", cut)
        assertTrue(m.damaged)
        assertTrue(text(m), text(m).contains("kept"))
        val whole = zip("word/document.xml" to "<w:document xmlns:w=\"$w\"><w:body><w:p><w:r><w:t>whole</w:t></w:r></w:p></w:body></w:document>")
        assertEquals(false, read("whole.docx", whole).damaged)
        // The flag goes back to the core with the document (a save of a damaged copy).
        assertEquals(true, RustDoc.data(m).damaged)
    }

    /** word.md 1.16: Word 2003 XML and Word 2007 flat XML, named .xml or .doc, opened as raw XML text. */
    @Test fun wordXmlFilesOpenAsDocuments() {
        val w2003 = "<?xml version=\"1.0\"?><?mso-application progid=\"Word.Document\"?><w:wordDocument xmlns:w=\"http://schemas.microsoft.com/office/word/2003/wordml\"><w:body><w:p><w:r><w:t>word 2003</w:t></w:r></w:p></w:body></w:wordDocument>"
        for (name in listOf("old.xml", "old.doc")) {
            assertEquals(name, "docx", Formats.detect(name) { w2003.toByteArray().inputStream() })
            assertEquals("word 2003", text(read(name, w2003.toByteArray())))
        }
        val flat = "<?xml version=\"1.0\"?><?mso-application progid=\"Word.Document\"?><pkg:package xmlns:pkg=\"http://schemas.microsoft.com/office/2006/xmlPackage\"><pkg:part pkg:name=\"/word/document.xml\"><pkg:xmlData><w:document xmlns:w=\"$w\"><w:body><w:p><w:r><w:t>flat package</w:t></w:r></w:p></w:body></w:document></pkg:xmlData></pkg:part></pkg:package>"
        assertEquals("flat package", text(read("flat.xml", flat.toByteArray())))
    }

    /** word.md 11.2: cells in rows over 32,767 lost their formats and merges on the way to the core (the row came back negative). */
    @Test fun rowsOver32767KeepTheirCellFormats() {
        val t = TableData(List(40_001) { listOf("r$it", "") })
        t.rich[TableData.richKey(40_000, 0)] = listOf(Para(PStyle.BODY, listOf(Run("r40000", b = true))))
        t.spans[TableData.richKey(40_000, 0)] = 1 to 2
        val m = DocModel(listOf(Para().also { it.table = t }))
        val d = RustDoc.data(m)
        val nt = d.paras[0].table!!
        assertEquals(40_000u, nt.rich.single().row)
        assertEquals(40_000u, nt.spans.single().row)
    }
}
