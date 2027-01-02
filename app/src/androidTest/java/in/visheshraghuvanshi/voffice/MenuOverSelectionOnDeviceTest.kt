package `in`.visheshraghuvanshi.voffice

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.InputDevice
import android.view.MotionEvent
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

/** "More actions" opens and stays open when text is selected and the system shows its Cut and Copy bar: pressed by a screen reader and by a finger. */
@RunWith(AndroidJUnit4::class)
class MenuOverSelectionOnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = ins.targetContext
    private val line = "It was a big day."
    private val items by lazy { listOf(R.string.page_thumbnails, R.string.pages_side_by_side, R.string.bookmarks_list, R.string.ruler, R.string.gridlines, R.string.word_count, R.string.track_changes,
        R.string.compare_documents, R.string.spelling, R.string.thesaurus, R.string.grammar, R.string.mark_spelling_mistakes).map { ctx.getString(it) }.toSet() }
    private val report = StringBuilder()

    private fun touch(x: Int, y: Int, ms: Long) {
        val t = SystemClock.uptimeMillis()
        fun send(action: Int) = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0).let { e -> e.source = InputDevice.SOURCE_TOUCHSCREEN; ins.uiAutomation.injectInputEvent(e, true); e.recycle() }
        send(MotionEvent.ACTION_DOWN); SystemClock.sleep(ms); send(MotionEvent.ACTION_UP)
    }
    /** A press with no notes: [OnScreen.press] reads all windows first, and that time can hide the fault. */
    private fun click(node: AccessibilityNodeInfo): Boolean { var n: AccessibilityNodeInfo? = node; while (n != null && !n.isClickable) n = n.parent; return n!!.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
    private fun AccessibilityNodeInfo.box() = Rect().also(::getBoundsInScreen)

    /** M = a menu item is on the screen, B = the Cut and Copy bar, - = none of them. */
    private fun state(): String { OnScreen.fresh(); val w = OnScreen.words(); return (if (w.any { it in items }) "M" else "") + (if ("Select all" in w) "B" else "") + (if (w.none { it in items || it == "Select all" }) "-" else "") }

    private fun once(name: String, finger: Boolean, delay: Long): Boolean {
        var good = false
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue("the file opens", click(OnScreen.look(name, part = true)!!)); SystemClock.sleep(700)
            val text = OnScreen.look(line)!!
            if (finger) {
                val b = text.box(); touch(b.left + 20, b.centerY(), 60); SystemClock.sleep(900)
                val c = OnScreen.look(line)!!.box(); touch(c.left + 20, c.centerY(), 700)
            } else {
                click(text); SystemClock.sleep(700)
                OnScreen.look(line)!!.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
                    putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 9); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 12) })
            }
            SystemClock.sleep(delay)
            val more = OnScreen.look(ctx.getString(R.string.more_actions))!!; val before = if (finger) state() else "?"
            val t = SystemClock.uptimeMillis()
            if (finger) more.box().let { touch(it.centerX(), it.centerY(), 60) } else click(more)
            val states = (1..14).joinToString(" ") { SystemClock.sleep(120); state() }; val took = SystemClock.uptimeMillis() - t
            val m = ctx.resources.displayMetrics; val x = m.widthPixels / 2
            OnScreen.shell("input swipe $x ${m.heightPixels * 6 / 10} $x ${m.heightPixels * 4 / 10} 400"); SystemClock.sleep(600)
            val after = state(); good = "M" in after
            report.append("\nMENU ${if (finger) "finger" else "reader"} delay=$delay before=$before | $states ($took ms) | after a swipe $after")
            if (!good) {
                report.append("\nWINDOWS " + ins.uiAutomation.windows.joinToString("; ") { w -> val r = Rect().also(w::getBoundsInScreen); "${w.layer} ${w.type} focus=${w.isFocused} ${r.toShortString()}" })
                val shot = ins.uiAutomation.takeScreenshot(); val small = Bitmap.createScaledBitmap(shot.copy(Bitmap.Config.ARGB_8888, false), 240, 240 * shot.height / shot.width, true)
                val bytes = java.io.ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 45, it) }.toByteArray()
                Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(900).forEach { report.append("\nSHOT $it") }; report.append("\nSHOT end")
            }
        }
        return good
    }

    @Test fun theMenuStaysOpen() {
        val name = "Menu and selection.docx"; val bad = mutableListOf<String>()
        val uri = ctx.saveToLibrary(name) { o -> Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, line), Para(PStyle.BODY, "He go home."))), name, o) }
        try {
            runBlocking { ctx.prefs.setOnboarded(true); ctx.prefs.addRecent(DocEntry(uri.toString(), name, 8, System.currentTimeMillis())) }
            for (finger in listOf(false, true)) for (delay in if (finger) listOf(0L, 300, 1000) else listOf(0L, 0, 100, 300, 1000)) repeat(2) { if (!once(name, finger, delay)) bad += "finger=$finger delay=$delay" }
        } finally {
            ins.sendStatus(0, Bundle().apply { putString("stream", "$report\n") })
            ctx.deleteLibraryForever(uri)
        }
        assertTrue("the menu was closed: $bad", bad.isEmpty())
    }
}
