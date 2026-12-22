package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Double strikethrough and all caps through the model, the Rust glue and the file formats. */
class DocPageFormatsTest {
    private fun docxRoundTrip(m: DocModel): DocModel {
        val out = ByteArrayOutputStream(); Docx.write(m, out)
        return Docx.read(ByteArrayInputStream(out.toByteArray()))
    }
    private fun odtRoundTrip(m: DocModel): DocModel {
        val out = ByteArrayOutputStream(); Odf.writeOdt(m, out)
        return Odf.readOdt(ByteArrayInputStream(out.toByteArray()))
    }

    @Test fun doubleStrikeAndCapsKeepThroughDocxOdtRtf() {
        val m = DocModel(listOf(Para(PStyle.BODY, listOf(Run("plain "), Run("two ", doubleStrike = true), Run("Upper", caps = true)))))
        val rtf = RustDoc.readRtf(RustDoc.writeRtf(m))
        for (back in listOf(docxRoundTrip(m), odtRoundTrip(m), rtf)) {
            val runs = back.paras[0].runs
            assertTrue(runs.first { it.text.contains("two") }.doubleStrike)
            assertFalse(runs.first { it.text.contains("two") }.strike)
            assertTrue(runs.first { it.text.contains("Upper") }.caps)
            // The text stays as typed.
            assertEquals("plain two Upper", back.paras[0].text)
        }
        // A run with either is formatted, and the two are part of its format.
        assertTrue(Run("x", caps = true).formatted && Run("x", doubleStrike = true).formatted)
        assertFalse(Run("x").sameFmt(Run("x", doubleStrike = true)))
        assertEquals(listOf(Run("ab", caps = true)), Runs.norm(listOf(Run("a", caps = true), Run("b", caps = true))))
    }
}
