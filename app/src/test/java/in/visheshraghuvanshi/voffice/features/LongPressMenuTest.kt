package `in`.visheshraghuvanshi.voffice.features

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.core.DocEntry
import `in`.visheshraghuvanshi.voffice.ui.DocRow
import `in`.visheshraghuvanshi.voffice.ui.JumpBackIn
import `in`.visheshraghuvanshi.voffice.ui.StarredStrip
import `in`.visheshraghuvanshi.voffice.ui.onContextPress
import `in`.visheshraghuvanshi.voffice.ui.onSecondaryClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A long press on a file opens its menu, and the menu stays when the finger goes up: the release opened the file (2.5.2). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class LongPressMenuTest {
    @get:Rule val rule = createComposeRule()
    private val opened = ArrayList<String>()
    private val file = DocEntry("file:///none/Letter.docx", "Letter.docx", 12_000, 1_700_000_000_000)

    private fun show(content: @Composable () -> Unit) = rule.setContent { MaterialTheme { content() } }

    /** Down, wait for the long press and a few frames more (the menu composes the card again), then up. */
    private fun SemanticsNodeInteraction.longPress() {
        performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(900); rule.waitForIdle()
        performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test fun recentsMenuStaysOpen() {
        show { JumpBackIn(listOf(file), emptySet(), onOpen = { opened += it.name }, onStar = { opened += "star" }, onShare = {}, onRemove = {}) }
        rule.onNode(hasContentDescription("Letter.docx", substring = true)).longPress()
        assertEquals("the release opens nothing", emptyList<String>(), opened)
        rule.onNodeWithText("Star").assertIsDisplayed().performClick()
        assertEquals(listOf("star"), opened)
    }

    @Test fun starredMenuStaysOpen() {
        show { StarredStrip(listOf(file), onOpen = { opened += it.name }, onUnstar = { opened += "unstar" }) }
        rule.onNode(hasText("Letter.docx") and hasClickAction()).longPress()
        assertEquals(emptyList<String>(), opened)
        rule.onNodeWithText("Remove star").performClick()
        assertEquals(listOf("unstar"), opened)
    }

    /** A row of the list: a long press picks the file, and the release does not take it away again. */
    @Test fun aLongPressPicksARowOnce() {
        show {
            var picked by remember { mutableStateOf(false) }
            DocRow(e = file, starred = false, enterIndex = 0, selected = false, onClick = { opened += "open" }, onStar = {}, onShare = {}, onRemove = {}, onRename = null,
                removeLabel = "Remove", picking = picked, checked = picked, onPick = { picked = !picked; opened += if (picked) "picked" else "dropped" })
        }
        rule.onNode(hasText("Letter.docx") and hasClickAction()).longPress()
        assertEquals(listOf("picked"), opened)
    }

    /** The slide sorter, the slide list and the scans use the same press on a card of their own. */
    @Test fun anyCardWithAMenu() {
        show {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.size(200.dp).testTag("card").onSecondaryClick { menu = true }.clickable { opened += "open" }) {
                DropdownMenu(menu, { menu = false }) { DropdownMenuItem(text = { Text("Delete") }, onClick = { opened += "delete" }) }
            }
        }
        rule.onNodeWithTag("card").longPress()
        assertEquals(emptyList<String>(), opened)
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("delete"), opened)
    }

    @Test fun aTapStillOpens() {
        show { JumpBackIn(listOf(file), emptySet(), onOpen = { opened += it.name }, onStar = {}, onShare = {}, onRemove = {}) }
        rule.onNode(hasContentDescription("Letter.docx", substring = true)).performTouchInput { down(center); up() }
        rule.waitForIdle()
        assertEquals(listOf("Letter.docx"), opened)
    }

    /** A card that takes another file (as a reused row of a list does) does what the new file's action says. */
    @Test fun theActionOfNow() {
        var name by mutableStateOf("first")
        show { val n = name; Box(Modifier.size(200.dp).testTag("card").onContextPress { opened += n }) }
        rule.onNodeWithTag("card").longPress()
        name = "second"; rule.waitForIdle()
        rule.onNodeWithTag("card").longPress()
        assertEquals(listOf("first", "second"), opened)
    }
}
