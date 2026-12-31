package `in`.visheshraghuvanshi.voffice.shots

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.ui.SlideShow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow

/**
 * The bar with the pen over the slides: each of its buttons can be seen on every slide. The buttons were white with nothing behind
 * them, so on a white slide that fills a tablet they were not there at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h800dp-mdpi")
class ShowBarTest {
    @get:Rule val rule = createComposeRule()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private fun inShow() = hasAnyAncestor(isDialog())
    private fun button(id: Int) = rule.onNode(hasContentDescription(ctx.getString(id)) and hasClickAction() and inShow())
    /** Frame by frame, so that what appears in between is drawn too. */
    private fun go(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(minOf(16, left)); rule.waitForIdle(); left -= 16 } }

    private val colours = listOf(R.string.ink_red, R.string.ink_blue, R.string.ink_green, R.string.ink_orange, R.string.ink_purple, R.string.ink_black, R.string.ink_white).map { ctx.getString(it) }

    private fun light(p: Int): Double {
        fun c(v: Int): Double { val f = v / 255.0; return if (f <= 0.03928) f / 12.92 else ((f + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * c(p shr 16 and 255) + 0.7152 * c(p shr 8 and 255) + 0.0722 * c(p and 255)
    }

    /** Every button and word of the show with the contrast between its lightest and its darkest point. Under 3 to 1 it is hard to see. */
    private fun faint(): List<String> {
        val all = rule.onNode(isDialog()).captureToImage().asAndroidBitmap()
        val nodes = rule.onAllNodes((hasClickAction() or isToggleable()) and inShow()).fetchSemanticsNodes() +
            rule.onAllNodes(hasText(" / ", substring = true) and inShow()).fetchSemanticsNodes()
        assertTrue("The bar is on the screen: ${nodes.size}", nodes.size >= 10)
        return nodes.mapNotNull { n ->
            val name = (n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() ?: n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text).orEmpty()
            val b = n.boundsInRoot
            // The middle of the button, where its sign is. A pen colour is a dot of that colour: its ring has to be seen.
            val edge = if (name in colours) 0.05f else 0.22f
            val dx = b.width * edge; val dy = b.height * edge
            val l = (b.left + dx).toInt().coerceIn(0, all.width - 1); val r = (b.right - dx).toInt().coerceIn(l + 1, all.width)
            val t = (b.top + dy).toInt().coerceIn(0, all.height - 1); val bo = (b.bottom - dy).toInt().coerceIn(t + 1, all.height)
            var lo = 1.0; var hi = 0.0
            for (y in t until bo) for (x in l until r) { val v = light(all.getPixel(x, y)); if (v < lo) lo = v; if (v > hi) hi = v }
            val contrast = (hi + 0.05) / (lo + 0.05)
            if (contrast < 3.0) "$name %.1f to 1".format(contrast) else null
        }
    }

    private fun check(what: String) { val f = faint(); if (System.getProperty("roborazzi.test.record") == "true") save(what); assertTrue("$what: these cannot be seen: $f", f.isEmpty()) }

    private fun save(what: String) = java.io.File("build/outputs/show").apply { mkdirs() }.resolve("bar-${ctx.resources.displayMetrics.widthPixels}-$what.png").outputStream().use {
        rule.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** The bar on a slide of this background, before the pen, with the pen on, after a stroke, and on the two blank screens. */
    private fun all(bg: String, w: Int = 12192000, h: Int = 6858000) {
        val d = ShowOnScreen.deck(ShowOnScreen.slide("", bg = bg), ShowOnScreen.slide("", bg = bg), w = w, h = h)
        rule.mainClock.autoAdvance = false
        rule.setContent { SlideShow(d, 0, {}, {}) }
        go(600)
        check("$bg, at the start")
        button(R.string.pen).performClick(); go(400)
        check("$bg, with the pen")
        rule.onNode(isDialog()).performTouchInput { swipe(Offset(width * 0.3f, height * 0.6f), Offset(width * 0.6f, height * 0.7f), 200) }; go(400)
        check("$bg, after a stroke (save and clear are there now)")
        button(R.string.white_screen).performClick(); go(400)
        check("$bg, white screen")
        button(R.string.white_screen).performClick(); button(R.string.black_screen).performClick(); go(400)
        check("$bg, black screen")
    }

    /** A slide with the shape of the tablet: it fills the screen, so there is no black band under the bar. */
    @Test fun onAWhiteSlideThatFillsATablet() = all("FFFFFF", w = 10972800, h = 6858000)
    @Test fun onAWideWhiteSlide() = all("FFFFFF")
    @Test fun onABlackSlide() = all("000000", w = 10972800, h = 6858000)
    @Test fun onAGreySlide() = all("808080", w = 10972800, h = 6858000)
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
    @Test fun onAPhone() = all("FFFFFF", w = 6858000, h = 14630400)
    @Config(sdk = [36], qualifiers = "w891dp-h411dp-420dpi")
    @Test fun onAPhoneOnItsSide() = all("FFFFFF", w = 14630400, h = 6858000)
}
