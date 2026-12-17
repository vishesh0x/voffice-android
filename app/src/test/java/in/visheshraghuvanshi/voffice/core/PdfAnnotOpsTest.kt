package `in`.visheshraghuvanshi.voffice.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfAnnotOpsTest {
    private val links = listOf(
        PageLink(0, 0.1f, 0.1f, 0.5f, 0.2f, "https://example.com", -1),
        PageLink(0, 0.2f, 0.12f, 0.3f, 0.18f, "", 4),
        PageLink(1, 0.1f, 0.1f, 0.5f, 0.2f, "mailto:a@b.c", -1),
    )

    @Test fun linkAtPicksTheSmallestLinkOnThatPage() {
        assertEquals(4, links.linkAt(0, 0.25f, 0.15f)?.target)
        assertEquals("https://example.com", links.linkAt(0, 0.45f, 0.15f)?.uri)
        assertEquals("mailto:a@b.c", links.linkAt(1, 0.25f, 0.15f)?.uri)
        assertNull(links.linkAt(0, 0.8f, 0.8f))
        assertNull(links.linkAt(2, 0.25f, 0.15f))
    }

    @Test fun linkAtAllowsASmallSlop() {
        assertEquals("https://example.com", links.linkAt(0, 0.505f, 0.15f)?.uri)
        assertNull(links.linkAt(0, 0.55f, 0.15f))
    }

    @Test fun onlyWebAndMailAddressesOpen() {
        assertTrue(isOpenableLink("https://example.com/a?b"))
        assertTrue(isOpenableLink(" HTTP://example.com"))
        assertTrue(isOpenableLink("mailto:someone@example.com"))
        assertFalse(isOpenableLink("javascript:alert(1)"))
        assertFalse(isOpenableLink("file:///sdcard/x.pdf"))
        assertFalse(isOpenableLink("intent://x#Intent;end"))
        assertFalse(isOpenableLink(""))
    }

    @Test fun pressureChangesOnlyStylusWidths() {
        assertEquals(2f, pressureWidth(2f, 0.1f, stylus = false), 0f)
        assertEquals(0.8f, pressureWidth(2f, 0f, stylus = true), 1e-5f)
        assertEquals(3.2f, pressureWidth(2f, 1f, stylus = true), 1e-5f)
        assertEquals(3.2f, pressureWidth(2f, 7f, stylus = true), 1e-5f)
        assertEquals(2f, pressureWidth(2f, Float.NaN, stylus = true), 0f)
    }

    @Test fun visibleRegionIsThePartOfThePageOnScreen() {
        // A page 1000 x 2000 px at (−200, −500); the screen shows 0..800 x 0..1000.
        assertArrayEquals(floatArrayOf(0.2f, 0.25f, 1f, 0.75f), visibleRegion(-200f, -500f, 800f, 1500f, 0f, 0f, 800f, 1000f), 1e-5f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), visibleRegion(100f, 100f, 200f, 300f, 0f, 0f, 800f, 1000f), 1e-5f)
        assertNull(visibleRegion(0f, 1200f, 800f, 2000f, 0f, 0f, 800f, 1000f))
        assertNull(visibleRegion(0f, 0f, 0f, 10f, 0f, 0f, 800f, 1000f))
    }

    @Test fun groupsOfAnnotationKinds() {
        assertEquals(AnnotGroup.DRAWING, annotGroup("Ink"))
        assertEquals(AnnotGroup.SHAPE, annotGroup("Square"))
        assertEquals(AnnotGroup.SHAPE, annotGroup("Line"))
        assertEquals(AnnotGroup.TEXT, annotGroup("FreeTextCallout"))
        assertEquals(AnnotGroup.STAMP, annotGroup("Stamp"))
        assertEquals(AnnotGroup.MARKUP, annotGroup("Highlight"))
        assertEquals(AnnotGroup.NOTE, annotGroup("Text"))
        assertEquals(AnnotGroup.OTHER, annotGroup("Sound"))
    }
}
