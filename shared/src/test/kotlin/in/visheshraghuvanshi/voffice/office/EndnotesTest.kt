package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Endnotes: their own marks (ⁱ, ⁱⁱ...) and list, apart from footnotes, through the model, .docx, .odt, .rtf, Markdown and plain text. */
class EndnotesTest {
    private fun sample() = DocModel(listOf(Para(PStyle.BODY, listOf(Run("Foot"), Run(Notes.sup(1)), Run(" end"), Run(Notes.endSup(1)), Run(" and"), Run(Notes.endSup(2)), Run(".")))))
        .also { it.footnotes += "A footnote."; it.endnotes += listOf("First endnote.", "Second endnote.") }

    @Test fun marks() {
        assertEquals("ⁱ", Notes.endSup(1)); assertEquals("ⁱᵛ", Notes.endSup(4))
        val m = sample()
        assertEquals("ⁱⁱⁱ", m.addEndnote("Third"))
        m.removeEndnote(1)
        assertEquals("Foot¹ end and" + Notes.endSup(1) + ".", m.paras[0].text)
        assertEquals(listOf("Second endnote.", "Third"), m.endnotes.toList())
        assertEquals(listOf("A footnote."), m.footnotes.toList())
    }

    @Test fun roundTrips() {
        for (ext in listOf("docx", "odt", "rtf")) {
            val bytes = ByteArrayOutputStream().also { Formats.writeDoc(sample(), "x.$ext", it) }.toByteArray()
            if (ext == "docx") assertTrue(String(readZip(bytes.inputStream())["word/document.xml"]!!).contains("<w:endnoteReference w:id=\"2\"/>"))
            if (ext == "rtf") assertTrue(String(bytes, Charsets.ISO_8859_1).contains("{\\footnote\\ftnalt"))
            val back = Formats.readDoc(bytes.inputStream(), ext)
            assertEquals(ext, listOf("First endnote.", "Second endnote."), back.endnotes.toList())
            assertEquals(ext, listOf("A footnote."), back.footnotes.toList())
            assertEquals(ext, sample().paras[0].text, back.paras[0].text)
        }
    }

    /** Markdown keeps endnotes as `[^e1]` references, with their definitions after the footnotes'. */
    @Test fun markdown() {
        val md = Docx.toMarkdown(sample())
        assertTrue(md, md.contains("Foot[^1] end[^e1] and[^e2]."))
        assertTrue(md, md.endsWith("[^1]: A footnote.\n\n[^e1]: First endnote.\n[^e2]: Second endnote.\n"))
        val back = Formats.readDoc(md.toByteArray().inputStream(), "md")
        assertEquals(listOf("First endnote.", "Second endnote."), back.endnotes.toList())
        assertEquals(listOf("A footnote."), back.footnotes.toList())
        assertEquals(sample().paras[0].text, back.paras[0].text)
        // Without endnotes the Markdown is as before: the marks are only text.
        assertEquals("Foot[^1] end${Notes.endSup(1)} and${Notes.endSup(2)}.\n\n[^1]: A footnote.\n", Docx.toMarkdown(sample().also { it.endnotes.clear() }))
    }

    /** Plain text lists the endnotes at the end, after the footnotes, each after its mark. */
    @Test fun plainText() {
        val before = "Foot¹ end${Notes.endSup(1)} and${Notes.endSup(2)}.\n\n¹ A footnote."
        assertEquals("$before\n\nⁱ First endnote.\nⁱⁱ Second endnote.", Docx.toPlain(sample()))
        assertEquals(before, Docx.toPlain(sample().also { it.endnotes.clear() }))
        val bytes = ByteArrayOutputStream().also { Formats.writeDoc(sample(), "x.txt", it) }.toByteArray()
        assertTrue(String(bytes, Charsets.UTF_8).endsWith("ⁱⁱ Second endnote."))
    }

    /** A copy with changes accepted (for printing) keeps the endnotes. */
    @Test fun acceptedCopyKeepsEndnotes() {
        val m = sample(); m.paras[0].runs = m.paras[0].runs + Run("x", rev = 1)
        assertEquals(listOf("First endnote.", "Second endnote."), m.accepted().endnotes.toList())
    }
}
