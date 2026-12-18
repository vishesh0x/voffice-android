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

class AnnotListTest {
    private fun a(page: Int, index: Int, kind: String) = documents.core.AnnotInfoRec(page.toUInt(), index.toUInt(), "", kind, listOf(0f, 0f, 1f, 1f), 0u, 1f, "", "", "", "")

    @Test fun filterKeepsOneKindInPageOrder() {
        val list = listOf(a(2, 0, "Ink"), a(0, 3, "Square"), a(0, 1, "Ink"), a(1, 0, "Highlight"), a(0, 2, "Stamp"))
        assertEquals(listOf(0 to 1, 2 to 0), filterAnnots(list, `in`.visheshraghuvanshi.voffice.core.AnnotGroup.DRAWING).map { it.page.toInt() to it.index.toInt() })
        assertEquals(listOf(0 to 1, 0 to 2, 0 to 3, 1 to 0, 2 to 0), filterAnnots(list, null).map { it.page.toInt() to it.index.toInt() })
        assertEquals(1, filterAnnots(list, `in`.visheshraghuvanshi.voffice.core.AnnotGroup.MARKUP).size)
        assertEquals(0, filterAnnots(list, `in`.visheshraghuvanshi.voffice.core.AnnotGroup.NOTE).size)
    }
}
