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
    private fun find(what: String, part: Boolean = false, scroll: Boolean = false): AccessibilityNodeInfo = OnScreen.look(what, part, scroll) ?: run {
        quietly { java.io.File(ctx.getExternalFilesDir(null), "failed.png").outputStream().use { o -> ins.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o) } }
        throw AssertionError("no \"$what\" on the screen: ${OnScreen.words()}\nfiles: ${ctx.libraryEntries()}\nin the trash: ${ctx.trashedEntries()}")
    }

    private fun press(what: Int, scroll: Boolean = false) = OnScreen.press(what, find(ctx.getString(what), scroll = scroll))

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
