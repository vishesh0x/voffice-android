package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * Damaged slide packages that Java's zip reader refuses, though their parts are all there: [readZip] lets the core read
 * them (zip salvage). Before, the phone showed "can't open" for files that the core could open.
 */
class SlideZipTest {
    private val corpus = File(System.getProperty("corpus.dir"))
    private fun opens(bytes: ByteArray, slides: Int) {
        val deck = PptxDoc(readZip(bytes.inputStream())).deck()
        assertEquals(slides, deck.slides.size)
        assertTrue(deck.slides.flatMap { it.shapes }.any { s -> s.lines.any { it.text.isNotBlank() } })
    }

    @Test fun truncatedFileOpens() {
        val raw = File(corpus, "notes.pptx").readBytes()
        val whole = PptxDoc(readZip(raw.inputStream())).deck().slides.size
        // Cut inside the last parts: the slides before the cut still open.
        val cut = raw.copyOf(raw.size * 9 / 10)
        val deck = PptxDoc(readZip(cut.inputStream())).deck()
        assertTrue(deck.slides.isNotEmpty() && deck.slides.size <= whole)
    }

    @Test fun storedPartsWithDataDescriptorsOpen() {
        // Java's ZipInputStream: "only DEFLATED entries can have EXT descriptor".
        val bytes = javaClass.getResource("/slides/stored-with-descriptors.pptx")!!.readBytes()
        opens(bytes, PptxDoc(readZip(File(corpus, "notes.pptx").inputStream())).deck().slides.size)
    }

    @Test fun limitsAreStillReported() {
        val raw = File(corpus, "notes.pptx").readBytes()
        val e = runCatching { readZip(raw.inputStream(), maxEntries = 2) }.exceptionOrNull()
        assertTrue(e is IOException && e.message!!.startsWith("Too many files"))
    }

    @Test fun notAPackageIsAnIoError() {
        val e = runCatching { readZip(ByteArray(600) { 0x41 }.inputStream()) }.exceptionOrNull()
        assertTrue("$e", e is IOException)
    }

    @Test fun aDuplicatePartKeepsTheReadableCopy() {
        // The same slide part twice, the later copy broken: before, the later copy won and the slide was lost.
        val bytes = javaClass.getResource("/slides/duplicate-part.pptx")!!.readBytes()
        val whole = PptxDoc(readZip(File(corpus, "notes.pptx").inputStream())).deck()
        val deck = PptxDoc(readZip(bytes.inputStream())).deck()
        assertEquals(whole.slides.size, deck.slides.size)
        assertEquals(whole.slides[0].shapes.size, deck.slides[0].shapes.size)
    }
}
