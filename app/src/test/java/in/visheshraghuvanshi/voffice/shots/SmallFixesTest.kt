package `in`.visheshraghuvanshi.voffice.shots

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import `in`.visheshraghuvanshi.voffice.ui.RedactScreen
import `in`.visheshraghuvanshi.voffice.ui.ObjectOverlay
import `in`.visheshraghuvanshi.voffice.office.SObject
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.swipe
import `in`.visheshraghuvanshi.voffice.ui.rememberLeaveGuard
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import `in`.visheshraghuvanshi.voffice.ui.ViewZoom
import `in`.visheshraghuvanshi.voffice.ui.ZoomState
import `in`.visheshraghuvanshi.voffice.ui.zoomGestures
import org.junit.Assert.assertTrue
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.failureText
import `in`.visheshraghuvanshi.voffice.core.openFailure
import `in`.visheshraghuvanshi.voffice.ui.SheetScreen
import `in`.visheshraghuvanshi.voffice.ui.exportFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Small faults found in the rounds of checks: each test holds one fix. */
class SmallFixesTest : ScreenTestBase() {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    /** An export to a place that refuses it says so; it does not stop the app. A good export writes the file and says it is saved. */
    @Test fun exportsSayWhenTheyFail() = runBlocking {
        val said = ArrayList<String>()
        exportFile(ctx, Uri.parse("content://no.such.provider/doc.pdf"), "done", { said += it }) { it.write(1) }.join()
        val f = File(ctx.filesDir, "export-${System.nanoTime()}.bin")
        exportFile(ctx, Uri.fromFile(f), "done", { said += it }) { it.write(byteArrayOf(1, 2, 3)) }.join()
        exportFile(ctx, Uri.fromFile(f), "done", { said += it }) { throw java.io.IOException("disk full") }.join()
        assertEquals(listOf(ctx.getString(R.string.export_failed), "done", ctx.getString(R.string.export_failed)), said)
        assertArrayEquals(byteArrayOf(1, 2, 3), f.readBytes())         // a failed write leaves the old file as it was
    }

    /** Messages from the file readers are given in the app's language: the size limit has its own message, the rest the screen's. */
    @Test fun openErrorsAreTranslated() = runBlocking {
        RuntimeEnvironment.setQualifiers("+de")
        val u = Uri.parse("content://x/y")
        val big = java.io.IOException("This file is too large to open")
        assertEquals(ctx.getString(R.string.file_too_big_for_device), ctx.openFailure(u, big, "fallback"))
        val damaged = runCatching { `in`.visheshraghuvanshi.voffice.office.Formats.readDoc(ByteArray(64).inputStream(), "docx") }.exceptionOrNull()!!
        // The core says what kind of failure it is (64 zero bytes are not a .docx), and that kind has a German message.
        assertEquals(ctx.getString(R.string.file_wrong_type), ctx.openFailure(u, damaged, "fallback"))
        assertEquals("fallback", ctx.openFailure(u, IllegalStateException("internal detail"), "fallback"))
    }

    /** A new sheet is named in the app's language. */
    @Test fun newFilesAreNamedInTheAppLanguage() {
        RuntimeEnvironment.setQualifiers("+de")
        shot("new-sheet-de") { SheetScreen(null, onBack = {}) }
        settle(10)
        assertEquals(1, rule.onAllNodes(hasText("Unbenannt.xlsx")).fetchSemanticsNodes().size)
    }

    /** A slow pinch (many small steps) zooms. Before the fix each step of about 1 % was snapped back to 100 %. */
    @Test fun slowPinchZooms() {
        val z = ViewZoom()
        rule.setContent { Box(Modifier.fillMaxSize().testTag("zoom").zoomGestures(z)) }
        rule.onNodeWithTag("zoom").performTouchInput {
            pinch(center - Offset(100f, 0f), center - Offset(130f, 0f), center + Offset(100f, 0f), center + Offset(130f, 0f), durationMillis = 2000)
        }
        settle(3)
        assertTrue("zoom is ${z.value}", z.value > 1.2f)
    }

    /** A PDF tool that can't open its file shows its error page in the app's language; it does not spin for ever. */
    @Test fun pdfToolOpenErrorIsShown() {
        RuntimeEnvironment.setQualifiers("+de")
        shot("redact-missing-de") { RedactScreen(Uri.fromFile(File(ctx.filesDir, "none.pdf")), onBack = {}, onSaved = {}) }
        settle(20)
        assertEquals(1, rule.onAllNodes(hasText(ctx.getString(R.string.cant_redact))).fetchSemanticsNodes().size)
    }

    /** Tool, scan and merge failures show plain words: no file paths, and no English text when the app is in another language. */
    @Test fun failureTextHidesRawMessages() {
        val path = java.io.IOException("Can’t write content://media/external/file/12")
        assertEquals("fallback", ctx.failureText(path, "fallback"))
        assertEquals("Pick a page range", ctx.failureText(IllegalArgumentException("Pick a page range"), "fallback"))
        RuntimeEnvironment.setQualifiers("+de")
        assertEquals("fallback", ctx.failureText(IllegalArgumentException("Pick a page range"), "fallback"))
        assertEquals(ctx.getString(R.string.file_moved_or_deleted), ctx.failureText(java.io.FileNotFoundException("x"), "fallback"))
    }

    /** A wide photo on a tall screen, zoomed: it pans from side to side to its edges, and never up or down into the empty bands. */
    @Test fun zoomedPhotoStaysOnScreen() {
        val z = ZoomState().apply { boxW = 1000f; boxH = 2000f; fitW = 1000f; fitH = 500f; panY = true }
        z.zoomTo(2f)
        z.panBy(5000f, 5000f)
        assertEquals(500f, z.offsetX, 0.01f)
        assertEquals(0f, z.offsetY, 0.01f)
        z.zoomTo(5f); z.panBy(0f, 5000f)
        assertEquals(250f, z.offsetY, 0.01f)                           // 500 × 5 = 2500 high: 250 above and below the screen
    }

    /** The PDF tools ask before marks that are not saved are left; with nothing to lose they leave at once. */
    @Test fun unsavedMarksAskBeforeLeaving() {
        var left = 0
        var dirty by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent { val leave = rememberLeaveGuard(dirty) { left++ }; Button(onClick = leave) { Text("back") } }
        rule.onNodeWithText("back").performClick(); rule.waitForIdle()
        assertEquals(0, left)
        rule.onNodeWithText(ctx.getString(R.string.keep_editing)).performClick(); rule.waitForIdle()
        assertEquals(0, left)
        rule.onNodeWithText("back").performClick(); rule.waitForIdle()
        rule.onNodeWithText(ctx.getString(R.string.discard)).performClick(); rule.waitForIdle()
        assertEquals(1, left)
        dirty = false; rule.waitForIdle()
        rule.onNodeWithText("back").performClick(); rule.waitForIdle()
        assertEquals(2, left)
    }

    /** Dragging a slide object's corner makes it larger, and dragging the object moves it: the end of the drag keeps the new size. */
    @Test fun slideObjectResizeIsKept() {
        val got = ArrayList<FloatArray>()
        val o = SObject(1, "rect", 0.1f, 0.1f, 0.2f, 0.2f, null, 1f)
        rule.setContent {
            ObjectOverlay(listOf(o), selected = 1, onSelect = {}, onMoved = { _, x, y, w, h -> got += floatArrayOf(x, y, w, h) }, modifier = Modifier.size(400.dp, 300.dp))
        }
        rule.waitForIdle()
        // The corner handle sits at the object's bottom-right corner (plus 10 dp): 0.3 × 400 dp and 0.3 × 300 dp from the top left.
        val d = ctx.resources.displayMetrics.density
        val corner = Offset((0.3f * 400 + 10) * d, (0.3f * 300 + 10) * d)
        rule.onRoot().performTouchInput { swipe(corner, corner + Offset(80 * d, 60 * d), 600) }
        rule.waitForIdle()
        assertTrue("no change reported", got.isNotEmpty())
        assertTrue("width is ${got.last()[2]}", got.last()[2] > 0.35f)
    }
}
