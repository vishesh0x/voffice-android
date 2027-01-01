package `in`.visheshraghuvanshi.voffice

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.core.deleteLibraryForever
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.core.saveToLibrary
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Thesaurus and Grammar from the menu to the text, as a person uses them. The window with the text field cannot be opened in the JVM tests. */
@RunWith(AndroidJUnit4::class)
class WritingToolsOnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = ins.targetContext
    private fun find(what: String, scroll: Boolean = false, part: Boolean = false): AccessibilityNodeInfo = OnScreen.look(what, part, scroll) ?: run {
        quietly { java.io.File(ctx.getExternalFilesDir(null), "failed.png").outputStream().use { o -> ins.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } }
        throw AssertionError("no \"$what\" on the screen: ${OnScreen.words()}\nSteps:\n${OnScreen.steps.joinToString("\n")}")
    }
    private fun press(what: Int, scroll: Boolean = false) = OnScreen.press(what, find(ctx.getString(what), scroll))

    @Test fun aSynonymAndAGrammarRepairGoIntoTheText() {
        val name = "Writing tools.docx"; OnScreen.steps.clear()
        val uri = ctx.saveToLibrary(name) { o -> Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, "It was a big day."), Para(PStyle.BODY, "He go home."))), name, o) }
        try {
            runBlocking { ctx.prefs.setOnboarded(true); ctx.prefs.addRecent(DocEntry(uri.toString(), name, 8, System.currentTimeMillis())) }
            ActivityScenario.launch(MainActivity::class.java).use {
                assertTrue("the file opens", OnScreen.press(find(name, part = true)))
                assertTrue("the text can be edited", OnScreen.press(find("It was a big day.")))
                assertTrue("the word is selected", find("It was a big day.").performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 9); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 12) }))
                press(R.string.more_actions); press(R.string.thesaurus, scroll = true)
                assertTrue("a synonym can be pressed", OnScreen.press(find("large")))
                find("It was a large day.")
                press(R.string.more_actions); press(R.string.grammar, scroll = true)
                assertTrue("a repair can be pressed", OnScreen.press(find("goes")))
                find(ctx.getString(R.string.grammar_ok)); press(R.string.close)
                find("He goes home.")
            }
        } finally { ctx.deleteLibraryForever(uri) }
    }
}
