package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.readSheet
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Find in a sheet is a bar over the grid, as in a document and on the desktop. It was a dialog that covered the cells it found. */
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class SheetFindTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private var back: OnBackPressedDispatcher? = null
    private fun count(m: androidx.compose.ui.test.SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
    private val field get() = rule.onNode(hasSetTextAction() and hasText(str(R.string.find)))
    private fun at(k: Int, n: Int) = rule.onNodeWithText(str(R.string.n_of_m_matches, k, n)).assertExists()
    /** The name of the selected cell, beside the formula. */
    private fun selected(cell: String) = assertTrue(cell, count(hasText(cell)) > 0)

    private fun open(f: File, name: String) {
        shot(name) { back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher; SheetScreen(Uri.fromFile(f), {}) }
        if (count(hasContentDescription(str(R.string.find_and_replace))) == 0) { rule.onNodeWithContentDescription(str(R.string.more_actions)).performClick(); settle(5) }
        rule.onAllNodes(hasText(str(R.string.find_and_replace)) or hasContentDescription(str(R.string.find_and_replace))).onFirst().performClick(); settle(10)
    }

    private fun findStepAndReplace(name: String) {
        val f = copyOf("sales.xlsx")
        open(f, name)
        assertEquals("no dialog", 0, count(isDialog()))
        assertTrue("the cells stay in view", count(hasText("Ink, blue")) > 0)

        // "p" is in Pens (A2) and Paper (A4). The arrows select the cells and go round.
        field.performTextInput("p"); settle()
        rule.onNodeWithContentDescription(str(R.string.next_match)).performClick(); settle(); at(1, 2); selected("A2")
        rule.onNodeWithContentDescription(str(R.string.next_match)).performClick(); settle(); at(2, 2); selected("A4")
        rule.onNodeWithContentDescription(str(R.string.next_match)).performClick(); settle(); at(1, 2)
        rule.onNodeWithContentDescription(str(R.string.previous_match)).performClick(); settle(); at(2, 2)

        // The options are those of a document.
        rule.onNodeWithText(str(R.string.match_case)).performClick(); settle(); rule.onNodeWithText(str(R.string.no_matches)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.whole_words)).performClick(); settle(); rule.onNodeWithText(str(R.string.no_matches)).assertExists()
        rule.onNodeWithText(str(R.string.whole_words)).performClick(); settle()
        rule.onNodeWithText(str(R.string.match_case)).performClick(); settle()

        // Replace changes the selected match and goes to the next; Replace all changes the others. The bar stays.
        rule.onAllNodes(hasText(str(R.string.replace)) and hasClickAction()).onFirst().performClick(); settle()
        rule.onNode(hasSetTextAction() and hasText(str(R.string.replace_with))).performTextInput("T"); settle()
        rule.onAllNodes(hasText(str(R.string.replace)) and hasClickAction()).onLast().performClick(); settle(); at(1, 1); selected("A2")
        rule.onNodeWithText(str(R.string.replace_all)).performClick(); settle()
        rule.onNodeWithText(str(R.string.no_matches)).assertExists()
        rule.onNodeWithText(str(R.string.save)).performClick(); settle(30)
        val s = Formats.readSheet(ctx, Uri.fromFile(f), f.name).sheets[0]
        // The first Replace was on A4: both letters of "Paper".
        assertEquals(listOf("Tens", "Ink, blue", "TaTer"), (1..3).map { s.raw(it, 0) })

        // Back closes the bar, not the file.
        rule.runOnUiThread { back!!.onBackPressed() }; settle(10)
        rule.onNode(hasSetTextAction() and hasText(str(R.string.find))).assertDoesNotExist()
        assertTrue(count(hasText("Ink, blue")) > 0)
    }
    @Test fun findOnAPhone() = findStepAndReplace("sheet-find-phone")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun findOnATablet() = findStepAndReplace("sheet-find-tablet")
    /** A phone on its side: the bar, the formula and some rows of the grid have room. */
    @Test @Config(qualifiers = "w915dp-h412dp-land-xhdpi") fun findOnAPhoneOnItsSide() {
        open(copyOf("sales.xlsx"), "sheet-find-side"); assertTrue(count(hasText("Ink, blue")) > 0)
    }

    /** Keys go to the bar. The grid takes each typed letter as the start of a new value in the selected cell. */
    @Test fun keysGoToTheBarAndNotToTheCell() {
        val f = copyOf("sales.xlsx"); open(f, "sheet-find-keys")
        field.performClick(); settle(5)
        field.performKeyInput { pressKey(Key.P) }; settle()
        rule.onNode(hasSetTextAction() and hasText(str(R.string.find)) and hasText("p")).assertExists()
        field.performKeyInput { pressKey(Key.Backspace) }; settle()
        assertTrue("A1 is not changed", count(hasText("Item")) > 0)
        assertEquals("not edited", 0, count(hasText("● ", substring = true)))
        field.performKeyInput { pressKey(Key.Escape) }; settle(10)
        rule.onNode(hasSetTextAction() and hasText(str(R.string.find))).assertDoesNotExist()
    }

    /** The grid goes to a match that is far below. It stayed where it was, so the selected cell could not be seen. */
    @Test fun theGridGoesToTheMatch() {
        val f = File(ctx.filesDir, "far-${System.nanoTime()}.csv").apply { writeText((1..400).joinToString("\n") { if (it == 350) "needle" else "row $it" }) }
        open(f, "sheet-find-far"); assertEquals(0, count(hasText("350")))
        field.performTextReplacement("needle"); settle(30)
        rule.onNodeWithContentDescription(str(R.string.next_match)).performClick(); settle(30)
        selected("A350"); assertTrue("row 350 is in view", count(hasText("350")) > 0)
    }

    /** The count is that of the sheet in view and of its text now. */
    @Test fun theCountFollowsTheSheet() {
        open(copyOf("sales.xlsx"), "sheet-find-count")
        field.performTextInput("Ink, blue"); settle()
        rule.onNodeWithContentDescription(str(R.string.next_match)).performClick(); settle(); at(1, 1)
        rule.onNodeWithContentDescription(str(R.string.undo)).assertExists()
        rule.onAllNodes(hasText(str(R.string.replace)) and hasClickAction()).onFirst().performClick(); settle()
        rule.onNodeWithText(str(R.string.replace_all)).performClick(); settle()
        rule.onNodeWithText(str(R.string.no_matches)).assertExists()
        rule.onNodeWithContentDescription(str(R.string.undo)).performClick(); settle()
        rule.onNodeWithText(str(R.string.no_matches)).assertDoesNotExist()
    }
}
