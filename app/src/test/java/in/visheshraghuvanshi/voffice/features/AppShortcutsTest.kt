package `in`.visheshraghuvanshi.voffice.features

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.core.AppShortcuts
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Launcher shortcuts: the actions first (Scan only where the scanner is on), then recent files the app can still open. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppShortcutsTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun actionsThenRecentFiles() {
        val recents = listOf(
            DocEntry("file:///sdcard/old.pdf", "old.pdf", 10, 1),                  // a plain path: not listed
            DocEntry("content://media/external/file/7", "Budget.xlsx", 10, 2),     // the app's own folder: listed
            DocEntry("content://media/external/file/8", "Notes.docx", 10, 3),
        )
        AppShortcuts.update(ctx, scan = false, recents = recents)
        val list = ctx.getSystemService(ShortcutManager::class.java).dynamicShortcuts.sortedBy { it.rank }
        assertEquals(listOf("new", "open"), list.take(2).map { it.id })
        assertTrue(list.none { it.id == "scan" })
        val files = list.drop(2)
        assertTrue(files.isNotEmpty())
        assertEquals("Budget.xlsx", files.first().shortLabel.toString())
        val intent = checkNotNull(files.first().intent) // ShortcutInfo.getIntent() is nullable in the SDK 37 stubs
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertTrue(intent.getBooleanExtra(AppShortcuts.EXTRA_FROM_SHORTCUT, false))
        assertTrue(list.size <= 4)
    }
}
