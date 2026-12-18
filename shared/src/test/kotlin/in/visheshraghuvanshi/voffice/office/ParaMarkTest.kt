package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Virek kit puts a small square before "PROPOSAL". The app showed the square on a line of its own. It is now the
 *  paragraph's mark, on the text's line, and it survives a save and an undo snapshot. */
class ParaMarkTest {
    private fun png(w: Int, h: Int): ByteArray {
        val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val out = java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "png", out); return out.toByteArray()
    }

    @Test fun markSurvivesASave() {
        val sq = png(8, 8)
        val label = Para(PStyle.BODY, "  PROPOSAL").also { it.mark = ImageBlock.from(sq, 0.012f) }
        val m = DocModel(mutableListOf(label, Para(PStyle.BODY, "Next")))
        val back = RustDoc.readDocx(RustDoc.writeDocx(m))
        assertEquals(2, back.paras.size)
        val p = back.paras[0]
        assertEquals("  PROPOSAL", p.text)
        assertNull(p.image)
        assertArrayEquals(sq, p.mark!!.bytes)
        assertEquals(0.012f, p.mark!!.frac, 0.002f)
        assertEquals(false, p.isBlock)
    }

    @Test fun snapshotKeepsTheMark() {
        val p = Para(PStyle.BODY, "x").also { it.mark = ImageBlock.from(png(4, 4), 0.01f) }
        assertEquals(p.mark, p.snap().toPara().mark)
    }
}
