package `in`.visheshraghuvanshi.voffice.shots

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.BLUE
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.GREEN
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.RED
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.box
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.slide
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.ui.LinkEditor
import `in`.visheshraghuvanshi.voffice.ui.SlideShow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Effects that start with a tap on a certain shape of the slide, in the show itself: the tap does not go to the next slide. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w800dp-h450dp-mdpi")
class ShowTapTest {
    @get:Rule val rule = createComposeRule()
    private var page = 0

    private fun open(d: Deck) {
        rule.mainClock.autoAdvance = false
        rule.setContent { SlideShow(d, 0, { page = it }, {}) }
        go(1000)
    }
    private fun go(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(minOf(16, left)); rule.waitForIdle(); left -= 16 } }
    /** A tap at a place of the slide, in hundredths of it. */
    private fun tap(x: Int, y: Int, ms: Long = 1000) {
        rule.onNode(isDialog()).performTouchInput { val at = Offset(width * x / 100f, height * y / 100f); down(at); advanceEventTime(40); up() }
        go(ms)
    }
    private fun see(colour: Int) = ShowOnScreen.look(rule.onNode(isDialog()).captureToImage().asAndroidBitmap(), colour)
    private fun hidden(what: String, colour: Int) { val s = see(colour); assertNull("$what is not on the slide: $s", s.at) }
    private fun solid(what: String, colour: Int) { val s = see(colour); assertTrue("$what is there: $s", s.at != null && s.strength > 0.95f) }

    /** A red box to tap at the left, where a tap elsewhere goes back; the blue box comes and goes with it. */
    private fun menu() = slide(box(4, RED, 5, 40, 20, 20) + box(5, BLUE, 50, 40, 20, 20) + box(6, GREEN, 80, 60, 10, 10), listOf(ShowOnScreen.fadeIn(6)),
        taps = mapOf(4 to listOf(ShowOnScreen.fadeIn(5), ShowOnScreen.fadeOut(5))))

    @Test fun aTapOnAShapeStartsItsEffects() {
        open(ShowOnScreen.deck(menu(), slide("")))
        solid("The box to tap", RED); hidden("Before the tap, the blue box", BLUE); hidden("Before the click, the green box", GREEN)
        tap(15, 50, ms = 250)
        val mid = see(BLUE); assertTrue("It fades in: $mid", mid.at != null && mid.strength in 0.05f..0.95f)
        go(700); solid("After the tap, the blue box", BLUE); hidden("The tap is no click for the next step, so the green box", GREEN)
        // A click for the next step leaves it there.
        tap(60, 85); solid("After the click, the green box", GREEN); solid("And the blue box", BLUE)
        tap(15, 50); hidden("After the second tap, the blue box", BLUE); solid("The green box", GREEN)
        tap(15, 50); solid("After the third tap, the blue box", BLUE)
        assertEquals("All of this is on the first slide", 0, page)
        tap(60, 85); assertEquals("A tap beside it goes on", 1, page)
        // Back on the slide, it starts from the beginning.
        tap(5, 90); assertEquals(0, page); hidden("Back on the slide, the blue box", BLUE); solid("The green box", GREEN)
    }

    @Test fun itWorksOnEverySlide() {
        val d = ShowOnScreen.deck(slide(""), menu())
        open(d)
        tap(60, 85); assertEquals(1, page)
        tap(15, 50); solid("After the tap, the blue box", BLUE); assertEquals(1, page)
        // A link of this slide opens too: the show looked for it on the slide it had started with.
        d.slides[1].shapes.first { it.key == 6 }.link = "https://example.com/"
        tap(60, 85); solid("The green box with the link", GREEN)
        tap(85, 65); assertEquals("https://example.com/", Shadows.shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity?.dataString)
    }

    /** A tap on a linked shape or on linked words goes to the slide that the link says, also past slides that the show leaves out. */
    @Test fun linksGoFromSlideToSlide() {
        val d = ShowOnScreen.deck(slide(box(4, RED, 5, 40, 20, 20) + ShowOnScreen.text(5, listOf(GREEN, BLUE), 50, 20, 40, 60)), slide(box(4, GREEN, 5, 40, 20, 20)), slide(box(4, BLUE, 5, 40, 20, 20)), slide(box(4, RED, 5, 40, 20, 20)))
        fun link(i: Int, to: String) { d.slides[i].shapes.first { it.key == 4 }.link = to }
        link(0, "#4"); link(1, "#back"); link(2, "#first"); link(3, "#previous")
        // Slide 3 of the file is hidden: the show has slides 1, 2 and 4.
        val show = Deck(listOf(d.slides[0], d.slides[1], d.slides[3]), d.wPt, d.hPt)
        rule.mainClock.autoAdvance = false
        var ended = false
        rule.setContent { SlideShow(show, 0, { page = it }, { ended = true }, places = listOf(0, 1, 3)) }
        go(1000)
        tap(15, 50); assertEquals("to slide 4 of the file", 2, page)
        tap(15, 50); assertEquals("to the one before it in the show", 1, page)
        tap(15, 50); assertEquals("back to the one that showed before", 2, page)
        link(3, "#1"); tap(15, 50); assertEquals(0, page)
        link(0, "#end"); tap(15, 50); assertTrue("the show ended", ended)
    }

    @Test fun linkedWordsOfALineAreAPlaceToTap() {
        // The second line is the link: the first a:rPr of its paragraph has a click to the last slide.
        val words = ShowOnScreen.text(5, listOf(GREEN, BLUE), 10, 30, 80, 60)
        val second = words.indexOf("<a:rPr", words.indexOf("<a:p>", words.indexOf("<a:p>") + 1)); val end = words.indexOf("</a:rPr>", second)
        val d = ShowOnScreen.deck(slide(words.substring(0, end) + "<a:hlinkClick r:id=\"\" action=\"ppaction://hlinkshowjump?jump=lastslide\"/>" + words.substring(end)), slide(""), slide(""))
        assertEquals("#last", d.slides[0].shapes.first { it.key == 5 }.lines[1].runs.single().link)
        open(d)
        val at = see(BLUE).at!!; val w = 800f; val h = 450f
        tap((at.centerX() / w * 100).toInt(), (at.centerY() / h * 100).toInt())
        assertEquals("the linked line", 2, page)
        tap(5, 90); assertEquals(1, page); tap(5, 90); assertEquals(0, page)
        val other = see(GREEN).at!!
        tap((other.centerX() / w * 100).toInt().coerceAtLeast(40), (other.centerY() / h * 100).toInt())
        assertEquals("a line without a link goes on", 1, page)
    }

    /** The editor offers the slides of the file as the place that a link goes to. */
    @Test fun thePersonPicksASlideForALink() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        var link by mutableStateOf<String?>(null)
        rule.setContent { Column { LinkEditor(link, 3) { link = it } } }
        rule.onNodeWithText(ctx.getString(R.string.link_to_slide)).performClick()
        rule.onNodeWithText("Slide 3").performClick()
        rule.runOnIdle { assertEquals("#3", link) }
        rule.onNodeWithText("Link to a slide: Slide 3").performClick()
        rule.onNodeWithText("Next slide").performClick()
        rule.runOnIdle { assertEquals("#next", link) }
        rule.onNodeWithText("Link to a slide: Next slide").assertExists()
        rule.onNodeWithText(ctx.getString(R.string.remove_link)).performClick()
        rule.runOnIdle { assertEquals(null, link) }
    }
}
