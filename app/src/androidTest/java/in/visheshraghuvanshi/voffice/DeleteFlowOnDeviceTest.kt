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
import `in`.visheshraghuvanshi.voffice.core.libraryEntries
import `in`.visheshraghuvanshi.voffice.core.quietly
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
    /** Drops the nodes that the test read before: the system keeps them, also when the screen has changed. */
    private fun fresh() { ins.uiAutomation.serviceInfo = ins.uiAutomation.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }
    private fun nodes() = ins.uiAutomation.windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(ins.uiAutomation.rootInActiveWindow) }.flatMap { it.all() }
    private fun words() = nodes().mapNotNull { n -> n.text?.toString() ?: n.contentDescription?.toString() }

    private fun find(what: String, part: Boolean = false, scroll: Boolean = false, wait: Long = 20_000): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + wait; fresh()
        while (true) {
            nodes().firstOrNull { n -> listOf(n.text, n.contentDescription).any { it != null && (it.toString() == what || part && what in it) } }?.let { return it }
            if (SystemClock.uptimeMillis() > end) {
                quietly { java.io.File(ctx.getExternalFilesDir(null), "failed.png").outputStream().use { o -> ins.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } }
                throw AssertionError("no \"$what\" on the screen: ${words()}\nfiles: ${ctx.libraryEntries()}\nin the trash: ${ctx.trashedEntries()}")
            }
            // What is below the edge of the screen has no node yet: a slow swipe up.
            if (scroll) {
                val m = ctx.resources.displayMetrics; val x = m.widthPixels / 2
                ins.uiAutomation.executeShellCommand("input swipe $x ${m.heightPixels * 6 / 10} $x ${m.heightPixels * 4 / 10} 400").close(); SystemClock.sleep(1000)
            }
            fresh()
            SystemClock.sleep(400)
        }
    }

    private fun press(what: Int, scroll: Boolean = false) {
        var n: AccessibilityNodeInfo? = find(ctx.getString(what), scroll = scroll)
        while (n != null && !n.isClickable) n = n.parent
        assertTrue("\"${ctx.getString(what)}\" can be pressed", n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)); SystemClock.sleep(700)
    }

    /** [start] goes to the list and opens the menu of the file. */
    private fun deletedFileIsInTheTrash(name: String, start: () -> Unit) {
        assumeTrue("Android has a trash", Build.VERSION.SDK_INT >= 30)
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

    /** Android 10 has no trash: the app asks first, says that it cannot be undone, and then the file is gone. */
    @Test fun withoutATrashTheAppAsksFirst() {
        assumeTrue("no trash", Build.VERSION.SDK_INT < 30)
        val name = "Scan deleted for good.pdf"
        val uri = ctx.saveToLibrary(name) { it.write("%PDF-1.4".toByteArray()) }
        try {
            runBlocking { ctx.prefs.setOnboarded(true) }
            ActivityScenario.launch(MainActivity::class.java).use {
                press(R.string.scans); press(R.string.more_actions, scroll = true); press(R.string.delete_file)
                find(ctx.getString(R.string.delete_file_title, name))
                assertTrue("still there", ctx.libraryEntries().any { it.uri == uri.toString() })
                press(R.string.delete)
                val end = SystemClock.uptimeMillis() + 10_000
                while (ctx.libraryEntries().any { it.uri == uri.toString() }) { assertTrue("gone", SystemClock.uptimeMillis() < end); SystemClock.sleep(200) }
            }
        } finally { ctx.deleteLibraryForever(uri) }
    }

    @Test fun aScanDeletedOnTheScansTab() = deletedFileIsInTheTrash("Scan deleted here.pdf") { press(R.string.scans); find("deleted here", part = true); press(R.string.more_actions, scroll = true) }
}
