package `in`.visheshraghuvanshi.voffice.features

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.core.isLibraryUri
import `in`.visheshraghuvanshi.voffice.ui.ScanEditScreen
import `in`.visheshraghuvanshi.voffice.ui.ScanPage
import `in`.visheshraghuvanshi.voffice.ui.ScanViewModel
import `in`.visheshraghuvanshi.voffice.ui.removeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** What a delete says and does. Trash and restore themselves are in the emulator test, with Android's own file store. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1600dp")
class DeleteTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun onlyTheAppsOwnFilesAreDeleted() {
        for (own in listOf("content://media/external_primary/file/12", "content://media/external/file/7")) assertTrue(own, isLibraryUri(own))
        for (other in listOf("content://media/external/images/media/12", "content://media/picker/0/com.android.providers.media.photopicker/media/1000",
            "content://com.android.providers.media.documents/document/document%3A12", "file:///data/a.pdf", "content://media/external_primary/file/12/x")) assertFalse(other, isLibraryUri(other))
    }

    @Test fun theMenuSaysWhatTheDeleteDoes() {
        rule.setContent {
            androidx.compose.foundation.layout.Column {
                Text(removeLabel(DocEntry("content://media/external_primary/file/12", "Scan.pdf", 1, 1)))
                Text(removeLabel(DocEntry("content://com.example.files/12", "Letter.pdf", 1, 1)))
            }
        }
        rule.onNodeWithText(ctx.getString(R.string.delete_file)).assertIsDisplayed()
        rule.onNodeWithText(ctx.getString(R.string.remove_from_recents)).assertIsDisplayed()
    }

    @Test fun theLastPageOfAScanAsksFirst() {
        val f = File(ctx.cacheDir, "one.jpg").apply { outputStream().use { Bitmap.createBitmap(90, 120, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        val vm = ScanViewModel(); vm.pages.add(ScanPage(f))
        var left = 0
        rule.setContent { ScanEditScreen(vm, {}, { left++ }, {}) }
        rule.onNodeWithText(ctx.getString(R.string.delete_page)).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, vm.pages.size)
        rule.onNodeWithText(ctx.getString(R.string.cancel)).performClick()
        rule.waitForIdle()
        assertTrue(f.exists())
        rule.onNodeWithText(ctx.getString(R.string.delete_page)).performScrollTo().performClick()
        rule.onNode(hasText(ctx.getString(R.string.discard))).performClick()
        rule.waitForIdle()
        assertEquals(0, vm.pages.size); assertFalse(f.exists()); assertEquals(1, left)
    }
}
