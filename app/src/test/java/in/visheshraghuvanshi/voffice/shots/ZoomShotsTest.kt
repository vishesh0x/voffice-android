package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.ui.ImageScreen
import org.junit.Test
import java.io.File

/**
 * Pan and zoom in the page viewers (the same zoom as the PDF single-page and book views): double tap zooms in on the tapped point,
 * a pinch zooms about the fingers, and a zoomed page can be moved up and down as well as sideways.
 */
class ZoomShotsTest : ScreenTestBase() {
    /** A page of small text, like a PDF page shown two to a screen. */
    private fun smallTextPage(): Uri {
        val b = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 22f }
        val h = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(196, 69, 26); textSize = 60f; isFakeBoldText = true }
        c.drawText("Chapter 1", 80f, 140f, h)
        for (i in 0 until 52) c.drawText("Line ${i + 1}: the quick brown fox jumps over the lazy dog, small print on a book page.", 80f, 220f + i * 26f, p)
        c.drawText("page 1 / 2", 560f, 1560f, p)
        val f = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "small-text.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f)
    }

    @Test fun doubleTapAndPinchZoomIntoAPage() {
        val uri = smallTextPage()
        shot("zoom-page-whole") { ImageScreen(uri, onBack = {}, onScan = {}, onToPdf = {}) }
        settle()
        val img = rule.onNodeWithContentDescription("small-text.png")
        // Double tap on the top left: the heading and the first lines fill the screen.
        img.performTouchInput { doubleClick(Offset(width * 0.2f, height * 0.3f)) }; settle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/ZoomShotsTest-zoom-page-double-tap.png")
        // Drag up: the zoomed page moves up, to the lines below.
        img.performTouchInput { down(Offset(centerX, centerY + 300f)); moveTo(Offset(centerX, centerY)); moveTo(Offset(centerX, centerY - 300f)); up() }; settle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/ZoomShotsTest-zoom-page-panned.png")
        // Double tap again: back to the whole page; then pinch open about the bottom centre (the page number).
        img.performTouchInput { doubleClick(center) }; settle()
        img.performTouchInput {
            val c = Offset(centerX, height * 0.85f)
            pinch(c - Offset(60f, 0f), c - Offset(400f, 0f), c + Offset(60f, 0f), c + Offset(400f, 0f), durationMillis = 400)
        }; settle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/ZoomShotsTest-zoom-page-pinch.png")
    }
}
