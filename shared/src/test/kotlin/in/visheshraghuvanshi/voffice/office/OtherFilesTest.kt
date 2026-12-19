package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The "other" files (text, Markdown, HTML, pictures, and files Voffice cannot open) through the real Kotlin entry points:
 * [Formats.detect] with its stream probes and [Formats.readDoc]. The cases are in voffice-robustness/other.md.
 */
class OtherFilesTest {
    private fun detect(name: String, bytes: ByteArray) = Formats.detect(name) { bytes.inputStream() }
    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { z -> for ((n, t) in entries) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        return out.toByteArray()
    }

    // P10: detect reads 16 head bytes, so WebP and HEIF/AVIF pictures are told apart from WAV, AVI and MP4.
    @Test fun picturesAndMediaAreToldApart() {
        assertEquals("image", detect("photo", "RIFF\u0024\u0000\u0000\u0000WEBPVP8 ....".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("image", detect("photo", byteArrayOf(0, 0, 0, 0x18) + "ftypheic\u0000\u0000\u0000\u0000".toByteArray()))
        assertEquals("unsupported", detect("song.wav", "RIFF\u0024\u0000\u0000\u0000WAVEfmt ....".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("unsupported", detect("clip.mp4", byteArrayOf(0, 0, 0, 0x18) + "ftypmp42\u0000\u0000\u0000\u0000".toByteArray()))
    }

    // C1, C2: an EPUB, a plain zip and binary data with no known name are "unsupported", and reading one says so clearly.
    @Test fun filesVofficeCannotOpenSaySo() {
        val epub = zip("mimetype" to "application/epub+zip", "META-INF/container.xml" to "<container/>")
        assertEquals("epub", detect("book.epub", epub))
        assertEquals("unsupported", detect("files.zip", zip("a.txt" to "hello")))
        assertEquals("docx", detect("report.docx", zip("[Content_Types].xml" to "wordprocessingml")))
        val apk = zip("AndroidManifest.xml" to "x", "classes.dex" to "x")
        assertEquals("unsupported", detect("app.apk", apk))
        val e = assertThrows(Formats.UnsupportedFormatException::class.java) { Formats.readDoc(apk.inputStream(), "unsupported") }
        assertTrue(e is java.io.IOException)
        assertThrows(Formats.UnsupportedFormatException::class.java) { Formats.readSheet(apk.inputStream(), "unsupported") }
    }

    // T3, T9: BOM-less UTF-16 and old Mac line ends open as real lines of text in the editor model.
    @Test fun textOpensLineByLine() {
        val u16 = "Hello, café\r\nSecond line".toByteArray(Charsets.UTF_16LE)
        assertEquals("txt", detect("export", u16))
        val m = Formats.readDoc(u16.inputStream(), "txt")
        assertEquals(listOf("Hello, café", "Second line"), m.paras.map { it.text })
        val cr = Formats.readDoc("a\rb\rc".toByteArray().inputStream(), "txt")
        assertEquals(listOf("a", "b", "c"), cr.paras.map { it.text })
    }

    // H7: HTML is read by the HTML reader (the app sends "html" to the document editor).
    @Test fun htmlOpensAsADocument() {
        val html = "<!DOCTYPE html><html><head><script>alert(1)</script></head><body><h1>Title</h1><p>Text <b>bold</b></p></body></html>"
        assertEquals("html", detect("page", html.toByteArray()))
        val m = Formats.readDoc(html.toByteArray().inputStream(), "html")
        assertTrue(m.paras.map { it.text }.containsAll(listOf("Title", "Text bold")))
        assertTrue(m.paras.none { it.text.contains("alert") })
    }

    // T17: Save keeps a text file's encoding, byte-order mark and line ends (it used to write UTF-8 with LF always).
    @Test fun saveKeepsTheTextForm() {
        val files = listOf(
            "Windows lines\r\nsecond\r\n".toByteArray(),
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Unicode text\r\nzwei\r\n".toByteArray(Charsets.UTF_16LE),
            "Old café\r\n".toByteArray(charset("windows-1252")),
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "# Notes\n\nText\n".toByteArray(),
        )
        for ((i, bytes) in files.withIndex()) {
            val name = if (i == 3) "notes.md" else "file.txt"
            val m = Formats.readDoc(bytes.inputStream(), Formats.detect(name) { bytes.inputStream() })
            val out = java.io.ByteArrayOutputStream().also { Formats.writeDoc(m, name, it) }.toByteArray()
            assertEquals(String(bytes, Charsets.ISO_8859_1), String(out, Charsets.ISO_8859_1))
        }
        // A new document is written as UTF-8 with LF.
        val fresh = java.io.ByteArrayOutputStream().also { Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, "a"), Para(PStyle.BODY, "b"))), "new.txt", it) }
        assertEquals("a\nb", fresh.toString(Charsets.UTF_8.name()))
    }

    // M9: a Markdown list that starts at 3 shows 3 in the editor and is saved with 3; table alignment is saved.
    @Test fun markdownKeepsListStartAndTableAlignment() {
        val md = "3. three\n4. four\n\n| a | b |\n|:--|--:|\n| 1 | 2 |\n"
        val m = Formats.readDoc(md.toByteArray().inputStream(), "md")
        assertEquals(listOf(3, 4), DocLists.numbers(m.paras).filter { it > 0 })
        val snapBack = DocModel(m.snapshot().map { it.toPara() })
        assertEquals(3, snapBack.paras[0].start)
        val out = java.io.ByteArrayOutputStream().also { Formats.writeDoc(m, "x.md", it) }.toString(Charsets.UTF_8.name())
        assertTrue(out, out.contains("3. three\n4. four"))
        assertTrue(out, out.contains("| :--- | ---: |"))
    }

    // T6, H6: text and HTML in old code pages open with the right letters, and text is saved back in its code page.
    @Test fun legacyCodePagesOpenAndSave() {
        val ru = "Привет, мир! Это русский текст.\r\nВторая строка.\r\n".toByteArray(charset("windows-1251"))
        val m = Formats.readDoc(ru.inputStream(), Formats.detect("old.txt") { ru.inputStream() })
        assertEquals("Привет, мир! Это русский текст.", m.paras[0].text)
        val out = java.io.ByteArrayOutputStream().also { Formats.writeDoc(m, "old.txt", it) }.toByteArray()
        assertTrue(out.contentEquals(ru))
        val jp = "<html><head><meta charset=\"Shift_JIS\"></head><body><p>こんにちは、世界</p></body></html>".toByteArray(charset("Shift_JIS"))
        val h = Formats.readDoc(jp.inputStream(), "html")
        assertTrue(h.paras.any { it.text == "こんにちは、世界" })
    }

    // C2: an EPUB book opens as a document, chapter by chapter; a book with DRM says so.
    @Test fun epubBooksOpen() {
        val opf = "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\"><metadata/><manifest>" +
            "<item id=\"a\" href=\"a.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"b\" href=\"b.xhtml\" media-type=\"application/xhtml+xml\"/>" +
            "</manifest><spine><itemref idref=\"b\"/><itemref idref=\"a\"/></spine></package>"
        val book = zip("mimetype" to "application/epub+zip",
            "META-INF/container.xml" to "<container><rootfiles><rootfile full-path=\"p.opf\"/></rootfiles></container>",
            "p.opf" to opf, "a.xhtml" to "<html><body><p>Second</p></body></html>", "b.xhtml" to "<html><body><h1>First</h1></body></html>")
        assertEquals("epub", detect("story.epub", book))
        val m = Formats.readDoc(book.inputStream(), "epub")
        assertEquals(listOf("First", "Second"), m.paras.map { it.text }.filter { it.isNotBlank() })
        assertTrue(Formats.opensAsCopy("story.epub", "epub"))
        val drm = zip("mimetype" to "application/epub+zip", "META-INF/rights.xml" to "<rights/>", "META-INF/encryption.xml" to "<encryption/>", "p.opf" to opf)
        val e = assertThrows(java.io.IOException::class.java) { Formats.readDoc(drm.inputStream(), "epub") }
        assertTrue(e.message!!, e.message!!.contains("DRM"))
    }
}
