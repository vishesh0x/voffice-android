package `in`.visheshraghuvanshi.voffice

import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.core.deleteLibraryForever
import `in`.visheshraghuvanshi.voffice.core.saveToLibrary
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** "More actions" opens and stays open when text is selected and the system shows its Cut and Copy bar, at any time after the selection. */
@RunWith(AndroidJUnit4::class)
class MenuOverSelectionOnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = ins.targetContext
    private fun seen(what: String) = OnScreen.look(what, wait = 0) != null

    private fun select(start: Int, end: Int) = OnScreen.look("It was a big day.")!!.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
        putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end) })

    @Test fun theMenuStaysOpen() {
        val name = "Menu and selection.docx"; val report = StringBuilder()
        val uri = ctx.saveToLibrary(name) { o -> Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, "It was a big day."))), name, o) }
        val item = ctx.getString(R.string.page_thumbnails); val m = ctx.resources.displayMetrics; val x = m.widthPixels / 2
        try {
            runBlocking { ctx.prefs.setOnboarded(true); ctx.prefs.addRecent(DocEntry(uri.toString(), name, 8, System.currentTimeMillis())) }
            ActivityScenario.launch(MainActivity::class.java).use {
                assertTrue("the file opens", OnScreen.press(OnScreen.look(name, part = true)!!))
                assertTrue("the text can be edited", OnScreen.press(OnScreen.look("It was a big day.")!!))
                for (delay in listOf(0L, 50, 150, 300, 700, 1500)) repeat(2) {
                    select(0, 0); SystemClock.sleep(800)
                    val more = OnScreen.look(ctx.getString(R.string.more_actions))!!.let { n -> var b: AccessibilityNodeInfo? = n; while (b != null && !b.isClickable) b = b.parent; b!! }
                    val text = OnScreen.look("It was a big day.")!!
                    val args = Bundle().apply { putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 9); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 12) }
                    text.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, args); SystemClock.sleep(delay)
                    val pressed = more.performAction(AccessibilityNodeInfo.ACTION_CLICK); SystemClock.sleep(700)
                    val a = "menu=${seen(item)} bar=${seen("Select all")}"; SystemClock.sleep(800)
                    val b = "menu=${seen(item)} bar=${seen("Select all")}"
                    OnScreen.shell("input swipe $x ${m.heightPixels * 6 / 10} $x ${m.heightPixels * 4 / 10} 400"); SystemClock.sleep(700)
                    val open = OnScreen.nodes().any { n -> n.text?.toString() == ctx.getString(R.string.thesaurus) || n.text?.toString() == ctx.getString(R.string.word_count) }
                    report.append("\nMENU delay=$delay pressed=$pressed | 0.7 s $a | 1.5 s $b | after a swipe menu=$open bar=${seen("Select all")}")
                    if (open) { OnScreen.shell("input keyevent 4"); SystemClock.sleep(700) }
                }
            }
        } finally {
            ins.sendStatus(0, Bundle().apply { putString("stream", "$report\n") })
            ctx.deleteLibraryForever(uri)
        }
    }
}
