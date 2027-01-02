package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import `in`.visheshraghuvanshi.voffice.ui.newDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Fields of a Word file: "Update fields" makes the numbers, pages and dates new, and a date is that of today when the file opens. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class WordFieldsTest : MacroTestBase() {
    private fun field(instr: String, old: String) = "<w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\"> ${instr.replace("\"", "&quot;")} </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>$old</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r>"
    private fun file(vararg paras: String): File {
        val w = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun part(n: String, t: String) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            part("[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>")
            part("_rels/.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"r1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
            part("word/document.xml", "<w:document $w><w:body>${paras.joinToString("") { "<w:p>$it</w:p>" }}<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr></w:body></w:document>")
        }
        return File.createTempFile("fields", ".docx").also { it.writeBytes(out.toByteArray()); it.deleteOnExit() }
    }
    private fun t(s: String) = "<w:r><w:t xml:space=\"preserve\">$s</w:t></w:r>"
    private fun read(f: File): DocModel = f.inputStream().use { Formats.readDoc(it, "docx") }
    private fun texts(f: File) = read(f).paras.map { it.text }
    private fun show(f: File) { shot("word-fields") { WordScreen(Uri.fromFile(f), {}, {}) }; rule.mainClock.autoAdvance = false; until { shown().any { it.named("More actions") } } }

    @Test fun updateFieldsIsOneStepForUndo() {
        val f = file(t("Figure ") + field("SEQ Figure", "4"), t("Figure ") + field("SEQ Figure", "9"), t("Page ") + field("PAGE", "8") + t(" of ") + field("NUMPAGES", "8"), field("FILENAME", "old.docx"))
        show(f); until { has("Figure 4") }
        tap("More actions"); tap("Update fields")
        until { has("Figure 1") && has("Figure 2") && has("Page 1 of 1") && has(f.name) }
        until { has("5 fields are new") }
        tap("Save"); until { texts(f) == listOf("Figure 1", "Figure 2", "Page 1 of 1", f.name) }
        tap("More actions"); tap("Update fields"); until { has("All fields are up to date") }
        tap("Undo"); until { has("Figure 4") && has("Page 8 of 8") }
    }

    @Test fun aFileWithoutFieldsSaysSo() {
        show(file(t("Only text"))); until { has("Only text") }
        tap("More actions"); tap("Update fields"); until { has("This document has no fields") }
    }

    @Test fun aDateIsThatOfTodayWhenTheFileOpens() {
        val m = read(file(t("On ") + field("DATE \\@ \"d MMMM yyyy\"", "1 May 2001") + t(" ") + field("SEQ a", "7")))
        val now = LocalDateTime.of(2027, 1, 2, 15, 4)
        assertEquals("On 2 January 2027 7", newDates(m, "a.docx", now, Locale.US).paras[0].text)
        val de = read(file(field("DATE \\@ \"ddd, d. MMM yyyy\"", "Di, 1. Mai 2001")))
        assertEquals("Sa, 2. Jan 2027", newDates(de, "a.docx", now, Locale.GERMANY).paras[0].text.replace("Jan.", "Jan").replace("Sa.", "Sa"))
        val none = read(file(t("x") + field("SEQ a", "7")))
        assertTrue("no dates: the same document", newDates(none, "a.docx", now, Locale.US) === none)
        val f = file(t("It is ") + field("DATE \\@ \"yyyy\"", "1999"))
        show(f); until { has("It is ${LocalDateTime.now().year}") }
    }
}
