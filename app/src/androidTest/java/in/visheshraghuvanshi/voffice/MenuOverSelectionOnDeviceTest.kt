package `in`.visheshraghuvanshi.voffice

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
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
import org.junit.Test
import org.junit.runner.RunWith

/** A measurement, for a short time only: does "More actions" stay open over a selection, when a finger or the "input" command scrolls it? It records and never fails. */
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

    /** A finger that moves up: many small moves, 16 ms apart. */
    private fun drag(x: Int, from: Int, to: Int) {
        val t = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float) = MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, x.toFloat(), y, 0).let { e -> e.source = InputDevice.SOURCE_TOUCHSCREEN; ins.uiAutomation.injectInputEvent(e, true); e.recycle() }
        send(MotionEvent.ACTION_DOWN, from.toFloat())
        for (i in 1..25) { SystemClock.sleep(16); send(MotionEvent.ACTION_MOVE, from + (to - from) * i / 25f) }
        send(MotionEvent.ACTION_UP, to.toFloat())
    }
    /** Where the word "big" is on the screen. */
    private fun word(node: AccessibilityNodeInfo): Rect {
        val key = AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        node.refreshWithExtraData(key, Bundle().apply { putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 9); putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, 3) })
        @Suppress("DEPRECATION") val r = node.extras.getParcelableArray(key)?.filterIsInstance<android.graphics.RectF>().orEmpty()
        return Rect().also { o -> r.forEach { f -> val i = Rect(); f.roundOut(i); o.union(i) } }
    }

    private fun once(name: String, finger: Boolean) {
        ActivityScenario.launch(MainActivity::class.java).use {
            click(OnScreen.look(name, part = true)!!); SystemClock.sleep(700)
            click(OnScreen.look(line)!!); SystemClock.sleep(900)
            val text = OnScreen.look(line)!!; val at = word(text)
            if (finger) touch(at.centerX(), at.centerY(), 900)
            else text.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply { putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, 9); putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, 12) })
            SystemClock.sleep(1000)
            OnScreen.fresh(); val now = OnScreen.look(line, wait = 0); val before = "${state()} ${now?.textSelectionStart}-${now?.textSelectionEnd}"
            val more = OnScreen.look(ctx.getString(R.string.more_actions))!!
            fun open() { if (finger) more.box().let { touch(it.centerX(), it.centerY(), 60) } else click(more) }
            open(); SystemClock.sleep(900); val opened = state()
            val m = ctx.resources.displayMetrics; val x = m.widthPixels / 2; val y = m.heightPixels * 6 / 10
            val under = OnScreen.nodes().filter { n -> n.text != null && n.text.toString() in items }.map { it.text.toString() to it.box() }.minByOrNull { kotlin.math.abs(it.second.centerY() - y) }?.first
            var scrolls = ""
            for (i in 1..4) {
                if (finger) drag(x, y, m.heightPixels * 4 / 10) else OnScreen.shell("input swipe $x $y $x ${m.heightPixels * 4 / 10} 400")
                SystemClock.sleep(500); val s = state(); scrolls += " $s"
                if ("M" !in s) break
            }
            report.append("\nMENU ${if (finger) "finger" else "input"} word=${at.toShortString()} before=$before opened=$opened under=$under scrolls=$scrolls")
            if ("M" !in scrolls.takeLast(2)) {   // closed: which entry did the touch press? The entries that are on say so.
                click(OnScreen.look(ctx.getString(R.string.more_actions))!!); SystemClock.sleep(900); OnScreen.fresh()
                report.append(" | on now: " + OnScreen.nodes().filter { it.isChecked || it.contentDescription?.toString() == ctx.getString(R.string.on) }.map { n -> var q: AccessibilityNodeInfo? = n; while (q != null && !q.isClickable) q = q.parent
                    "${n.text ?: n.contentDescription} at ${n.box().centerY()} in ${q?.text ?: q?.contentDescription}" } + " all: " + OnScreen.nodes().filter { n -> n.text?.toString() in items }.map { "${it.text}@${it.box().centerY()}" })
            }
        }
    }

    @Test fun theMenuStaysOpen() {
        val name = "Menu and selection.docx"
        val uri = ctx.saveToLibrary(name) { o -> Formats.writeDoc(DocModel(listOf(Para(PStyle.BODY, line), Para(PStyle.BODY, "He go home."))), name, o) }
        try {
            runBlocking { ctx.prefs.setOnboarded(true); ctx.prefs.addRecent(DocEntry(uri.toString(), name, 8, System.currentTimeMillis())) }
            repeat(12) { for (finger in listOf(true, false)) try { once(name, finger) } catch (e: Exception) { report.append("\nMENU no result: $e") } }
        } finally {
            ins.sendStatus(0, Bundle().apply { putString("stream", "$report\n") })
            ctx.deleteLibraryForever(uri)
        }
    }
}
