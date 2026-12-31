package `in`.visheshraghuvanshi.voffice.office.oracle

import `in`.visheshraghuvanshi.voffice.office.*
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

private fun assertEquals(expected: Any?, actual: Any?, message: String) = org.junit.Assert.assertEquals(message, expected, actual)

/**
 * The Rust RTF codec against the old Kotlin one. The Rust codec is new since 2.5.1: it reads and writes styles, spacing, tables,
 * notes, headers and changes as Word does, and has its own tests in the core (tests/rtf.rs). The old one knew only words and
 * their formats, so this test compares exactly these: the paragraphs that have text, and each run with its format.
 */
class RtfParityTest {
    private val dir = File(System.getProperty("fixtures.dir") ?: "src/test/resources", "fixtures/docs/rtf")
    private fun files() = dir.listFiles()!!.filter { it.extension == "rtf" }.sortedBy { it.name }

    /**
     * The words with their formats: paragraphs without text are left out, and so are spaces at the ends of a paragraph and the hyphen and
     * the space that do not break, and the marks of notes (the old reader did not know them). Runs of one format count as one. [sizes]: with the size, colour and place, which a save writes out in full.
     */
    private fun words(m: DocModel, sizes: Boolean = true): List<String> = m.paras.flatMap { p ->
        p.table?.cells?.map { r -> r.dropLastWhile { it.isBlank() }.joinToString(" | ") { it.trim() } } ?: listOf(buildString {
            var last = ""
            for (r in p.runs) {
                val f = "<${r.b && (sizes || p.style == PStyle.BODY)} ${r.i && (sizes || p.style == PStyle.BODY)} ${r.u} ${r.strike} ${if (sizes) r.size else 0} ${if (sizes) r.color else 0} ${if (sizes) r.va else 0} ${r.link} ${r.rev}>"
                if (f != last && r.text.isNotBlank()) { append(f); last = f }
                append(r.text.replace("\u2011", "").replace("\u00AD", "").replace("\u00A0", " ").replace(Regex("[¹²³]"), ""))
            }
        })
    }.map { it.trim() }.filter { it.isNotBlank() }

    private fun same(src: String, what: String) {
        val old = runCatching { OldRtf.read(src) }
        val new = runCatching { Rtf.read(src) }
        // The old reader refused a file with a number larger than 32 bits; the Rust reader reads it.
        if (old.exceptionOrNull() is NumberFormatException && new.isSuccess) return
        assertEquals(old.isSuccess, new.isSuccess, "$what: old ${old.exceptionOrNull()} new ${new.exceptionOrNull()}")
        if (old.isSuccess) assertEquals(words(old.getOrThrow()).joinToString("\n"), words(new.getOrThrow()).joinToString("\n"), what)
    }

    @Test fun readsTheSameDocuments() {
        assertTrue(files().size >= 10)
        // The old reader showed text that is marked as deleted; without the marks the Rust reader leaves it out.
        for (f in files().filter { it.name != "lo-comments.rtf" }) same(String(f.readBytes(), Charsets.ISO_8859_1), f.name)
    }

    @Test fun readsTrickyInput() {
        val cases = listOf(
            "{\\rtf1 plain}", "  \n{\\rtf1\\ansi {\\b bold}\\par}", "{\\rtf1 \\u-10179?\\u-8704? pair \\u8364? euro \\'80\\'81 \\'e9}",
            "{\\rtf1\\uc2 \\u20013\\'d6\\'d0 x\\u-3?y}", "{\\rtf1{\\fonttbl{\\f0\\fswiss{\\*\\panose 020b}Arial;}{\\f1 Times New Roman{\\*\\falt TNR};}}\\f1 Hi\\par\\f0 There}",
            "{\\rtf1{\\colortbl;\\red255\\green0\\blue0;\\red0\\green128\\blue0;}\\cf1 red \\cf2 odd \\highlight1 hl \\cb2 cb\\par}",
            "{\\rtf1\\paperw12240\\paperh15840\\margl1440\\margr-720\\margt360 page}",
            "{\\rtf1{\\pntext\\f0 1.\\tab}A\\par{\\listtext \\'95\\tab}B\\par{\\pntext o\\tab}C\\par}",
            "{\\rtf1\\trowd\\clbrdrt\\brdrs\\cellx2000\\cellx5000\\pard\\intbl A\\cell B\\cell\\row\\trowd\\cellx2000\\cellx5000\\intbl C\\cell D\\cell\\row\\pard after\\par}",
            "{\\rtf1\\trowd\\cellx-5\\cellx100\\intbl x\\cell\\row}", "{\\rtf1 {\\field{\\*\\fldinst HYPERLINK \\\\l \"mark\"}{\\fldrslt here}} and {\\field{\\*\\fldinst{HYPERLINK  \"https://a.b/c\" }}{\\fldrslt link}}}",
            "{\\rtf1\\fs48 Big title\\par\\fs36 H1\\par\\fs30 H2\\par\\fs24 body\\par}", "{\\rtf1\\qc\\sb240\\sa120\\sl360\\li720\\fi-360 centred\\par\\pard\\pagebb next\\par\\page x\\par}",
            "{\\rtf1 a\\super b\\nosupersub c\\sub d\\up4 e\\dn0 f\\strike g\\strike0 h\\ul i\\ulnone j\\plain k}",
            "{\\rtf1 \\emdash\\endash\\bullet\\lquote\\rquote\\ldblquote\\rdblquote\\~\\-\\_\\|\\:\\{\\}\\\\}", "{\\rtf1 {\\*\\unknown hidden} {\\info{\\title T}} shown}",
            "{\\rtf1 trailing\\par\\par\\par}", "{\\rtf1}", "{\\rtf", "not rtf", "", "{\\rtf1 \\fs99999999999 x}", "{\\rtf1\\deff99999999999 x}",
            "{\\rtf1 {\\pict\\pngblip\\picwgoal2000 89504e47}after\\par}", "{\\rtf1 \\u",
            "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0\\fnil Calibri;}{\\f1\\fnil Cambria;}}{\\colortbl;\\red18\\green52\\blue86;}{\\f1\\cf1\\fs28 x}{\\fs-4 y}\\par}",
        )
        cases.forEachIndexed { i, c -> same(c, "case $i: $c") }
    }

    @Test fun numbersTooLargeForTheOldReader() {
        for (src in listOf("{\\rtf1 \\fs99999999999 x}", "{\\rtf1\\deff99999999999 x}", "{\\rtf1\\li99999999999 x\\par}")) {
            assertTrue(runCatching { OldRtf.read(src) }.exceptionOrNull() is NumberFormatException)
            assertEquals("x", Rtf.read(src).paras.joinToString("") { p -> p.runs.joinToString("") { it.text } }, src)
        }
    }

    @Test fun colourPartsLeftOut() {
        val m = Rtf.read("{\\rtf1{\\colortbl;\\red0\\green128;}\\cf1 odd\\par}")
        assertEquals(0xFF008000.toInt(), m.paras[0].runs[0].color, "a colour part left out is 0")
    }

    /** Damaged copies of the sample files (cut, repeated and inserted pieces) open or say why not, and what opens can be saved. */
    @Test fun damagedFilesDoNoHarm() {
        val rnd = Random(7)
        val bits = listOf("{", "}", "\\", "\\par ", "\\cell ", "\\row ", "\\intbl ", "\\u-1", "\\'9", "\\pict\\pngblip ", "\\*", "{\\pntext 1.}", "\\uc3 ", "\\fs", "\\b0", "\\trowd\\cellx9 ")
        for (f in files()) {
            val src = String(f.readBytes(), Charsets.ISO_8859_1)
            repeat(60) { n ->
                val sb = StringBuilder(src)
                repeat(1 + rnd.nextInt(4)) {
                    val at = rnd.nextInt(sb.length + 1)
                    when (rnd.nextInt(3)) {
                        0 -> sb.delete(at, minOf(sb.length, at + rnd.nextInt(40)))
                        1 -> sb.insert(at, bits[rnd.nextInt(bits.size)])
                        else -> { val e = minOf(sb.length, at + rnd.nextInt(30)); sb.insert(at, sb.substring(at, e)) }
                    }
                }
                val r = runCatching { Rtf.read(sb.toString()) }
                assertTrue("${f.name} mutation $n: ${r.exceptionOrNull()}", r.isSuccess || r.exceptionOrNull() is java.io.IOException)
                r.getOrNull()?.let { m -> Rtf.read(Rtf.write(m)) }
            }
        }
    }

    private fun models(): List<Pair<String, DocModel>> {
        val out = ArrayList<Pair<String, DocModel>>()
        for (f in files()) out += f.name to OldRtf.read(String(f.readBytes(), Charsets.ISO_8859_1))
        val corpus = File(System.getProperty("corpus.dir") ?: "src/test/resources/corpus")
        for (f in corpus.listFiles()!!.filter { it.extension in setOf("docx", "odt", "md", "txt") }.sortedBy { it.name })
            out += f.name to Formats.readDoc(f.inputStream(), f.extension)
        // Every list level, both list kinds, pictures, tables with widths, links, colours and characters beyond Latin-1.
        val png = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(java.awt.image.BufferedImage(30, 20, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val m = DocModel(buildList {
            for (l in 0..9) { add(Para(PStyle.BULLET, "b$l").also { it.level = l }); add(Para(PStyle.NUMBER, "n$l").also { it.level = l }) }
            add(Para(PStyle.TITLE, "Title")); add(Para(PStyle.QUOTE, "Quote")); add(Para(PStyle.CODE, "code\tx"))
            add(Para(PStyle.BODY, listOf(Run("a", b = true, size = 13.5f, color = 0xFF123456.toInt(), font = "Cambria"), Run("b", hl = 0xFFFFFF00.toInt(), va = 1),
                Run(" link", link = "https://x.y/{z}"), Run(" mark", link = "#here", u = true, strike = true), Run(" 😀 € ε {}\\", i = true, va = 2, font = "Odd{;}\\Font"))).also { it.align = 3 })
            add(Para().also { p -> ImageBlock.from(png, 0.35f)?.let { p.image = it }; p.align = 1 })
            add(Para().also { it.table = TableData(listOf(listOf("a", "b", "c"), listOf("1", "2")), true, listOf(1f, 2f, 3f)) })
            add(Para().also { it.table = TableData(listOf(listOf("x")), false) })
            add(Para().also { it.table = TableData(emptyList()) })
            add(Para(PStyle.BODY, listOf(Run("kept "), Run("gone", rev = 2), Run("new", rev = 1))))
        })
        out += "built" to m
        return out
    }

    /** A file that the Rust writer made says the same to both readers, and the same as the model that it came from. */
    @Test fun writesTheSameWords() {
        for ((name, m) in models()) assertEquals(words(m, false).joinToString("\n"), words(RustDoc.readRtf(RustDoc.writeRtf(m), keepChanges = true), false).joinToString("\n"), name)
    }
}
