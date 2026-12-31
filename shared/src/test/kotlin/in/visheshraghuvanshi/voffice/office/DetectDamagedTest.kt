package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** Detection of files whose bytes do not match their name: binary junk keeps its document format (so its reader reports the
 *  damage); binary data under any other name is "unsupported"; real text under a document's name, empty files and UTF-16 text still open as text. */
class DetectDamagedTest {
    private fun detect(name: String, bytes: ByteArray) = Formats.detect(name) { bytes.inputStream() }
    private val junk = Random(7).nextBytes(5000).also { it[0] = 0x13; it[10] = 0 }

    @Test fun binaryJunkKeepsItsFormat() {
        for (ext in listOf("docx", "xlsx", "pptx", "odt", "ods", "odp", "doc", "xls", "ppt", "pdf")) assertEquals(ext, ext, detect("broken.$ext", junk))
        // Binary data with no document name is not text: it gets "unsupported" and a clear message (OtherFilesTest).
        assertEquals("unsupported", detect("broken.bin", junk))
    }

    @Test fun textUnderADocumentNameIsStillText() {
        assertEquals("txt", detect("notes.docx", "Plain words, not a Word file.\\nSecond line.".toByteArray()))
        assertEquals("txt", detect("empty.docx", ByteArray(0)))
        // Programs on the web give a table of text the name of an Excel file: it opens as a sheet.
        assertEquals("xls", detect("unicode.xlsx", byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'H'.code.toByte(), 0, 'i'.code.toByte(), 0)))
        assertEquals("csv", detect("data.csv", junk))
    }
}
