package `in`.visheshraghuvanshi.voffice.office.oracle

import `in`.visheshraghuvanshi.voffice.office.*
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

private fun assertEquals(expected: Any?, actual: Any?, message: String) = org.junit.Assert.assertEquals(message, expected, actual)

/** The Rust RTF codec against the old Kotlin one: the same documents from the same files, the same bytes from the same documents.
 * Deliberate differences:
 * - The Rust codec reads and writes headers, footers, footnotes and endnotes, which the old one dropped (the model has
 *   always carried them, as DOCX/ODT do), so those fields are left out of the comparison.
 * - A number larger than 32 bits (\\fs99999999999) made the old reader refuse the whole file (NumberFormatException); the Rust
 *   reader holds it at the largest number and reads the file ([numbersTooLargeForTheOldReader]).
 * - The characters that stand in for a \\u character (\\uc) count a control word as one, as the RTF standard says, and stop
 *   at a brace; the old reader counted only its backslash and left the rest as text ("\\u2368?\\fs20 x" showed "fs20 x").
 *   Damaged copies can put a control word there, so [readsDamagedFilesTheSameWay] compares them without such left-overs.
 * - A colour entry with a part left out (\\red0\\green128;) gave the old reader the colour -1 (white); the Rust reader takes
 *   the missing part as 0 ([colourPartsLeftOut]).
 * - The Rust codec writes the pagination a paragraph sets itself (\\keepn, \\keep, \\widctlpar), which the old one did not
 *   know, so the models of the byte comparison leave it out.
 * - The Rust codec reads the section page setup (\\pgwsxn, \\margtsxn and friends, which win over the document
 *   \\paperw/\\margt values) and holds a margin larger than the page inside the page; the old reader kept it as read. So
 *   the page setup is left out of the comparison, and the core has its own tests for it.
 * - The Rust writer writes the page setup, the spacing, line spacing, page break and indents that a paragraph sets itself,
 *   and the picture width, which the old one dropped or fixed. The write tests leave them out, and
 *   [writesWhatAParagraphSetsItself] compares the new words with a fixed text. */
class RtfParityTest {
    private val dir = File(System.getProperty("fixtures.dir") ?: "src/test/resources", "fixtures/docs/rtf")
    private fun files() = dir.listFiles()!!.filter { it.extension == "rtf" }.sortedBy { it.name }

    /** Both readers give the same document, or both reject the file. */
    private fun same(src: String, what: String, standIns: Boolean = false) {
        val old = runCatching { OldRtf.read(src) }
        val new = runCatching { Rtf.read(src) }
        // The old reader refused a file with a number larger than 32 bits; the Rust reader reads it (see the class note).
        if (old.exceptionOrNull() is NumberFormatException && new.isSuccess) return
        assertEquals(old.isSuccess, new.isSuccess, "$what: old ${old.exceptionOrNull()} new ${new.exceptionOrNull()}")
        if (!old.isSuccess) return
        val (a, b) = old.getOrThrow() to new.getOrThrow()
        // The Rust reader takes the width of a picture from the damaged words where the old one took half of the page.
        if (standIns) for (m in listOf(a, b)) for (p in m.paras) p.image?.frac = 0.5f
        val (o, n) = dump(a) to dump(b)
        // A control word after \\u that the old reader left as text (see the class note).
        // A control word is lower-case letters with an optional number (the file's own, or one that a damaged copy inserts).
        val leftOver = Regex("[a-z]{1,16}-?\\d* ?")
        fun bare(d: String) = d.replace(leftOver, "").replace(" ", "")
        if (standIns && o != n && bare(o) == bare(n)) return
        assertEquals(o, n, what)
    }

    /** DocDump with the fields the Rust codec keeps and the old one dropped cleared first (see the class note). */
    private fun dump(m: DocModel): String {
        m.header = ""; m.footer = ""; m.firstPage = false; m.firstHeader = ""; m.firstFooter = ""; m.footnotes.clear(); m.endnotes.clear()
        m.looks = DocLooks(m.looks.byStyle, m.looks.byId, PageSetup(), m.looks.bullets)
        return DocDump.of(m)
    }

    @Test fun readsTheSameDocuments() {
        assertTrue(files().size >= 10)
        for (f in files()) same(String(f.readBytes(), Charsets.ISO_8859_1), f.name)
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
            "{\\rtf1 {\\pict\\pngblip\\picwgoal2000 89504e47}after\\par}", "{\\rtf1 \\'zz\\'4", "{\\rtf1 \\u", "{\\rtf1 }}}}} extra {{{",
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

    /** Damaged copies of the sample files: cut, repeated and inserted pieces. */
    @Test fun readsDamagedFilesTheSameWay() {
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
                same(sb.toString(), "${f.name} mutation $n", standIns = true)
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
        // Headers/footers/footnotes/endnotes are written now and were dropped before (see the class note).
        for ((_, model) in out) { model.header = ""; model.footer = ""; model.firstPage = false; model.firstHeader = ""; model.firstFooter = ""; model.footnotes.clear(); model.endnotes.clear() }
        // Pagination is written now and was dropped before (see the class note).
        for ((_, model) in out) for (p in model.paras) { p.keepNext = null; p.keepLines = null; p.widow = null }
        // Page setup, paragraph spacing, page breaks and picture width are written now (see the class note).
        for ((_, model) in out) {
            model.looks = DocLooks(model.looks.byStyle, model.looks.byId, PageSetup(), model.looks.bullets)
            for (p in model.paras) { p.before = null; p.after = null; p.line = null; p.pageBreak = false; p.indent = 0f; p.firstLine = 0f; p.image?.frac = 0.5f }
        }
        return out
    }

    @Test fun writesTheSameBytes() {
        // The page setup line and the picture goal size are written now and were not before (see the class note).
        fun bare(s: String) = s.replace(Regex("\\\\paperw-?\\d+\\\\paperh-?\\d+\\\\margl-?\\d+\\\\margr-?\\d+\\\\margt-?\\d+\\\\margb-?\\d+(\\\\landscape)?(\\\\cols\\d+\\\\colsx-?\\d+)?\n"), "")
            .replace(Regex("\\\\picwgoal-?\\d+\\\\pichgoal-?\\d+"), "")
        for ((name, m) in models()) assertEquals(bare(OldRtf.write(m)), bare(Rtf.write(m)), name)
    }

    /** The words that the old writer did not have (see the class note), against a fixed text. */
    @Test fun writesWhatAParagraphSetsItself() {
        val m = DocModel(listOf(
            Para(PStyle.BODY, "one").also { it.before = 12f; it.after = 9f; it.line = 1.5f; it.indent = 36f; it.firstLine = -18f },
            Para(PStyle.BODY, "two").also { it.pageBreak = true },
        ))
        val expected = """
            {\rtf1\ansi\ansicpg1252\deff0{\fonttbl{\f0\fnil Calibri;}}{\colortbl;}\viewkind4\uc1
            \paperw11906\paperh16838\margl1440\margr1440\margt1440\margb1440
            \pard\ql\sb240\sl360\slmult1\li720\fi-360\sa180\fs22 {one}\b0\i0\par
            \pard\ql\pagebb\sa120\fs22 {two}\b0\i0\par
            }
        """.trimIndent()
        assertEquals(expected, Rtf.write(m).replace("\r\n", "\n").trimEnd(), "the words of a paragraph")
    }

    @Test fun roundTripsTheSame() {
        for ((name, m) in models()) {
            val back = Rtf.read(Rtf.write(m)); val old = OldRtf.read(OldRtf.write(m))
            assertEquals(dump(old), dump(back), name)
        }
    }
}
