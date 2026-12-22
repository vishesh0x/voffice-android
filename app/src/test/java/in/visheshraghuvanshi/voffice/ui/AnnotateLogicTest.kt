package `in`.visheshraghuvanshi.voffice.ui

import documents.core.AnnotType
import `in`.visheshraghuvanshi.voffice.core.PdfAnnotOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotateLogicTest {
    @Test fun calloutLineLeavesTheSideThatFacesTheTip() {
        assertEquals(0.4f to 0.5f, calloutEdge(0.1f, 0.5f, 0.4f, 0.4f, 0.8f, 0.6f))   // tip to the left
        assertEquals(0.8f to 0.5f, calloutEdge(0.95f, 0.52f, 0.4f, 0.4f, 0.8f, 0.6f)) // to the right
        assertEquals(0.6f to 0.4f, calloutEdge(0.6f, 0.05f, 0.4f, 0.4f, 0.8f, 0.6f))  // above
        assertEquals(0.6f to 0.6f, calloutEdge(0.62f, 0.95f, 0.4f, 0.4f, 0.8f, 0.6f)) // below
    }

    @Test fun lookOfANewAnnotationUsesPageWidthFractions() {
        val ink = lookOf(PdfAnnotOps.ink(listOf(listOf(0.1f to 0.1f, 0.2f to 0.2f)), listOf(listOf(1f, 3f)), 2f, 0x123456, 0.5f, false), 600f)
        assertEquals("ink", ink.kind)
        assertEquals(2f / 600f, ink.strokeWidth, 1e-6f)
        assertEquals(listOf(1f / 600f, 3f / 600f), ink.widths)
        assertEquals(0x123456u, ink.rgb)
        val hl = lookOf(PdfAnnotOps.ink(listOf(listOf(0.1f to 0.1f)), null, 14f, 0xFFFF00, 1f, true), 600f)
        assertTrue(hl.opacity <= 0.6f)
        val c = lookOf(PdfAnnotOps.callout(0.1f, 0.5f, 0.4f, 0.4f, 0.8f, 0.6f, "Hi", 12f, 0), 600f)
        assertEquals("callout", c.kind)
        assertEquals(listOf(0.1f, 0.5f, 0.4f, 0.5f), c.points)
        assertTrue(c.arrowStart)
        assertEquals(12f / 600f, c.fontSize, 1e-6f)
        val st = lookOf(PdfAnnotOps.stamp(0.1f, 0.1f, 0.4f, 0.2f, "Approved", 0x2E7D32), 600f)
        assertEquals("stamp", st.kind); assertEquals("Approved", st.text); assertFalse(st.hasPicture)
    }

    @Test fun eraserTouchesInkLinesAndShapeOutlines() {
        val ink = lookOf(PdfAnnotOps.ink(listOf(listOf(0.1f to 0.1f, 0.5f to 0.1f)), null, 2f, 0, 1f, false), 600f)
        assertTrue(eraserHits(ink, 0.3f, 0.105f, 0.012f, 0.75f))
        assertFalse(eraserHits(ink, 0.3f, 0.2f, 0.012f, 0.75f))
        val line = lookOf(PdfAnnotOps.line(0.1f, 0.1f, 0.1f, 0.9f, 1f, 0, 1f, true), 600f)
        assertTrue(eraserHits(line, 0.105f, 0.5f, 0.012f, 0.75f))
        val rect = lookOf(PdfAnnotOps.shape(false, 0.2f, 0.2f, 0.6f, 0.6f, 1f, 0, 1f), 600f)
        assertTrue(eraserHits(rect, 0.6f, 0.4f, 0.012f, 0.75f))
        assertFalse(eraserHits(rect, 0.4f, 0.4f, 0.012f, 0.75f))   // inside, away from the outline
        val ell = lookOf(PdfAnnotOps.shape(true, 0.2f, 0.2f, 0.6f, 0.6f, 1f, 0, 1f), 600f)
        assertTrue(eraserHits(ell, 0.6f, 0.4f, 0.012f, 0.75f))
        assertFalse(eraserHits(ell, 0.21f, 0.21f, 0.012f, 0.75f))  // the corner of its box is off the ellipse
        val text = lookOf(PdfAnnotOps.freeText(0.1f, 0.1f, 0.5f, 0.2f, "x", 12f, 0), 600f)
        // Text boxes and stamps are erased anywhere inside their box (they used to be out of the eraser's reach), not outside it.
        assertTrue(eraserHits(text, 0.3f, 0.15f, 0.012f, 0.75f))
        assertFalse(eraserHits(text, 0.3f, 0.4f, 0.012f, 0.75f))
        val st = lookOf(PdfAnnotOps.stamp(0.1f, 0.1f, 0.4f, 0.2f, "Approved", 0x2E7D32), 600f)
        assertTrue(insideBox(st, 0.2f, 0.15f)); assertFalse(insideBox(st, 0.5f, 0.15f))
    }

    @Test fun textBoxGrowsWithTheTextAndWraps() {
        val measure: (String) -> Float = { it.length * 6f }
        val (w, h) = textBoxPoints("Hello", 12f, 400f, measure)
        assertEquals(30f + 6f, w, 0.01f)
        assertEquals(12f * 1.17f + 6f + 3.6f, h, 0.01f)
        val (w2, h2) = textBoxPoints("a".repeat(200), 12f, 400f, measure)
        assertEquals(400f, w2, 0.01f)
        assertEquals(4 * 12f * 1.17f + 6f + 3.6f, h2, 0.01f)       // 1200 points of text in 394-point rows: 4 rows
        assertEquals(2 * 12f * 1.17f + 6f + 3.6f, textBoxPoints("a\nb", 12f, 400f, measure).second, 0.01f)
    }

    @Test fun movingAndSizingAPlacedBox() {
        val text = PdfAnnotOps.freeText(0.1f, 0.1f, 0.3f, 0.2f, "x", 12f, 0)
        val m = movedRec(text, 0.1f, 0.05f, 2f)
        assertEquals(listOf(0.1f, 0.1f, 0.5f, 0.3f).map { it }, m.rect.map { Math.round(it * 1000) / 1000f })
        assertEquals(24f, m.fontSize, 1e-4f)
        // Kept on the page.
        val edge = movedRec(text, -1f, -1f, 1f)
        assertEquals(0f, edge.rect[0], 1e-6f); assertEquals(0f, edge.rect[1], 1e-6f)
        // A callout keeps its tip; a stamp keeps its font size.
        val c = movedRec(PdfAnnotOps.callout(0.9f, 0.9f, 0.1f, 0.1f, 0.3f, 0.2f, "x", 12f, 0), 0.1f, 0f, 1f)
        assertEquals(listOf(0.9f, 0.9f), c.points)
        val st = movedRec(PdfAnnotOps.stamp(0.1f, 0.1f, 0.3f, 0.2f, "Draft", 0), 0f, 0f, 0.01f)
        assertEquals(AnnotType.STAMP, st.kind)
        assertEquals(0.03f, st.rect[2] - st.rect[0], 1e-4f)          // never smaller than 3 % of the page width
    }
}
