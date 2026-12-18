package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.Alignment
import org.junit.Assert.assertEquals
import org.junit.Test

/** An inline picture sits where its paragraph's alignment puts it (01-Proposal: the small mark before "PROPOSAL" was centred). */
class InlinePictureAlignTest {
    @Test fun followsParagraphAlignment() {
        assertEquals(Alignment.Start, inlineAlign(0))
        assertEquals(Alignment.CenterHorizontally, inlineAlign(1))
        assertEquals(Alignment.End, inlineAlign(2))
        assertEquals(Alignment.Start, inlineAlign(3))
    }
}
