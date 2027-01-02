package `in`.visheshraghuvanshi.voffice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue

/** What is on the screen of the device, read and pressed as a screen reader does it. */
internal object OnScreen {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = ins.targetContext

    /** Drops the nodes that the test read before: the system keeps them, also when the screen has changed. */
    fun fresh() { ins.uiAutomation.serviceInfo = ins.uiAutomation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }

    fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    private fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> = sequence { yield(this@all); for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.all()) } }
    fun nodes() = ins.uiAutomation.windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(ins.uiAutomation.rootInActiveWindow) }.flatMap { it.all() }
    fun words() = nodes().mapNotNull { n -> n.text?.toString() ?: n.contentDescription?.toString() }

    /** What was open after each step of the test: a failed test on GitHub gives only its text, so the text must show the cause. */
    val steps = mutableListOf<String>()
    private fun note(step: String) {
        steps += "$step -> " + ins.uiAutomation.windows.joinToString("; ") { w ->
            val r = android.graphics.Rect().also(w::getBoundsInScreen)
            "${w.layer}${if (w.isFocused) " focus" else ""} ${r.toShortString()} ${w.root?.all()?.mapNotNull { it.text ?: it.contentDescription }?.take(2)?.toList()}"
        }
    }

    /** The first node with [what] as its text or description, or null when there is none after [wait] ms. */
    fun look(what: String, part: Boolean = false, scroll: Boolean = false, wait: Long = 20_000): AccessibilityNodeInfo? {
        val end = SystemClock.uptimeMillis() + wait; fresh()
        while (true) {
            nodes().firstOrNull { n -> listOf(n.text, n.contentDescription).any { it != null && (it.toString() == what || part && what in it) } }?.let { return it }
            if (SystemClock.uptimeMillis() > end) return null
            // What is below the edge of the screen has no node yet. The lists scroll by their own action, as a screen reader does it:
            // on the Android 10 emulator, a swipe of the "input" command can close an open menu.
            if (scroll) {
                val lists = nodes().filter { AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD in it.actionList }
                if (steps.size < 12) note("before a scroll (${lists.size} lists) for \"$what\"")
                lists.forEach { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }; SystemClock.sleep(600)
            }
            SystemClock.sleep(400); fresh()
        }
    }

    fun press(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        val name = node.text ?: node.contentDescription
        fresh(); note("before \"$name\"")
        return (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)).also { SystemClock.sleep(700); fresh(); note("after \"$name\"") }
    }

    fun press(what: Int, node: AccessibilityNodeInfo) = assertTrue("\"${ctx.getString(what)}\" can be pressed", press(node))
}
