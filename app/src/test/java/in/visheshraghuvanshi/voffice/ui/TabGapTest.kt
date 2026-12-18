package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.em
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A tab between a heading number and its text shows as a gap (01-Proposal: "1What you want to achieve"). */
class TabGapTest {
    @Test fun tabShowsAsWideSpaceAndKeepsLength() {
        val t = "1\tWhat you want to achieve"
        val shown = showTabs(t)
        assertEquals(t.length, shown.length)
        assertFalse('\t' in shown)
        assertEquals('\u2003', shown[1])
        val a = buildAnnotatedString { append(shown); tabGaps(t) }
        val gap = a.spanStyles.single()
        assertEquals(1, gap.start); assertEquals(2, gap.end); assertEquals(1.em, gap.item.letterSpacing)
    }
}
