package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnotLayerTest {
    @Test fun stampCaptionsSplitStandardNames() {
        assertEquals("NOT APPROVED", stampCaption("NotApproved"))
        assertEquals("APPROVED", stampCaption("Approved"))
        assertEquals("TOP SECRET", stampCaption("TopSecret"))
        assertEquals("PAID IN FULL", stampCaption("Paid in full"))
        assertEquals("DRAFT", stampCaption("  "))
    }
}
