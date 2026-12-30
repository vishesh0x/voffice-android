package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

/** What a typed letter costs and what it leaves alone: a large deck must not be read, copied and drawn again for each key. */
class SlideTypingTest {
    private val png = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
    private fun deck(): PptxDoc {
        fun slide(t: String) = SlideM(listOf(SShape(0.1f, 0.1f, 0.5f, 0.2f, listOf(SLine(t, 24f))), SShape(0.1f, 0.5f, 0.2f, 0.2f, image = Picture(png, 1, 1))))
        val b = ByteArrayOutputStream(); Pptx.write(Deck(listOf(slide("One"), slide("Two"))), b)
        return PptxDoc(readZip(b.toByteArray().inputStream()))
    }

    @Test fun aLetterReadsOnlyItsSlideAndKeepsThePictures() {
        val d = deck(); val before = d.deck(); val k = before.slides[0].shapes.indexOfFirst { it.lines.isNotEmpty() }
        val v = d.version
        assertTrue(d.setShapeText(0, k, "Once", 3, 2)); assertNotEquals(v, d.version)
        val after = d.deck()
        assertSame("the other slide is the same object", before.slides[1], after.slides[1])
        assertEquals("Once", after.slides[0].shapes[k].lines.single().words)
        val pic = { x: Deck -> x.slides[0].shapes.firstNotNullOf { it.image } }
        assertSame("the picture is not decoded again", pic(before), pic(after))
        assertSame("nothing changed: nothing is read", after, d.deck())
    }

    @Test fun theOpenTextIsReadWithoutTheSlide() {
        val d = deck(); val s = d.deck().slides[0]; val k = s.shapes.indexOfFirst { it.lines.isNotEmpty() }; val p = s.shapes.indexOfFirst { it.image != null }
        assertEquals("One", d.shape(0, k)!!.lines.single().words); assertEquals(s.shapes[k].key, d.shape(0, k)!!.key)
        assertNull("no picture comes with it", d.shape(0, p)!!.image)
        assertNull(d.shape(0, 99))
    }

    /** Undo goes back to a number of the core that was seen before; the screen must still hear about it. */
    @Test fun undoIsANewVersion() {
        val d = deck(); val k = d.deck().slides[0].shapes.indexOfFirst { it.lines.isNotEmpty() }
        val was = d.keep()!!; d.setShapeText(0, k, "Once", 3, 2); val v = d.version; d.goBack(was)
        assertNotEquals(v, d.version); assertEquals("One", d.deck().slides[0].shapes[k].lines.single().words)
        val v2 = d.version; d.setShapeText(0, k, "Ones", 4, 3); assertTrue(d.version != v2 && d.version != v)
        assertEquals("Ones", d.deck().slides[0].shapes[k].lines.single().words)
    }
}
