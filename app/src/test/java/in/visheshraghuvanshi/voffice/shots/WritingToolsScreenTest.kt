package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.ui.ThesaurusContent
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

/** Grammar repairs the text with a tap, and Thesaurus gives the words by meaning. Before, Grammar only listed the problems. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class WritingToolsScreenTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)
    private fun count(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().size
    private fun tap(t: String) { rule.onAllNodes(hasText(t) and hasClickAction()).onFirst().performClick(); settle(10) }

    private fun openGrammar(name: String, dark: Boolean, vararg texts: String) {
        val f = File(ctx.filesDir, "grammar-${System.nanoTime()}.docx")
        f.outputStream().use { Formats.writeDoc(DocModel(texts.map { Para(PStyle.BODY, it) }), f.name, it) }
        shot(name, dark) { WordScreen(Uri.fromFile(f), onBack = {}, onOpenSaved = {}) }
        grammarFromMenu()
        rule.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/${javaClass.simpleName}-$name-dialog.png")
    }
    private fun grammarFromMenu() {
        rule.onNodeWithContentDescription(str(R.string.more_actions)).performClick(); settle(5)
        rule.onNodeWithText(str(R.string.grammar)).performScrollTo().performClick(); settle(10)
        rule.waitUntil(20_000) { count(str(R.string.checking_spelling)) == 0 }; settle(5)
    }

    private fun fixIgnoreAndUndo(name: String, dark: Boolean = false) {
        openGrammar(name, dark, "All is well here.", "He go to school every day.", "This is a apple.", "I like tea , and coffee.")
        assertTrue(count(ctx.resources.getQuantityString(R.plurals.grammar_found, 3, 3)) > 0)
        // The words around the problem show, and a tap on the correct word puts it in the text.
        tap("goes")
        assertTrue(count("He goes to school every day.") > 0); assertTrue(count(ctx.resources.getQuantityString(R.plurals.grammar_found, 2, 2)) > 0)
        // Ignore leaves the text as it is, also when Grammar opens again.
        rule.onAllNodesWithText(str(R.string.ignore)).onFirst().performClick(); settle(10)
        assertTrue(count(ctx.resources.getQuantityString(R.plurals.grammar_found, 1, 1)) > 0)
        // A comma alone on a button says nothing: it shows with its word.
        tap("tea,"); assertTrue(count("I like tea, and coffee.") > 0)
        rule.onNodeWithText(str(R.string.grammar_ok)).assertExists()
        rule.onNodeWithText(str(R.string.close)).performClick(); settle()
        assertTrue(count("This is a apple.") > 0)
        // Each fix is one step of Undo, and the check then finds the problem again.
        rule.onNodeWithContentDescription(str(R.string.undo)).performClick(); settle()
        assertTrue(count("I like tea , and coffee.") > 0); assertTrue(count("He goes to school every day.") > 0)
        rule.onNodeWithContentDescription(str(R.string.undo)).performClick(); settle()
        assertTrue(count("He go to school every day.") > 0)
        rule.onAllNodesWithContentDescription(str(R.string.undo)).fetchSemanticsNodes()
        grammarFromMenu(); assertTrue(count(ctx.resources.getQuantityString(R.plurals.grammar_found, 2, 2)) > 0)
    }
    @Test fun grammarOnAPhone() = fixIgnoreAndUndo("grammar-phone")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun grammarOnATablet() = fixIgnoreAndUndo("grammar-tablet")
    @Test @Config(qualifiers = "de-w360dp-h640dp-xhdpi") fun grammarOnASmallPhoneInGermanAndDark() = fixIgnoreAndUndo("grammar-small-de", dark = true)

    /** The list of a long document opens and scrolls: only the rows in view are drawn. A tap on a row goes to its paragraph. */
    @Test fun aLongListOpensAndARowGoesToItsParagraph() {
        openGrammar("grammar-long", false, *Array(1200) { if (it == 3) "This is a apple." else "He go to school every day." })
        assertTrue(count(ctx.resources.getQuantityString(R.plurals.grammar_found, 1200, 1200)) > 0)
        assertTrue("rows drawn: ${count(str(R.string.ignore))}", count(str(R.string.ignore)) < 40)
        rule.onNode(hasText("This is a apple.", substring = true) and hasClickAction() and androidx.compose.ui.test.hasAnyAncestor(isDialog())).performClick(); settle()
        rule.onAllNodes(isDialog()).assertCountEquals(0)
    }

    private fun thesaurus(name: String, dark: Boolean = false) {
        var query by mutableStateOf("bank"); var picked = ""
        shot(name, dark) { ThesaurusContent(query, { query = it }) { picked = it } }
        assertTrue(count(str(R.string.word_noun)) > 1); assertTrue(count(str(R.string.word_verb)) > 0)
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("walked"); settle(5)
        rule.onAllNodes(hasText("strolled") and hasClickAction()).onFirst().performScrollTo().performClick(); assertEquals("strolled", picked)
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("notawordxyz"); settle(5)
        rule.onNodeWithText(str(R.string.thesaurus_none, "notawordxyz")).assertExists()
        // An empty field finds nothing and says nothing wrong.
        rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement(""); settle(5)
        assertEquals(0, count(str(R.string.thesaurus_none, "")))
    }
    @Test fun thesaurusOnAPhone() = thesaurus("thesaurus-phone")
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun thesaurusOnATablet() = thesaurus("thesaurus-tablet")
    @Test @Config(qualifiers = "hi-w360dp-h640dp-xhdpi") fun thesaurusInHindiAndDark() = thesaurus("thesaurus-hi", dark = true)
}
