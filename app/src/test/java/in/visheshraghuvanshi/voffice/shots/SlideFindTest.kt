package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.PptxDoc
import `in`.visheshraghuvanshi.voffice.office.readZip
import `in`.visheshraghuvanshi.voffice.ui.DeckScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Find in slides is a bar over the slide, as in documents and sheets. It was a dialog that covered the slide and could only replace all. */
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class SlideFindTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private var back: OnBackPressedDispatcher? = null
    private fun count(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
    private val field get() = rule.onNode(hasSetTextAction() and hasText(str(R.string.find)))
    private fun go(id: Int) { rule.onNodeWithContentDescription(str(id)).performClick(); settle() }
    /** Match [k] of [n] is marked on the slide that has [words]. */
    private fun at(k: Int, n: Int, words: String) {
        rule.onNodeWithText(str(R.string.n_of_m_matches, k, n)).assertExists()
        assertEquals("$words: the match is marked", 1, count(hasTestTag("found-text"))); assertTrue(words, count(hasContentDescription(words)) > 0)
    }
    private fun read(f: File) = f.inputStream().use { PptxDoc(readZip(it)) }.deck().slides.map { s -> s.shapes.flatMap { it.lines }.map { it.words } }

    private fun edit(f: File, name: String) {
        shot(name) { back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher; DeckScreen(Uri.fromFile(f), onBack = {}) }
        go(R.string.edit_text_slides)
    }
    private fun open(f: File, name: String) {
        edit(f, name)
        if (count(hasContentDescription(str(R.string.find_and_replace))) == 0) go(R.string.more_actions)
        rule.onAllNodes(hasText(str(R.string.find_and_replace)) or hasContentDescription(str(R.string.find_and_replace))).onFirst().performClick(); settle(10)
    }

    private fun findStepAndReplace(name: String) {
        val f = copyOf("launch.pptx")
        open(f, name)
        assertEquals("no dialog", 0, count(isDialog())); assertTrue("the slide stays in view", count(hasContentDescription("Product launch")) > 0)

        // "ch" is in "Product launch", "What changed" and "Chart and table". The arrows go to the slides and round.
        field.performTextInput("ch"); settle()
        go(R.string.next_match); at(1, 3, "Product launch")
        go(R.string.next_match); at(2, 3, "Agenda")
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/SlideFindTest-$name-found.png")
        go(R.string.next_match); at(3, 3, "Chart and table")
        go(R.string.next_match); at(1, 3, "Product launch")
        go(R.string.previous_match); at(3, 3, "Chart and table")
        assertEquals("the text is not open for typing", 0, count(hasTestTag("slide-text"))); field.assertIsFocused()

        rule.onNodeWithText(str(R.string.match_case)).performClick(); settle()
        go(R.string.next_match); at(1, 2, "Product launch")
        rule.onNodeWithText(str(R.string.whole_words)).performClick(); settle(); rule.onNodeWithText(str(R.string.no_matches)).assertExists()
        rule.onNodeWithText(str(R.string.whole_words)).performClick(); settle()
        rule.onNodeWithText(str(R.string.match_case)).performClick(); settle()

        // Replace changes the match that is marked and goes to the next one; Replace all changes the others in one step.
        go(R.string.next_match); at(1, 3, "Product launch")
        rule.onAllNodes(hasText(str(R.string.replace)) and hasClickAction()).onFirst().performClick(); settle()
        rule.onNode(hasSetTextAction() and hasText(str(R.string.replace_with))).performTextInput("Zq"); settle()
        rule.onAllNodes(hasText(str(R.string.replace)) and hasClickAction()).onLast().performClick(); settle(); at(1, 2, "Agenda")
        rule.onNodeWithText(str(R.string.replace_all)).performClick(); settle()
        rule.onNodeWithText(str(R.string.no_matches)).assertExists(); assertEquals(0, count(hasTestTag("found-text")))
        go(R.string.undo); rule.onNodeWithText(str(R.string.no_matches)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.replace_all)).performClick(); settle()
        rule.onNodeWithText(str(R.string.save)).performClick(); settle(30)
        val words = read(f)
        assertEquals("Product launZq", words[0][0]); assertTrue("What Zqanged" in words[1]); assertTrue("Zqart and table" in words[3])

        // Back closes the bar, not the file.
        rule.runOnUiThread { back!!.onBackPressed() }; settle(10)
        assertEquals(0, count(hasSetTextAction() and hasText(str(R.string.find)))); assertTrue(count(hasTestTag("slide-stage")) > 0)
    }
    @Test fun findOnAPhone() = findStepAndReplace("phone")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun findOnATablet() = findStepAndReplace("tablet")

    /** Ctrl+F opens the bar, as in documents and sheets, and Esc closes it. The keys go to the bar and not to the slide. */
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun keysOpenAndCloseTheBar() {
        val f = copyOf("launch.pptx"); edit(f, "keys")
        rule.onNodeWithContentDescription("Product launch").performClick(); settle(5)
        rule.onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.F) } }; settle(10)
        field.assertIsFocused(); field.performTextInput("ch"); settle(5)
        field.performKeyInput { pressKey(Key.Backspace) }; settle(5)
        rule.onNode(hasSetTextAction() and hasText(str(R.string.find)) and hasText("c")).assertExists()
        assertTrue("the title is still there", count(hasContentDescription("Product launch")) > 0)
        field.performKeyInput { pressKey(Key.Escape) }; settle(10)
        assertEquals(0, count(hasSetTextAction() and hasText(str(R.string.find))))
    }
}
