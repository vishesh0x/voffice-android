package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.ui.test.*
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import `in`.visheshraghuvanshi.voffice.core.PdfSource
import `in`.visheshraghuvanshi.voffice.ui.WordScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Large generated files open in the editor and stay quick to type in; PDF pages never ask for a bitmap that is too large. */
class LargeFilesTest : ScreenTestBase() {
    private fun file(name: String, text: String): android.net.Uri {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = java.io.File(ctx.filesDir, "large-${System.nanoTime()}-$name"); f.writeText(text); return android.net.Uri.fromFile(f)
    }
    private fun waitFor(text: String) {
        repeat(150) { if (rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()) return; settle(1) }
        val seen = rule.onAllNodes(androidx.compose.ui.test.hasText("word", substring = true)).fetchSemanticsNodes().map { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null } }
        throw AssertionError("'$text' did not show; seen $seen")
    }

    /** A 100,000-line text file opens, shows its first lines and its word count, and typing in it stays quick.
     *  On a phone the word count is in More > Word count, not in the bar (since 2026-12-22), so it is read there. */
    @Test fun aLargeTextFileOpensAndTyping() {
        val u = file("log.txt", buildString { for (i in 0 until 100_000) append("Entry ").append(i).append(" in a long text file.\n") })
        shot("large-txt") { WordScreen(u, onBack = {}, onOpenSaved = {}) }
        waitFor("Entry 0 in a long text file.")
        val start = System.nanoTime()
        val field = rule.onAllNodes(hasSetTextAction()).onFirst()
        field.performTextInput(" new "); repeat(19) { field.performTextInput("x"); rule.waitForIdle(); rule.mainClock.advanceTimeBy(50) }
        settle(10)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("20 keys took $ms ms", ms < 20_000)
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        rule.onNodeWithContentDescription(ctx.getString(`in`.visheshraghuvanshi.voffice.R.string.more_actions)).performClick(); settle(5)
        rule.onNodeWithText(ctx.getString(`in`.visheshraghuvanshi.voffice.R.string.word_count)).performScrollTo().performClick(); settle(5)
        waitFor("700,001")
    }

    /** A text file that is one 2 MB line opens as many short paragraphs instead of one huge field. */
    @Test fun aSingleHugeLineOpens() {
        val u = file("one.txt", buildString { var i = 0; append("Start "); while (length < 2_000_000) append("w").append(i++).append(' ') })
        shot("large-line") { WordScreen(u, onBack = {}, onOpenSaved = {}) }
        waitFor("Start w0 w1")
    }

    /** Page bitmaps stay under the pixel limit (tall pages, wide screens) and keep the page's shape. */
    @Test fun pageBitmapsAreCapped() {
        assertEquals(1080 to 1528, PdfSource.fit(1080, 595, 842, 8_000_000))           // a normal page is not changed
        val (w, h) = PdfSource.fit(3800, 595, 842, 8_000_000)                         // a wide landscape screen
        assertTrue(w.toLong() * h <= 8_000_000 && w < 3800); assertEquals(842f / 595, h.toFloat() / w, 0.01f)
        val (w2, h2) = PdfSource.fit(1440, 100, 20_000, 4_000_000)                    // a very tall page
        assertTrue(w2.toLong() * h2 <= 4_000_000)
        assertEquals(1_000_000, PdfSource.maxPixelsFor(16_000_000))                   // a small heap still gets a usable page
        assertEquals(8_000_000, PdfSource.maxPixelsFor(1_000_000_000))
    }

    private fun photo(w: Int, h: Int): ByteArray {
        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).apply { drawColor(android.graphics.Color.rgb(40, 120, 200)); drawCircle(w / 2f, h / 2f, h / 3f, android.graphics.Paint().apply { color = android.graphics.Color.YELLOW }) }
        return java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it); b.recycle() }.toByteArray()
    }

    /** A 6000 x 4000 photo is decoded at most 1600 px wide for the screen (about 10 MB, not 96 MB). */
    @Test fun aLargePhotoIsDecodedSmaller() {
        val bm = `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(photo(6000, 4000), 1600)!!
        assertTrue("${bm.width} x ${bm.height}", bm.width <= 1600 && bm.height <= 1600 && bm.width >= 1000)
        assertEquals(1.5f, bm.width.toFloat() / bm.height, 0.02f)
        assertEquals(null, `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(ByteArray(100), 1600))
    }

    /** A document with a large photo opens and shows the picture. */
    @Test fun aDocumentWithALargePhotoOpens() {
        val m = `in`.visheshraghuvanshi.voffice.office.DocModel(listOf(
            `in`.visheshraghuvanshi.voffice.office.Para(`in`.visheshraghuvanshi.voffice.office.PStyle.BODY, "Before the photo"),
            `in`.visheshraghuvanshi.voffice.office.Para().also { it.image = `in`.visheshraghuvanshi.voffice.office.ImageBlock(photo(6000, 4000), "jpeg", 6000, 4000, 1f) }))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val f = java.io.File(ctx.filesDir, "photo-${System.nanoTime()}.docx"); f.outputStream().use { `in`.visheshraghuvanshi.voffice.office.Formats.writeDoc(m, f.name, it) }
        shot("large-photo-doc") { WordScreen(android.net.Uri.fromFile(f), onBack = {}, onOpenSaved = {}) }
        waitFor("Before the photo")
        repeat(100) { if (rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Picture")).fetchSemanticsNodes().isNotEmpty()) return; settle(1) }
        throw AssertionError("the picture did not show")
    }

    /** Find for one letter in a 100,000-line document answers with "More than 10000 matches" and does not stop the screen. */
    @Test fun findInALongDocument() {
        val m = `in`.visheshraghuvanshi.voffice.office.Formats.readDoc(buildString { for (i in 0 until 100_000) append("Entry ").append(i).append(" in a long text file.\n") }.byteInputStream(), "txt")
        shot("large-find") { `in`.visheshraghuvanshi.voffice.ui.FindBar(m, onJump = { _, _, _ -> }, onChanged = {}, onClose = {}) }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("e")
        waitFor("More than 10000 matches")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("ntry 99999 ")
        waitFor("1 match")
    }
}
