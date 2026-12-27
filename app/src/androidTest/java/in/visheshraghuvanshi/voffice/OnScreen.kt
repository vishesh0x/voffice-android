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

    /** The first node with [what] as its text or description, or null when there is none after [wait] ms. */
    fun look(what: String, part: Boolean = false, scroll: Boolean = false, wait: Long = 20_000): AccessibilityNodeInfo? {
        val end = SystemClock.uptimeMillis() + wait; fresh()
        while (true) {
            nodes().firstOrNull { n -> listOf(n.text, n.contentDescription).any { it != null && (it.toString() == what || part && what in it) } }?.let { return it }
            if (SystemClock.uptimeMillis() > end) return null
            // What is below the edge of the screen has no node yet: a slow swipe up.
            if (scroll) {
                val m = ctx.resources.displayMetrics; val x = m.widthPixels / 2
                shell("input swipe $x ${m.heightPixels * 6 / 10} $x ${m.heightPixels * 4 / 10} 400"); SystemClock.sleep(1000)
            }
            SystemClock.sleep(400); fresh()
        }
    }

    fun press(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        return n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK).also { SystemClock.sleep(700) }
    }

    fun press(what: Int, node: AccessibilityNodeInfo) = assertTrue("\"${ctx.getString(what)}\" can be pressed", press(node))
}
