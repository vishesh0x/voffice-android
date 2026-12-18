package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The Virek kit's header has a logo at the left and a thin line under it; the footer has a line over it. The app showed
 *  neither. The picture, its tab place and both lines come through the core and survive a save. */
class HeaderArtTest {
    private fun png(w: Int, h: Int): ByteArray {
        val img = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val out = java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "png", out); return out.toByteArray()
    }

    @Test fun logoAndLinesSurviveASave() {
        val logo = png(130, 20)
        val m = DocModel(mutableListOf(Para(PStyle.BODY, "Body")))
        m.header = "\tVS-PRO"; m.footer = "Virek Studio\tPage {PAGE}"
        m.headerArt = HfArt(ImageBlock.from(logo, 0.2f), 0, "D9D5CB")
        m.footerArt = HfArt(null, 0, "D9D5CB")
        val back = RustDoc.readDocx(RustDoc.writeDocx(m))
        val pic = assertNotNull(back.headerArt.pic).let { back.headerArt.pic!! }
        assertArrayEquals(logo, pic.bytes)
        assertEquals(0.2f, pic.frac, 0.01f)
        assertEquals(0, back.headerArt.slot)
        assertEquals("D9D5CB", back.headerArt.rule)
        assertEquals(0xFFD9D5CB.toInt(), back.headerArt.ruleColor)
        assertNull(back.footerArt.pic)
        assertEquals("D9D5CB", back.footerArt.rule)
        assertEquals(m.header, back.header)
    }

    /** The kit's header text is 7 pt IBM Plex Mono in grey; the page drew it in the default font. */
    @Test fun headerTextLookSurvivesASave() {
        val m = DocModel(mutableListOf(Para(PStyle.BODY, "Body")))
        m.header = "VS-PRO"; m.headerArt = HfArt(font = "IBM Plex Mono", color = "6E6A60", size = 7f)
        val back = RustDoc.readDocx(RustDoc.writeDocx(m)).headerArt
        assertEquals(Triple("IBM Plex Mono", "6E6A60", 7f), Triple(back.font, back.color, back.size))
        assertEquals(0xFF6E6A60.toInt(), back.textColor)
    }

    @Test fun noLineMeansNoColour() {
        assertNull(HfArt().ruleColor)
        assertNull(HfArt(rule = "bad").ruleColor)
    }
}
