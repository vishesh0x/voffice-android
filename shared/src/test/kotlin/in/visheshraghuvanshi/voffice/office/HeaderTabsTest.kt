package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Virek kit's header has "VS-PRO · V1.0" after a tab (at the right), and its footer has text on both sides of a tab.
 *  The app showed both centred and ran the footer's two parts together. */
class HeaderTabsTest {
    @Test fun partsAtTabStops() {
        assertEquals(listOf("", "", "VS-PRO · V1.0"), Notes.tabParts("\tVS-PRO · V1.0"))
        assertEquals(listOf("Virek Studio", "", "Page {PAGE}"), Notes.tabParts("Virek Studio\tPage {PAGE}"))
        assertEquals(listOf("a", "b", "c"), Notes.tabParts("a\tb\tc"))
        assertEquals(listOf("", "Only", ""), Notes.tabParts("Only"))
    }

    @Test fun editingKeepsTheTabs() {
        assertEquals("\tVS-PRO", Notes.trimLines(" \tVS-PRO\n"))
    }

    @Test fun tabsSurviveASave() {
        val m = DocModel(mutableListOf(Para(PStyle.BODY, "Body")))
        m.header = "\tVS-PRO · V1.0"; m.footer = "Virek Studio\tPage {PAGE}"
        val back = RustDoc.readDocx(RustDoc.writeDocx(m))
        assertEquals(m.header, back.header)
        assertEquals(m.footer, back.footer)
    }
}
