package `in`.visheshraghuvanshi.voffice.shots

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.core.Kind
import `in`.visheshraghuvanshi.voffice.ui.Stamps
import `in`.visheshraghuvanshi.voffice.ui.StampPlace
import `in`.visheshraghuvanshi.voffice.ui.StarredStrip
import `in`.visheshraghuvanshi.voffice.ui.Tool
import `in`.visheshraghuvanshi.voffice.ui.ToolScreen
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import `in`.visheshraghuvanshi.voffice.ui.exportFile
import `in`.visheshraghuvanshi.voffice.ui.stickerOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The stickers on the pictures of files and the stamp when work is done, as on the desktop. */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class StickersTest : ScreenTestBase() {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun str(id: Int) = ctx.getString(id)
    @After fun clear() { Stamps.last = null }

    @Test fun eachKindHasItsSticker() {
        fun word(k: Kind, n: String) = str(stickerOf(k, n).word)
        assertEquals("DOC", word(Kind.DOC, "Letter.docx")); assertEquals("TEXT", word(Kind.DOC, "notes.MD")); assertEquals("DOC", word(Kind.DOC, "txt"))
        assertEquals("SHEET", word(Kind.SHEET, "a.csv")); assertEquals("SLIDES", word(Kind.SLIDES, "a.pptx"))
        assertEquals("PDF", word(Kind.PDF, "a.pdf")); assertEquals("PIC", word(Kind.IMAGE, "a.png"))
    }

    /** Every file on Home has one, also in dark mode, and a screen reader does not say it: the row says the kind in words. */
    @Test fun homeHasStickers() { withRecents(); open(null); check() }
    @Test fun homeHasStickersDark() { withRecents(); open(null, dark = true); check() }
    @Test @Config(qualifiers = "w1280dp-h800dp-land-mdpi") fun homeHasStickersOnATablet() { withRecents(); open(null); check() }
    private fun check() {
        assertTrue(rule.onAllNodes(hasTestTag("sticker"), useUnmergedTree = true).fetchSemanticsNodes().size >= 3)
        rule.onAllNodes(hasText("SLIDES")).assertCountEquals(0)
    }

    @Test fun stickersOnStarredFiles() {
        val l = listOf("a.pdf", "b.docx", "c.xlsx").map { DocEntry("file:///none/$it", it, 1, 1) }
        shot("starred") { StarredStrip(l, {}, {}) }
        assertTrue(rule.onAllNodes(hasTestTag("sticker"), useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
    }

    /** The stamp lands in the window where the work was done, and goes away by itself. */
    @Test fun aStampLandsAndGoes() {
        var here: android.content.Context? = null
        shot("stamp-place") { here = androidx.compose.ui.platform.LocalContext.current; Box(Modifier.fillMaxSize()) { StampPlace(Modifier.align(Alignment.BottomCenter)) } }
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { Stamps.land(ctx, R.string.stamp_saved) }   // of another window
        rule.mainClock.advanceTimeBy(400); stamps(0)
        rule.runOnUiThread { Stamps.land(here!!, R.string.stamp_saved) }
        rule.mainClock.advanceTimeBy(400); stamps(1)
        rule.mainClock.advanceTimeBy(4_000); stamps(0)
        assertNull(Stamps.last)
    }
    private fun stamps(n: Int) = rule.onAllNodes(hasTestTag("stamp"), useUnmergedTree = true).assertCountEquals(n)

    @Test fun anExportAndACopyAreStamped() = kotlinx.coroutines.runBlocking {
        val f = java.io.File(ctx.filesDir, "stamp.pdf").apply { writeText("") }
        kotlinx.coroutines.coroutineScope { exportFile(ctx, Uri.fromFile(f), str(R.string.pdf_exported), {}) { it.write(1) } }
        assertEquals(R.string.stamp_exported, Stamps.last?.word)
        kotlinx.coroutines.coroutineScope { exportFile(ctx, Uri.fromFile(f), str(R.string.saved), {}) { it.write(1) } }
        assertEquals(R.string.stamp_saved, Stamps.last?.word)
    }

    @Test fun aSmallerPdfHasAStamp() {
        shot("tool-compress") { ToolScreen(Tool.OPTIMIZE, Uri.fromFile(copyOf("letter.pdf")), {}, {}) }
        assertNull(Stamps.last)
        rule.onAllNodes(hasText(str(Tool.OPTIMIZE.title)) and hasClickAction()).onFirst().performScrollTo().performClick(); settle(30)
        assertEquals(R.string.stamp_smaller, Stamps.last?.word)
    }

    /** The first save of a new document is stamped. */
    @Test fun aNewDocumentIsStamped() {
        shot("stamp-doc") { WordScreen(null, {}, {}, template = "letter") }
        assertNull(Stamps.last)
        rule.onNodeWithText(str(R.string.save)).performClick(); settle(5)
        rule.onAllNodes(hasText(str(R.string.save)) and hasClickAction()).onLast().performClick(); settle(20)
        assertEquals(R.string.stamp_saved, Stamps.last?.word)
    }
}
