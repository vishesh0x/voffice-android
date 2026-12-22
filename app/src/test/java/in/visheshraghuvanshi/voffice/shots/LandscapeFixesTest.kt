package `in`.visheshraghuvanshi.voffice.shots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import `in`.visheshraghuvanshi.voffice.ui.ViewZoom
import `in`.visheshraghuvanshi.voffice.ui.liveZoom
import `in`.visheshraghuvanshi.voffice.ui.zoomGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Faults found on phones held sideways, foldables and slow phones (December 2026), and the checks that keep them fixed. */
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class LandscapeFixesTest : ScreenTestBase() {
    private fun openAs(name: String, file: String) = shot(name) { AppNav(corpus(file), {}) }

    /** A phone held sideways: every place in the navigation rail can be reached (Settings fell off the bottom of the rail). */
    @Test fun railShowsEveryPlaceOnAPhoneHeldSideways() {
        withRecents(); shot("rail-phone-sideways") { AppNav(null, {}) }
        rule.onNodeWithText("Settings", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Scans", useUnmergedTree = true).assertIsDisplayed()
    }

    /** A small phone held sideways (360 dp tall): the rail scrolls, so Settings can still be reached. */
    @Config(qualifiers = "w740dp-h360dp-land-xxhdpi")
    @Test fun railScrollsOnAVeryShortWindow() {
        withRecents(); shot("rail-short") { AppNav(null, {}) }
        rule.onNodeWithText("Settings", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    /** Pinch on a sheet or document: only the drawing scales while the fingers move; the zoom (and the layout) changes once, at the end. */
    @Test fun pinchLaysOutOnceWhenTheFingersLift() {
        val z = ViewZoom(0.5f, 3f)
        rule.setContent { Box(Modifier.fillMaxSize().testTag("zoom").zoomGestures(z, deferred = true).liveZoom(z)) }
        rule.onNodeWithTag("zoom").performTouchInput {
            down(0, Offset(300f, 400f)); down(1, Offset(500f, 400f))
            moveTo(1, Offset(700f, 400f))
        }
        rule.waitForIdle()
        assertEquals("the zoom is not laid out during the pinch", 1f, z.value)
        assertTrue("the pinch is drawn as a scale", z.live > 1.2f)
        rule.onNodeWithTag("zoom").performTouchInput { up(1); up(0) }
        rule.waitForIdle()
        assertEquals("no scale is left over", 1f, z.live)
        assertTrue("the zoom is set when the fingers lift: ${z.value}", z.value > 1.2f)
    }

    @Test fun slideFitsTheStageSideways() = openAs("slide-sideways", "launch.pptx")
    @Test fun sheetSideways() = openAs("sheet-sideways", "sales.xlsx")
    // A Galaxy S24 held sideways at the normal display size is about 780 x 360 dp.
    @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    @Test fun sheetSidewaysOnAShortPhone() = openAs("sheet-sideways-short", "sales.xlsx")
    @Test fun documentSideways() = openAs("document-sideways", "report.docx")
    @Test fun settingsSideways() = shot("settings-sideways") { `in`.visheshraghuvanshi.voffice.ui.SettingsScreen() }
    @Test fun toolsSideways() = shot("tools-sideways") { `in`.visheshraghuvanshi.voffice.ui.ToolsScreen({ _, _ -> }, {}) }

    /** A book-style foldable held open upright: the onboarding picture sits above the text, not squeezed beside it. */
    @Config(qualifiers = "w673dp-h841dp-port-xxhdpi")
    @Test fun onboardingOnAFoldable() = shot("onboarding-fold") { `in`.visheshraghuvanshi.voffice.ui.OnboardingScreen {} }

    /** Documents open at their real page width (as on a computer), not with text enlarged and reflowed. */
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    @Test fun documentOpensAtItsPageWidth() = openAs("document-page-width", "report.docx")

    /** Phone set to a right-to-left language: an English document and a sheet keep their own left-to-right layout. */
    @Config(qualifiers = "ar-w412dp-h915dp-xxhdpi")
    @Test fun documentInRightToLeftLanguage() = openAs("document-rtl", "notes.md")
    @Config(qualifiers = "ar-w412dp-h915dp-xxhdpi")
    @Test fun sheetInRightToLeftLanguage() = openAs("sheet-rtl", "sales.xlsx")
    @Config(qualifiers = "ar-w412dp-h915dp-xxhdpi")
    @Test fun slideCountersInRightToLeftLanguage() = openAs("slides-rtl", "launch.pptx")

    /** Largest text: chart names stay under the chart, not over the legend. */
    @Config(qualifiers = "w412dp-h915dp-xxhdpi", fontScale = 2.0f)
    @Test fun chartLabelsWithLargestText() = shot("chart-big-text") {
        val data = `in`.visheshraghuvanshi.voffice.office.ChartData(listOf("North", "South", "East", "West"), listOf("2025" to listOf(12.0, 8.0, 15.0, 6.0), "2026" to listOf(14.0, 11.0, 9.0, 10.0)))
        androidx.compose.foundation.layout.Column { for (k in listOf(0, 1, 4)) `in`.visheshraghuvanshi.voffice.ui.ChartCanvas(k, data) }
    }
}
