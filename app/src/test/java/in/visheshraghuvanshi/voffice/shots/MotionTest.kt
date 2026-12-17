package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Screen changes on the shared X axis: a document slides in over Home, and Back slides it out again (no scaling). Frames are
 * captured along the way with the clock stepped by hand (-Pshots writes them as MotionTest-open-<ms>.png).
 */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MotionTest : ScreenTestBase() {
    @Test fun documentSlidesInAndBack() {
        withRecents()
        shot("home") { AppNav(null, {}) }
        // The row in the file list.
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasText("launch.pptx") and androidx.compose.ui.test.hasText("KB", substring = true))[0].performClick()
        var t = 0L
        for (ms in listOf(0L, 60L, 120L, 200L, 320L, 500L)) {
            rule.mainClock.advanceTimeBy(ms - t); t = ms
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/MotionTest-open-$ms.png")
        }
        rule.mainClock.autoAdvance = true
        settle()
        assertTrue("the document opened", rule.onAllNodes(androidx.compose.ui.test.hasText("launch.pptx")).fetchSemanticsNodes().isNotEmpty())
        // Back: the document slides out toward the end; the list does not replay its entrance.
        rule.mainClock.autoAdvance = false
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        t = 0L
        for (ms in listOf(0L, 100L, 200L, 400L)) {
            rule.mainClock.advanceTimeBy(ms - t); t = ms
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/MotionTest-close-$ms.png")
        }
        rule.mainClock.autoAdvance = true
        settle()
        assertTrue("back on Home", rule.onAllNodes(androidx.compose.ui.test.hasText("Jump back in")).fetchSemanticsNodes().isNotEmpty())
    }

    /** A "Jump back in" card opens its document with the same slide as a row, and Back returns to Home. */
    @Test fun carouselOpensWithTheSameSlide() {
        withRecents()
        shot("home-carousel") { AppNav(null, {}) }
        rule.mainClock.autoAdvance = false
        rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("opens launch.pptx") { n -> androidx.compose.ui.semantics.SemanticsActions.OnClick in n.config && n.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].label == "Open launch.pptx" })[0].performClick()
        var t = 0L
        for (ms in listOf(0L, 80L, 160L, 320L)) {
            rule.mainClock.advanceTimeBy(ms - t); t = ms
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/MotionTest-carousel-$ms.png")
        }
        rule.mainClock.autoAdvance = true
        settle()
        assertTrue(rule.onAllNodes(androidx.compose.ui.test.hasText("1 / 5", substring = true)).fetchSemanticsNodes().isNotEmpty())
        rule.mainClock.autoAdvance = false
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Back")).performClick()
        t = 0L
        for (ms in listOf(0L, 100L, 200L, 400L)) {
            rule.mainClock.advanceTimeBy(ms - t); t = ms
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/MotionTest-carousel-back-$ms.png")
        }
        rule.mainClock.autoAdvance = true
        settle()
        assertTrue("back on Home", rule.onAllNodes(androidx.compose.ui.test.hasText("Jump back in")).fetchSemanticsNodes().isNotEmpty())
    }
}
