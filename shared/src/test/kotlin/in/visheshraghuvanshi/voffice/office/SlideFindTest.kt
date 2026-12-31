package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Find and replace in the text of slides, as the Find bar asks for it. */
class SlideFindTest {
    private fun both(): List<DeckDoc> {
        val s1 = SlideM(listOf(SShape(0.1f, 0.1f, 0.8f, 0.3f, listOf(SLine("Tea time", 30f), SLine("tea and teapots", 20f)))))
        val s2 = SlideM(listOf(SShape(0.1f, 0.1f, 0.8f, 0.3f, listOf(SLine("No match", 30f))), SShape(0.1f, 0.5f, 0.8f, 0.3f, listOf(SLine("Green TEA", 20f)))))
        val b = ByteArrayOutputStream().also { Pptx.write(Deck(listOf(s1, s2)), it) }.toByteArray()
        val o = ByteArrayOutputStream().also { Odp.write(Deck(listOf(s1, s2)), it) }.toByteArray()
        return listOf(PptxDoc(readZip(b.inputStream())), OdpDoc(readZip(o.inputStream())))
    }
    private fun words(d: DeckDoc) = d.deck().slides.map { s -> s.shapes.flatMap { it.lines }.map { it.words } }

    @Test fun matchCaseAndWholeWords() {
        for (d in both()) {
            val l = d.find("tea")
            assertEquals(listOf(0 to 0, 0 to 9, 0 to 17, 1 to 6), l.map { it.slide to it.from })   // "tea and" starts after "Tea time" and the line end
            assertTrue(l.all { it.to - it.from == 3 })
            assertEquals(listOf(9, 17), d.find("tea", matchCase = true).map { it.from })
            assertEquals(listOf(0, 9, 6), d.find("tea", wholeWords = true).map { it.from })
            assertEquals(2, d.find("tea", limit = 2).size); assertEquals(emptyList<SHit>(), d.find(""))
        }
    }

    @Test fun oneOrAllAreReplacedAndKeepTheirLook() {
        for (d in both()) {
            val l = d.find("tea"); val red = 0xFFFF0000.toInt()
            d.formatShapeText(0, l[1].shape, l[1].from, l[1].to, LineFmt(color = red))
            val version = d.version
            assertEquals(1, d.replace(listOf(l[1]), "coffee")); assertTrue(d.version != version)
            assertEquals(listOf(listOf("Tea time", "coffee and teapots"), listOf("No match", "Green TEA")), words(d))
            val runs = d.deck().slides[0].shapes[l[1].shape].lines[1].runs
            assertEquals(6 to red, runs[0].end to runs[0].color); assertTrue(runs[1].color != red)
            assertEquals(2, d.replaceAll("tea", "milk", wholeWords = true))
            assertEquals(listOf(listOf("milk time", "coffee and teapots"), listOf("No match", "Green milk")), words(d))
            assertEquals(0, d.replaceAll("nothing", "x"))
        }
    }

    @Test fun theArrowsGoOnFromTheSlideThatIsOpen() {
        val l = both()[0].find("tea")
        assertEquals(l[1], nextHit(l, 0, l[0], 1)); assertEquals(l[0], nextHit(l, 1, l[3], 1)); assertEquals(l[3], nextHit(l, 0, l[0], -1))
        assertEquals(l[3], nextHit(l, 1, null, 1)); assertEquals(l[2], nextHit(l, 1, null, -1)); assertEquals("the user went to another slide", l[3], nextHit(l, 1, l[0], 1))
        assertEquals(l[0], nextHit(l, 0, null, 0)); assertNull(nextHit(emptyList(), 0, null, 1))
    }
}
