package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.ui.DeckScreen
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * A phone and a tablet have the same tools with the same names. In 2.5.2 the numbered list and its first number were in no tool of a
 * tablet, and Find was in the bar of documents only.
 */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class SameToolsTest : ScreenTestBase() {
    private val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int) = ctx.getString(id)
    private fun tool(id: Int) = hasContentDescription(str(id))
    private fun has(id: Int) = rule.onAllNodes(tool(id)).fetchSemanticsNodes().isNotEmpty()
    private fun left(id: Int) = rule.onAllNodes(tool(id)).fetchSemanticsNodes().first().boundsInRoot.left

    private fun theFormatPanel(name: String) {
        shot(name) { WordScreen(null, {}, {}) }
        rule.onAllNodes(tool(R.string.text_format)).onFirst().performClick(); settle(10)
        for (id in listOf(R.string.bulleted_list, R.string.numbered_list, R.string.decrease_indent, R.string.increase_indent, R.string.alignment, R.string.line_spacing))
            assertTrue("$name: ${str(id)}", has(id))
        // The number that a list starts at is beside the numbered list.
        rule.onAllNodes(tool(R.string.numbered_list)).onFirst().performClick(); settle(10)
        assertTrue("$name: ${str(R.string.list_start_title)}", has(R.string.list_start_title))
    }
    @Test fun formatPanelOnAPhone() = theFormatPanel("panel-phone")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun formatPanelOnATablet() = theFormatPanel("panel-tablet")

    /** Undo, Redo, Find, Save, More: in this order in each editor of a tablet. */
    private fun theBar(name: String) {
        val order = listOf(R.string.undo, R.string.redo, R.string.find_and_replace, R.string.more_actions)
        for (id in order) assertTrue("$name: ${str(id)}", has(id))
        assertEquals(name, order, order.sortedBy { left(it) })
    }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun barOfADocument() { shot("bar-doc") { WordScreen(Uri.fromFile(copyOf("report.docx")), {}, {}) }; theBar("document") }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun barOfASheet() { shot("bar-sheet") { SheetScreen(Uri.fromFile(copyOf("sales.xlsx")), {}) }; theBar("sheet") }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun barOfSlides() {
        shot("bar-deck") { DeckScreen(Uri.fromFile(copyOf("launch.pptx")), {}) }
        rule.onAllNodes(tool(R.string.edit_text_slides)).onFirst().performClick(); settle(10)
        theBar("slides")
    }

    /** On a phone Find is in More in sheets, under the same name. */
    @Test fun findOfASheetOnAPhone() {
        shot("find-phone") { SheetScreen(Uri.fromFile(copyOf("sales.xlsx")), {}) }
        rule.onNode(tool(R.string.more_actions)).performClick(); settle(5)
        assertEquals(1, rule.onAllNodes(hasText(str(R.string.find_and_replace))).fetchSemanticsNodes().size)
    }
}
