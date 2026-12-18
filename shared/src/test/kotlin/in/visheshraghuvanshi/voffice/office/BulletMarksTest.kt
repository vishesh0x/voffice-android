package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Virek kit's lists use "–" marks; the app showed its own "•". The file's marks now come through to the label. */
class BulletMarksTest {
    private fun bullet(level: Int) = Para(PStyle.BULLET, "x").also { it.level = level }

    @Test fun fileMarksWinWhereGiven() {
        val looks = DocLooks(mapOf(PStyle.BODY to Look()), bullets = listOf("–", "·", ""))
        assertEquals("–", DocLists.label(bullet(0), 0, looks))
        assertEquals("·", DocLists.label(bullet(1), 0, looks))
        // No mark at that level: the app's own.
        assertEquals(DocLists.bullet(2), DocLists.label(bullet(2), 0, looks))
        assertEquals(DocLists.bullet(0), DocLists.label(bullet(0), 0, DocLooks.Default))
        // Numbers are not changed.
        assertEquals("1.", DocLists.label(Para(PStyle.NUMBER, "n"), 1, looks))
    }

    @Test fun marksSurviveTheCoreRoundTrip() {
        val m = DocModel(mutableListOf(bullet(0)), DocLooks(mapOf(PStyle.BODY to Look()), bullets = listOf("–", "·")))
        assertEquals(listOf("–", "·"), RustDoc.model(RustDoc.data(m)).looks.bullets)
        // And through a saved .docx file.
        val back = RustDoc.readDocx(RustDoc.writeDocx(m))
        assertEquals("–", back.looks.bullet(0))
    }
}
