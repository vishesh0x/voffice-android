package `in`.visheshraghuvanshi.voffice

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.core.deleteLibraryForever
import `in`.visheshraghuvanshi.voffice.core.saveToLibrary
import `in`.visheshraghuvanshi.voffice.core.trashedEntries
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Deletes a scan with the app's own menus, as a person does, and looks for it on the Trash screen. */
@RunWith(AndroidJUnit4::class)
class DeleteFlowOnDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = ins.targetContext

    private fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> = sequence { yield(this@all); for (i in 0 until childCount) getChild(i)?.let { yieldAll(it.all()) } }
    private fun nodes() = ins.uiAutomation.windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(ins.uiAutomation.rootInActiveWindow) }.flatMap { it.all() }
    private fun words() = nodes().mapNotNull { n -> n.text?.toString() ?: n.contentDescription?.toString() }

    private fun find(what: String, part: Boolean = false, wait: Long = 20_000): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + wait
        while (true) {
            nodes().firstOrNull { n -> listOf(n.text, n.contentDescription).any { it != null && (it.toString() == what || part && what in it) } }?.let { return it }
            if (SystemClock.uptimeMillis() > end) throw AssertionError("no \"$what\" on the screen: ${words()}\nin the trash: ${ctx.trashedEntries()}")
            SystemClock.sleep(200)
        }
    }

    private fun press(what: Int, part: Boolean = false) {
        var n: AccessibilityNodeInfo? = find(ctx.getString(what), part)
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("\"${ctx.getString(what)}\" can be pressed", n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)); SystemClock.sleep(700)
    }

    /** [start] goes to the list and opens the menu of the file. */
    private fun deletedFileIsInTheTrash(name: String, start: () -> Unit) {
        assumeTrue("Android has a trash", Build.VERSION.SDK_INT >= 30)
        ins.uiAutomation.serviceInfo = ins.uiAutomation.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
        val uri = ctx.saveToLibrary(name) { it.write("%PDF-1.4".toByteArray()) }
        try {
            runBlocking { ctx.prefs.setOnboarded(true); ctx.prefs.addRecent(DocEntry(uri.toString(), name, 8, System.currentTimeMillis())) }
            ActivityScenario.launch(MainActivity::class.java).use {
                start()
                press(R.string.delete_file)
                find(ctx.getString(R.string.moved_to_trash, name))
                press(R.string.files)
                press(R.string.trash)
                find(ctx.getString(R.string.trash_intro))
                find(name)
                press(R.string.restore)
                find(ctx.getString(R.string.restored_file, name))
                find(ctx.getString(R.string.trash_empty))
            }
        } finally { ctx.deleteLibraryForever(uri) }
    }

    @Test fun aScanDeletedOnTheScansTab() = deletedFileIsInTheTrash("Scan deleted here.pdf") { press(R.string.scans); find("deleted here", part = true); press(R.string.more_actions) }
}
