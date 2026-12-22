package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Different odd and even pages: which header and footer each page shows, and the even pages' text through .docx and .odt. */
class EvenOddHeadersTest {
    private fun sample() = DocModel(listOf(Para(PStyle.BODY, "Text"))).also {
        it.header = "Odd head"; it.footer = "Odd foot"; it.evenOdd = true; it.evenHeader = "Even head"; it.evenFooter = "Even foot {PAGE}"
    }

    @Test fun pagesTakeTheirHeader() {
        val m = sample()
        assertEquals(listOf("Odd head", "Even head", "Odd head", "Even head"), (1..4).map { m.headerOn(it) })
        assertEquals("Even foot {PAGE}", m.footerOn(2))
        m.firstPage = true; m.firstHeader = "First"
        assertEquals(listOf("First", "Even head", "Odd head"), (1..3).map { m.headerOn(it) })
        m.evenOdd = false
        assertEquals(listOf("First", "Odd head", "Odd head"), (1..3).map { m.headerOn(it) })
    }

    @Test fun roundTrips() {
        for (ext in listOf("docx", "odt")) {
            val bytes = ByteArrayOutputStream().also { Formats.writeDoc(sample(), "x.$ext", it) }.toByteArray()
            val back = Formats.readDoc(bytes.inputStream(), ext)
            assertTrue(ext, back.evenOdd)
            assertEquals(ext, "Even head", back.evenHeader); assertEquals(ext, "Even foot {PAGE}", back.evenFooter)
            assertEquals(ext, "Odd head", back.header); assertEquals(ext, "Odd foot", back.footer)
        }
        val plain = sample().also { it.evenOdd = false }
        val back = Formats.readDoc(ByteArrayOutputStream().also { Formats.writeDoc(plain, "x.docx", it) }.toByteArray().inputStream(), "docx")
        assertFalse(back.evenOdd)
    }
}
