package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Double strikethrough and all caps, pagination of paragraphs, the page colour and the vertical alignment of table cells, through the model, the Rust glue and the file formats. */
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

    @Test fun paginationKeepsThroughDocxOdtAndUndo() {
        val head = Para(PStyle.H1, "Heading")
        val own = Para(PStyle.BODY, "own").also { it.keepNext = true; it.keepLines = true; it.widow = true }
        val off = Para(PStyle.H2, "off").also { it.keepNext = false; it.widow = false }
        val m = DocModel(listOf(head, own, off, Para(PStyle.BODY, "plain")))
        fun eff(d: DocModel) = d.paras.map { p -> val l = d.looks.of(p); Triple(p.keepNext ?: l.keepNext, p.keepLines ?: l.keepLines, p.widow ?: l.widow) }
        val want = listOf(Triple(true, true, false), Triple(true, true, true), Triple(false, true, false), Triple(false, false, false))
        assertEquals(want, eff(m))
        assertEquals(want, eff(docxRoundTrip(m)))
        assertEquals(want, eff(odtRoundTrip(m)))
        // The paragraph's own settings come back as they were set (null: as its style).
        assertEquals(listOf(null, true, false, null), docxRoundTrip(m).paras.map { it.keepNext })
        // Undo keeps them.
        val back = m.snapshot().map { it.toPara() }
        assertEquals(want, back.map { p -> val l = m.looks.of(p); Triple(p.keepNext ?: l.keepNext, p.keepLines ?: l.keepLines, p.widow ?: l.widow) })
        // Word's heading styles keep with next; body text does not.
        assertTrue(DocLooks.Default.byStyle.getValue(PStyle.H3).keepNext)
        assertFalse(DocLooks.Default.body.keepNext || DocLooks.Default.body.widow)
    }

    @Test fun linesGoToPagesAsTheCoreDecides() {
        // Room for 4 of 5 lines: with widow control 3 stay and 2 go on; without it 4 stay.
        val h = List(5) { 10f }
        assertEquals(listOf(3u, 2u), documents.core.docSplitLines(h, 40f, 100f, false, false, true))
        assertEquals(listOf(4u, 1u), documents.core.docSplitLines(h, 40f, 100f, false, false, false))
        assertEquals(listOf(0u, 5u), documents.core.docSplitLines(h, 40f, 100f, false, true, false))
        assertTrue(documents.core.docKeepBreakBefore(30f, 20f, 100f, false))
        assertEquals(20f, documents.core.docKeptHeight(h, false, true), 0.01f)
    }

    @Test fun pageColourKeepsThroughDocxOdtAndSane() {
        val m = DocModel(listOf(Para(PStyle.BODY, "x")))
        m.looks = DocLooks(m.looks.byStyle, m.looks.byId, m.looks.page.copy(color = 0xFFDEEAF6.toInt()))
        assertEquals(0xFFDEEAF6.toInt(), m.looks.page.sane().color)
        assertEquals(0xFFDEEAF6.toInt(), docxRoundTrip(m).looks.page.color)
        assertEquals(0xFFDEEAF6.toInt(), odtRoundTrip(m).looks.page.color)
        assertEquals(0, docxRoundTrip(DocModel(listOf(Para(PStyle.BODY, "x")))).looks.page.color)
    }

    @Test fun cellVerticalAlignmentKeepsThroughDocxOdtAndUndo() {
        val t = TableData(listOf(listOf("top", "middle", "bottom"), listOf("a", "b", "c")))
        t.vAlign[TableData.richKey(0, 1)] = 1; t.vAlign[TableData.richKey(0, 2)] = 2
        val m = DocModel(listOf(Para(PStyle.BODY).also { it.table = t }, Para(PStyle.BODY, "after")))
        val want = mapOf(TableData.richKey(0, 1) to 1, TableData.richKey(0, 2) to 2)
        for (back in listOf(docxRoundTrip(m), odtRoundTrip(m))) assertEquals(want, back.paras.first { it.table != null }.table!!.vAlign.toMap())
        assertEquals(want, t.copy().vAlign.toMap())
    }
}
