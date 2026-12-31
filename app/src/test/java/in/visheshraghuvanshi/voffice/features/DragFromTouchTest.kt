package `in`.visheshraghuvanshi.voffice.features

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.ui.dragFromTouch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The drag that the redaction box, the signature pad, the scan crop and the selection box on a slide use: it starts where the finger touched. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h400dp-mdpi")
class DragFromTouchTest {
    @get:Rule val rule = createComposeRule()
    private val got = ArrayList<Any>()

    private fun show(atOnce: Boolean) = rule.setContent {
        Box(Modifier.size(300.dp).testTag("pad").pointerInput(Unit) { dragFromTouch(atOnce, { got += it }, { got += "end" }, { got += "cancel" }) { got += it } })
    }

    @Test fun startsAtTheTouchAndFollowsTheFinger() {
        show(false)
        rule.onNodeWithTag("pad").performTouchInput { down(Offset(50f, 60f)); moveTo(Offset(90f, 60f)); moveTo(Offset(120f, 80f)); up() }
        rule.waitForIdle()
        assertEquals(listOf(Offset(50f, 60f), Offset(90f, 60f), Offset(120f, 80f), "end"), got)
    }

    @Test fun aTapIsNoDrag() { show(false); rule.onNodeWithTag("pad").performTouchInput { down(Offset(50f, 60f)); up() }; rule.waitForIdle(); assertEquals(emptyList<Any>(), got) }

    @Test fun atOnceATapIsADot() { show(true); rule.onNodeWithTag("pad").performTouchInput { down(Offset(50f, 60f)); up() }; rule.waitForIdle(); assertEquals(listOf(Offset(50f, 60f), "end"), got) }

    @Test fun atOnceTheFirstSmallMovesCount() {
        show(true)
        rule.onNodeWithTag("pad").performTouchInput { down(Offset(50f, 60f)); moveTo(Offset(52f, 61f)); moveTo(Offset(55f, 63f)); up() }
        rule.waitForIdle()
        assertEquals(listOf(Offset(50f, 60f), Offset(52f, 61f), Offset(55f, 63f), "end"), got)
    }

    @Test fun aCancelledTouchEndsTheDrag() { show(false); rule.onNodeWithTag("pad").performTouchInput { down(Offset(50f, 60f)); moveTo(Offset(90f, 60f)); cancel() }; rule.waitForIdle(); assertEquals("cancel", got.last()) }
}
