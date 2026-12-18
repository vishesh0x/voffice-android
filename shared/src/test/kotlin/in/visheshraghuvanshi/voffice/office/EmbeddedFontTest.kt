package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Virek kit carries its own fonts inside the .docx. The app did not read them, so the text showed in the phone's
 *  fallback font. The fonts now come into the model, and a save writes them again. */
class EmbeddedFontTest {
    private fun fakeFont(seed: Int) = byteArrayOf(0, 1, 0, 0) + ByteArray(96) { (it * 7 + seed).toByte() }

    @Test fun fontsSurviveASave() {
        val fonts = listOf(EmbeddedFont("Funnel Sans", false, false, fakeFont(1)), EmbeddedFont("Funnel Sans", true, false, fakeFont(2)),
            EmbeddedFont("IBM Plex Mono", false, false, fakeFont(3)))
        val m = DocModel(mutableListOf(Para(PStyle.BODY, "Hi"))).also { it.fonts = fonts }
        val back = RustDoc.readDocx(RustDoc.writeDocx(m))
        assertEquals(fonts, back.fonts)
    }

    @Test fun aModelWithChangesAcceptedKeepsTheFonts() {
        val m = DocModel(mutableListOf(Para(PStyle.BODY, "Hi"))).also { it.fonts = listOf(EmbeddedFont("X", false, false, fakeFont(4))) }
        m.paras[0].runs = listOf(Run("Hi", rev = 1))
        assertEquals(m.fonts, m.accepted().fonts)
    }
}
