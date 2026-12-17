package `in`.visheshraghuvanshi.voffice.features

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.core.NRect
import `in`.visheshraghuvanshi.voffice.core.PdfOps
import `in`.visheshraghuvanshi.voffice.core.Prefs
import `in`.visheshraghuvanshi.voffice.core.QuickActionsWidget
import `in`.visheshraghuvanshi.voffice.core.ScanTileService
import `in`.visheshraghuvanshi.voffice.ui.SavedSignatures
import `in`.visheshraghuvanshi.voffice.ui.readLicences
import `in`.visheshraghuvanshi.voffice.ui.strokesToBitmap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The 2.1 / 2.2 features that have no screen test: worst cases for tags, signatures, ID card copies, licences, text markup, widget. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Release22FeaturesTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()
    private val outDir = File(System.getProperty("user.dir"), "build/outputs/pdf-features").apply { mkdirs() }
    private fun res(path: String) = File(javaClass.classLoader!!.getResource(path).toURI())

    @Test fun tagsAddRemoveAndHostileNames() = runBlocking {
        val p = Prefs(ctx)
        val a = "content://media/external/file/1"; val b = "content://media/external/file/2"
        p.setTag(listOf(a, b), "  Work  ", true)
        p.setTag(listOf(a), "x".repeat(200), true)
        p.setTag(listOf(a), "   ", true)                       // blank: nothing
        p.setTag(listOf(b), "काम 😀 \"quoted\" , comma", true)
        var t = p.tags.first()
        assertEquals(setOf("Work", "x".repeat(30)), t[a])
        assertEquals(setOf("Work", "काम 😀 \"quoted\" , comma"), t[b])
        p.setTag(listOf(a, b), "Work", false)
        p.setTag(listOf(a), "x".repeat(30), false)
        t = p.tags.first()
        assertNull(t[a])                                        // no tags left: the file drops out of the map
        assertEquals(setOf("काम 😀 \"quoted\" , comma"), t[b])
        p.setTag(emptyList(), "Empty", true)
        assertEquals(1, p.tags.first().size)
    }

    @Test fun signaturePadStrokesAndTheStore() {
        assertNull(strokesToBitmap(emptyList(), Color.BLACK, 6f))
        assertNull(strokesToBitmap(listOf(listOf(Offset(5f, 5f))), Color.BLACK, 6f))      // one dot is no signature
        val dots = strokesToBitmap(listOf(listOf(Offset(5f, 5f)), listOf(Offset(50f, 5f))), Color.BLACK, 6f)!!
        assertTrue(dots.width > 0 && dots.height > 0)
        val flat = strokesToBitmap(listOf(listOf(Offset(0f, 10f), Offset(300f, 10f)), emptyList()), Color.BLUE, 4f)!!
        assertTrue(flat.height >= 1)                                                    // a perfectly flat line still has height
        assertEquals(0, flat.getPixel(0, 0) ushr 24)                                    // background is transparent
        SavedSignatures.list(ctx).forEach { it.delete() }
        repeat(SavedSignatures.MAX + 3) { SavedSignatures.save(ctx, dots); Thread.sleep(2) }
        val kept = SavedSignatures.list(ctx)
        assertEquals(SavedSignatures.MAX, kept.size)
        assertNotNull(SavedSignatures.load(kept.first()))
        assertFalse(File(kept.first().path + ".part").exists())
        assertNull(SavedSignatures.load(File(ctx.cacheDir, "missing.png")))
    }

    @Test fun idCardCopyFitsThePageForEveryCardShape() {
        fun card(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        for ((w, h) in listOf(856 to 540, 540 to 856, 100 to 2000, 2000 to 10, 1 to 1)) {
            val sheet = ImageProc.idCardSheet(card(w, h), card(w, h))
            assertEquals(1654, sheet.width); assertEquals(2339, sheet.height)
            // Both sides are on the page: the back card's red must show above the bottom margin.
            val lowestRed = (sheet.height - 1 downTo 0).firstOrNull { y -> sheet.getPixel(sheet.width / 2, y) == Color.RED } ?: -1
            assertTrue("card $w x $h runs off the page", lowestRed in 1 until sheet.height - 20)
            val reds = (0 until sheet.height).count { y -> sheet.getPixel(sheet.width / 2, y) == Color.RED }
            assertTrue("card $w x $h: both sides drawn", reds >= 2)
        }
    }

    @Test fun everyLicenceHasItsTextInTheApp() {
        val all = readLicences(ctx)
        assertTrue(all.size > 20)
        for (l in all) {
            assertTrue("${l.name}: blank field", l.group.isNotBlank() && l.name.isNotBlank() && l.licence.isNotBlank())
            val text = runCatching { ctx.assets.open("licenses/texts/${l.text}").bufferedReader().readText() }.getOrNull()
                ?: runCatching { ctx.assets.open("licenses/${l.text}").bufferedReader().readText() }.getOrNull()
                ?: runCatching { ctx.assets.open(l.text).bufferedReader().readText() }.getOrNull()
            assertTrue("${l.name}: licence text ${l.text} missing", !text.isNullOrBlank())
        }
        assertEquals(all.size, all.map { Triple(it.group, it.name, it.version) }.distinct().size)
    }

    @Test fun textMarkupRoundTripAndPageChars() {
        val src = Uri.fromFile(res("corpus/letter.pdf"))
        val chars = PdfOps.pageChars(ctx, src, 0)
        assertTrue(chars.size > 10)
        val first = (0 until chars.size).first { chars.boxes[it] != null }
        val b = chars.boxes[first]!!
        val word = chars.wordAt(chars.nearest((b.l + b.r) / 2, (b.t + b.b) / 2))
        val boxes = chars.lineBoxes(word)
        assertTrue(boxes.isNotEmpty())
        val out = File(outDir, "markup.pdf").also { it.delete() }
        PdfOps.textMarkup(ctx, src, 0, "Highlight", boxes, 0xFFD54F, chars.text(word), "Tester 😀", out)
        val out2 = File(outDir, "markup2.pdf").also { it.delete() }
        PdfOps.textMarkup(ctx, Uri.fromFile(out), 0, "StrikeOut", listOf(NRect(0.1f, 0.5f, 0.6f, 0.53f)), 0x0000FF, "", "", out2)
        val marks = PdfOps.markups(ctx, Uri.fromFile(out2))
        assertEquals(listOf("Highlight", "StrikeOut"), marks.map { it.kind })
        assertEquals(0, marks[0].page)
        // Page out of range, unknown kind and no boxes are refused with an error, and no file is left half written.
        val bad = File(outDir, "markup-bad.pdf").also { it.delete() }
        for (call in listOf<() -> Unit>(
            { PdfOps.textMarkup(ctx, src, 99, "Highlight", boxes, 0, "", "", bad) },
            { PdfOps.textMarkup(ctx, src, 0, "Blink", boxes, 0, "", "", bad) },
            { PdfOps.textMarkup(ctx, src, 0, "Underline", emptyList(), 0, "", "", bad) },
            { PdfOps.textMarkup(ctx, src, 0, "Underline", listOf(NRect(Float.NaN, 0f, 1f, 1f), NRect(.5f, .5f, .5f, .5f)), 0, "", "", bad) },
        )) assertTrue(runCatching(call).isFailure)
        assertFalse(bad.exists() && bad.length() > 0)
        assertTrue(runCatching { PdfOps.pageChars(ctx, src, 99) }.isFailure)
    }

    @Test fun widgetAndTileAreDeclaredAndBuild() {
        val pm = ctx.packageManager
        assertNotNull(pm.getServiceInfo(ComponentName(ctx, ScanTileService::class.java), 0))
        assertNotNull(pm.getReceiverInfo(ComponentName(ctx, QuickActionsWidget::class.java), 0))
        // Robolectric places two widgets and calls onUpdate: the RemoteViews must build and bind without a crash.
        val shadow = org.robolectric.Shadows.shadowOf(AppWidgetManager.getInstance(ctx))
        val ids = shadow.createWidgets(QuickActionsWidget::class.java, `in`.visheshraghuvanshi.voffice.R.layout.widget_quick, 2)
        assertEquals(2, ids.size)
        assertNotNull(shadow.getViewFor(ids[0]).findViewById<android.view.View>(`in`.visheshraghuvanshi.voffice.R.id.widget_open))
    }

    @Test fun ocrTurnedBoxesMapBackToThePicture() {
        val w = 400; val h = 300
        val box = android.graphics.Rect(10, 20, 110, 50)          // in the unturned picture
        // The same box as ML Kit reports it in the picture turned 90 / 180 / 270 degrees clockwise.
        val turned = mapOf(
            90 to android.graphics.Rect(h - box.bottom, box.left, h - box.top, box.right),
            180 to android.graphics.Rect(w - box.right, h - box.bottom, w - box.left, h - box.top),
            270 to android.graphics.Rect(box.top, w - box.right, box.bottom, w - box.left),
        )
        for ((deg, r) in turned) assertEquals("$deg", box, `in`.visheshraghuvanshi.voffice.ui.unturn(r, deg, w, h))
        assertEquals(box, `in`.visheshraghuvanshi.voffice.ui.unturn(box, 0, w, h))
        assertTrue(`in`.visheshraghuvanshi.voffice.ui.weakReading(0, 0f))
        assertTrue(`in`.visheshraghuvanshi.voffice.ui.weakReading(200, 0.3f))
        assertFalse(`in`.visheshraghuvanshi.voffice.ui.weakReading(200, 0.9f))
    }
}
