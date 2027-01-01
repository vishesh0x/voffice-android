package `in`.visheshraghuvanshi.voffice.office.oracle

import `in`.visheshraghuvanshi.voffice.office.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

private fun assertEquals(expected: Any?, actual: Any?, message: String) = org.junit.Assert.assertEquals(message, expected, actual)

/**
 * The Rust .docx codec against the old Kotlin one, kept as an independent reader. The Rust codec now reads more than the old one
 * (more heading levels, list levels, damaged XML, header art, fonts), so the two are compared on what both must agree on: the
 * text of each paragraph, table cell, footnote and comment. Where the old reader opens a file, the new one opens it too with the
 * same text, and a file that Voffice writes opens in the old reader with the same text.
 */
class DocxParityTest {
    private val dir = File("src/test/resources/fixtures/docs/docx")
    private val corpus = File(System.getProperty("corpus.dir") ?: "src/test/resources/corpus")
    private fun files() = (dir.listFiles()!! + corpus.listFiles()!!).filter { it.extension == "docx" }.sortedBy { it.name }

    private val modes = listOf(Triple(false, false, "accept"), Triple(true, false, "reject"), Triple(false, true, "keep"), Triple(true, true, "reject+keep"))

    /**
     * The old reader made endnotes footnotes, all numbered in the order they are referenced; the new one keeps endnotes apart
     * (marks ⁱ, ⁱⁱ...). For the comparison the new model's notes are numbered the old way: each mark, footnote or endnote, takes
     * the next number in reading order, and the notes are listed in that order.
     */
    private fun oldNotes(m: DocModel): Pair<(String) -> String, List<String>> {
        if (m.endnotes.isEmpty()) return Pair({ t: String -> t }, m.footnotes.toList())
        val all = ArrayList<String>()
        val digits = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        /** Writes [t] to [to] with the new marks, and puts the text of each note that it refers to in the list. */
        fun number(t: String, to: StringBuilder) = with(to) {
            var i = 0
            while (i < t.length) {
                val c = t[i]
                val kind = if (c in digits) 1 else if (Notes.isEndMark(c)) 2 else 0
                if (kind == 0) { append(c); i++; continue }
                var j = i
                while (j < t.length && (if (kind == 1) t[j] in digits else Notes.isEndMark(t[j]))) j++
                val mark = t.substring(i, j)
                val n = if (kind == 1) Notes.number(mark) else documents.core.endnoteNumber(mark)
                val list = if (kind == 1) m.footnotes else m.endnotes
                if (n in 1..list.size) { all += list[n - 1]; append(Notes.sup(all.size)) } else append(mark)
                i = j
            }
        }
        // Number the marks in reading order first, so the list is complete.
        val unread = StringBuilder()
        for (p in m.paras) { number(p.text, unread); p.table?.let { t -> for (row in t.cells) for (cell in row) number(cell, unread) } }
        val notes = all.toList(); all.clear()
        return Pair({ t: String -> buildString { number(t, this) } }, notes)
    }

    /** The text of a document: each paragraph, picture, table cell, footnote and comment on its own line. */
    private fun text(m: DocModel): String = buildString {
        val (fix, notes) = oldNotes(m)
        fun para(p: Para) {
            append(fix(p.text).trimEnd()).append('\n')
            if (p.image != null) append("[picture]\n")
            // Merged cells: the Rust reader keeps the covered cells empty in their place, the old one packed the row; so empty
            // cells are left out on both sides.
            p.table?.let { t -> for (row in t.cells) append("| ").append(row.map { fix(it).trim() }.filter { it.isNotEmpty() }.joinToString(" | ")).append('\n') }
        }
        m.paras.forEach(::para)
        notes.forEach { append("note ").append(it.trim()).append('\n') }
        m.comments.forEach { append("comment ").append(it.text.trim()).append('\n') }
    }.lines().filter { it.isNotBlank() }.joinToString("\n").replace('\uFFFD', '?')
        .let { s -> buildString { for (ch in s) append(if (Character.isSurrogate(ch)) '?' else ch) } }

    /** Where the old reader opens the file, the new one opens it too, with the same text. */
    private fun same(bytes: ByteArray, what: String, all: Boolean = true) {
        for ((reject, keep, mode) in if (all) modes else modes.take(1)) {
            val old = runCatching { OldDocx.read(ByteArrayInputStream(bytes), reject, keep) }
            if (old.isFailure) continue
            val new = runCatching { Docx.read(ByteArrayInputStream(bytes), reject, keep) }
            assertTrue("$what $mode: the old reader opens it, the new one fails: ${new.exceptionOrNull()}", new.isSuccess)
            // Text after a page break that stands in a paragraph starts the next page, as in Word and LibreOffice, so the new reader makes a
            // paragraph of it. The old reader left it on the page before the break. So for a file with such a break, the line ends do not
            // count; all the text must still be the same and in the same order.
            val cut = new.getOrThrow().paras.any { it.pageBreak && !it.isBlock }
            fun shown(m: DocModel) = text(m).let { if (cut) it.replace("\n", "") else it }
            assertEquals(shown(old.getOrThrow()), shown(new.getOrThrow()), "$what $mode")
        }
    }

    @Test fun readsTheSameDocuments() {
        assertTrue(files().size >= 15)
        for (f in files()) same(f.readBytes(), f.name)
        // Word files from elsewhere, when a folder of them is given (they are not kept in the repository).
        System.getenv("DOCX_DIR")?.let { d -> File(d).walk().filter { it.extension == "docx" }.sortedBy { it.name }.forEach { same(it.readBytes(), it.name) } }
    }

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> for ((n, b) in entries) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return bo.toByteArray()
    }

    private fun unzip(b: ByteArray): List<Pair<String, ByteArray>> {
        val out = ArrayList<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(b)).use { z -> var e = z.nextEntry; while (e != null) { out += e.name to z.readBytes(); e = z.nextEntry } }
        return out
    }

    private fun doc(body: String, vararg extra: Pair<String, Any>) = zip(listOf("word/document.xml" to
        ("<?xml version=\"1.0\"?><w:document xmlns:w=\"w\" xmlns:r=\"r\"><w:body>$body</w:body></w:document>").toByteArray()) +
        extra.map { (n, v) -> n to if (v is ByteArray) v else v.toString().toByteArray() })

    @Test fun readsTrickyInput() {
        val png = ByteArrayOutputStream().also { javax.imageio.ImageIO.write(java.awt.image.BufferedImage(30, 20, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val rels = "word/_rels/document.xml.rels" to "<Relationships><Relationship Id=\"i1\" Target=\"media/a.png\"/><Relationship Id=\"i2\" Target=\"/word/media/bad.png\"/>" +
            "<Relationship Id=\"h1\" Target=\"header1.xml\"/><Relationship Id=\"l1\" Target=\"https://x.y/?a&amp;b\"/></Relationships>"
        fun picture(id: String, cx: String = "2865755") = "<w:r><w:drawing><wp:inline><wp:extent cx=\"$cx\" cy=\"1\"/><a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed=\"$id\"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"
        val bad = png.copyOf(60)   // a PNG header with no picture after it
        val cases = listOf(
            doc("<w:p><w:r><w:t>plain</w:t></w:r></w:p>"),
            doc(""), doc("<w:p/>"), zip(listOf("word/document.xml" to "<w:document/>".toByteArray())), zip(listOf("x.xml" to "<a/>".toByteArray())),
            "not a zip".toByteArray(), ByteArray(0), "<?xml version=\"1.0\"?><office:document/>".toByteArray(),
            doc("<w:p><w:r><w:t>a &amp; &#x41;&#66; &lt;b&gt; &quot;q&apos; \r\nline</w:t></w:r></w:p>"),
            doc("<w:p><w:r><w:t>broken &nbsp; entity</w:t></w:r></w:p>"), doc("<w:p><w:r><w:t>unclosed"), doc("<w:p></w:r></w:p>"),
            doc("<w:p><w:pPr><w:pStyle w:val=\"Heading2\"/><w:jc w:val=\"end\"/><w:spacing w:before=\"0x10\" w:after=\" 120 \" w:line=\"NaN\"/><w:ind w:left=\"1e3\" w:hanging=\"-20\"/></w:pPr><w:r><w:t>x</w:t></w:r></w:p>"),
            doc("<w:p><w:pPr><w:numPr><w:ilvl w:val=\"12\"/><w:numId w:val=\"3\"/></w:numPr></w:pPr><w:r><w:t>li</w:t></w:r></w:p><w:p><w:pPr><w:numPr><w:numId w:val=\"0\"/></w:numPr></w:pPr><w:r><w:t>no</w:t></w:r></w:p>",
                "word/numbering.xml" to "<w:numbering><w:abstractNum w:abstractNumId=\"7\"><w:lvl w:ilvl=\"0\"><w:numFmt w:val=\"decimal\"/></w:lvl><w:lvl w:ilvl=\"12\"><w:numFmt w:val=\"none\"/></w:lvl></w:abstractNum><w:num w:numId=\"3\"><w:abstractNumId w:val=\"7\"/></w:num></w:numbering>"),
            doc("<w:p><w:r><w:rPr><w:b w:val=\"false\"/><w:i/><w:u w:val=\"none\"/><w:color w:val=\"-FFFFF\"/><w:sz w:val=\"0x1Fp1\"/><w:highlight w:val=\"darkCyan\"/><w:shd w:fill=\"ZZZZZZ\"/></w:rPr><w:t>f</w:t></w:r><w:r><w:rPr><w:shd w:fill=\"12AB34\"/><w:vertAlign w:val=\"subscript\"/><w:dstrike/></w:rPr><w:t>g</w:t></w:r></w:p>"),
            doc("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p><w:p><w:r><w:t>after</w:t><w:br w:type=\"page\"/></w:r></w:p><w:p><w:r><w:br/><w:cr/><w:tab/><w:t>x</w:t></w:r></w:p><w:p/>"),
            doc("<w:p>${picture("i1")}</w:p><w:p>${picture("i2", "x")}</w:p><w:p><w:r><w:br w:type=\"page\"/></w:r>${picture("i2")}</w:p><w:p><w:r><w:t>next</w:t></w:r></w:p>" +
                "<w:p><w:pPr><w:pageBreakBefore/></w:pPr>${picture("i2")}</w:p><w:p><w:r><w:t>t</w:t></w:r>${picture("i2")}</w:p><w:p>${picture("missing")}</w:p>",
                rels, "word/media/a.png" to png, "word/media/bad.png" to bad),
            doc("<w:tbl><w:tblPr><w:tblStyle w:val=\"LightGRİD\"/></w:tblPr><w:tblGrid><w:gridCol w:w=\"100\"/><w:gridCol w:w=\"x\"/></w:tblGrid><w:tr><w:tc><w:p><w:r><w:t>a</w:t></w:r></w:p><w:p>${picture("i2")}</w:p></w:tc><w:tc><w:p>${picture("i2")}</w:p><w:p>${picture("i2")}</w:p></w:tc></w:tr><w:tr/></w:tbl>",
                rels, "word/media/bad.png" to bad),
            doc("<w:tbl><w:tr><w:tc><w:tcPr><w:tcBorders><w:top w:val=\"nil\"/><w:left w:val=\"none\"/><w:bottom w:sz=\"0\"/><w:right w:val=\"nil\"/></w:tcBorders></w:tcPr><w:p><w:r><w:t>x</w:t></w:r></w:p></w:tc></w:tr></w:tbl>"),
            doc("<w:tbl/><w:tbl><w:tblPr><w:tblBorders><w:top w:val=\"single\"/></w:tblBorders></w:tblPr><w:tr><w:tc><w:sdt><w:sdtContent><w:p><w:r><w:t>in sdt</w:t></w:r></w:p></w:sdtContent></w:sdt></w:tc></w:tr></w:tbl>"),
            doc("<w:p><w:commentRangeStart w:id=\"1\"/><w:r><w:t>quoted</w:t></w:r><w:commentRangeEnd w:id=\"1\"/><w:r><w:commentReference w:id=\"1\"/></w:r></w:p><w:p>${picture("i2")}<w:r><w:commentReference w:id=\"2\"/></w:r></w:p>" +
                "<w:tbl><w:tr><w:tc><w:p><w:commentRangeStart w:id=\"3\"/><w:r><w:t>cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl><w:p><w:r><w:t>end</w:t></w:r></w:p>",
                rels, "word/media/bad.png" to bad,
                "word/comments.xml" to "<w:comments><w:comment w:id=\"1\" w:author=\"A\" w:date=\"d\"><w:p><w:r><w:t> one </w:t></w:r></w:p></w:comment><w:comment w:id=\"2\"><w:p/></w:comment><w:comment w:id=\"3\"/><w:comment w:id=\"9\"/></w:comments>"),
            // Two comments with the same id: the old reader kept the last, the Rust reader keeps the first (a known difference).
            doc("<w:p><w:ins w:author=\"I\"><w:r><w:t>new</w:t></w:r></w:ins><w:del><w:r><w:delText>old</w:delText></w:r></w:del><w:hyperlink r:id=\"l1\"><w:ins><w:r><w:t>L</w:t></w:r></w:ins></w:hyperlink><w:hyperlink w:anchor=\"bm\"><w:r><w:t>B</w:t></w:r></w:hyperlink></w:p>" +
                "<w:tbl><w:tr><w:tc><w:p><w:del><w:r><w:delText>tdel</w:delText></w:r></w:del><w:ins><w:tbl><w:tr><w:tc><w:p><w:ins><w:r><w:t>nested</w:t></w:r></w:ins></w:p></w:tc></w:tr></w:tbl></w:ins></w:p></w:tc></w:tr></w:tbl>", rels),
            doc("<w:p><w:r><w:t>s</w:t><w:footnoteReference w:id=\"1\"/><w:endnoteReference w:id=\"1\"/><w:footnoteReference w:id=\"7\"/></w:r></w:p>",
                "word/footnotes.xml" to "<w:footnotes><w:footnote w:type=\"separator\" w:id=\"1\"/><w:footnote w:id=\"1\"><w:p><w:r><w:t>foot</w:t></w:r></w:p><w:p><w:r><w:t>two</w:t></w:r></w:p></w:footnote></w:footnotes>",
                "word/endnotes.xml" to "<w:endnotes><w:endnote w:id=\"1\"><w:p><w:r><w:t>end</w:t></w:r></w:p></w:endnote></w:endnotes>"),
            doc("<w:p/><w:sectPr><w:headerReference w:type=\"first\" r:id=\"h1\"/><w:footerReference w:type=\"even\" r:id=\"zz\"/><w:titlePg w:val=\"on\"/><w:pgSz w:w=\"-5\" w:h=\"99999999\"/><w:pgMar w:left=\"20000\" w:right=\"20000\"/><w:cols w:num=\"9\" w:space=\"9999\"/></w:sectPr>",
                rels, "word/header1.xml" to "<w:hdr><w:p><w:fldSimple w:instr=\" page \\* MERGEFORMAT\"><w:r><w:t>9</w:t></w:r></w:fldSimple><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> SECTIONPAGES </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r><w:r><w:t>5</w:t></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:fldChar w:fldCharType=\"end\"/></w:r><w:r><w:t>x</w:t></w:r></w:p><w:p><w:r><w:pict><v:shape><v:textpath string=\" \"/></v:shape><v:textpath string=\"DRAFT\"/></w:pict></w:r></w:p></w:hdr>"),
            doc("<w:p/><w:sectPr><w:headerReference w:type=\"default\" r:id=\"h1\"/></w:sectPr>", rels, "word/header1.xml" to "<w:hdr><w:p>broken"),
            doc("<w:p/>", "word/footnotes.xml" to "<w:footnotes><unclosed>"), doc("<w:p/>", "word/comments.xml" to "&bad;"), doc("<w:p/>", "word/_rels/document.xml.rels" to "<"),
            doc("<w:p><w:pPr><w:pStyle w:val=\"Mine\"/></w:pPr><w:r><w:rPr><w:rStyle w:val=\"Strong\"/></w:rPr><w:t>styled</w:t></w:r></w:p><w:p><w:pPr><w:pStyle w:val=\"missing\"/></w:pPr></w:p>",
                "word/styles.xml" to "<w:styles><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:asciiTheme=\"majorHAnsi\"/><w:sz w:val=\"22\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"160\" w:line=\"259\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
                    "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Base\"><w:name w:val=\"Normal\"/><w:pPr><w:jc w:val=\"both\"/><w:pBdr><w:bottom w:val=\"single\" w:color=\"auto\"/></w:pBdr><w:contextualSpacing w:val=\"0\"/></w:pPr></w:style>" +
                    "<w:style w:type=\"paragraph\" w:styleId=\"Mine\"><w:name w:val=\"heading 1\"/><w:basedOn w:val=\"Mine\"/><w:pPr><w:spacing w:line=\"360\" w:lineRule=\"exact\"/></w:pPr><w:rPr><w:b/><w:color w:val=\"auto\"/><w:sz w:val=\"40\"/></w:rPr></w:style>" +
                    "<w:style w:type=\"paragraph\" w:styleId=\"Quote\"><w:basedOn w:val=\"Base\"/><w:pPr><w:numPr><w:numId w:val=\"1\"/></w:numPr></w:pPr></w:style>" +
                    "<w:style w:type=\"character\" w:styleId=\"Strong\"><w:basedOn w:val=\"Strong\"/><w:rPr><w:b/><w:rFonts w:hAnsiTheme=\"minorHAnsi\"/><w:color w:val=\"00FF00\"/></w:rPr></w:style></w:styles>",
                "word/theme/theme1.xml" to "<a:theme><a:themeElements><a:fontScheme><a:majorFont><a:latin typeface=\"Major Face\"/></a:majorFont><a:minorFont><a:latin typeface=\" \"/></a:minorFont></a:fontScheme></a:themeElements></a:theme>"),
            doc("<w:p/>", "word/styles.xml" to "<broken"),
            doc("<w:p><w:r><w:t>€ 😀 ε</w:t></w:r></w:p>"),
            zip(listOf("word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-16\"?><w:document><w:body><w:p><w:r><w:t>wide</w:t></w:r></w:p></w:body></w:document>".toByteArray(Charsets.UTF_16))),
            zip(listOf("word/document.xml" to "<?xml version=\"1.0\" encoding=\"windows-1252\"?><w:document><w:body><w:p><w:r><w:t>\u0080 caf\u00e9</w:t></w:r></w:p></w:body></w:document>".toByteArray(Charsets.ISO_8859_1))),
            zip(listOf("word/document.xml" to "<?xml version=\"1.0\" encoding=\"x-unknown\"?><w:document/>".toByteArray())),
            zip(listOf("word/document.xml" to "\uFEFF<w:document><w:body><w:p><w:r><w:t>bom</w:t></w:r></w:p></w:body></w:document>".toByteArray())),
        )
        cases.forEachIndexed { i, c -> same(c, "case $i") }
    }

    /** Damaged copies of the sample files: the document part cut, repeated and given pieces of XML; and the zip bytes themselves. */
    @Test fun readsDamagedFilesTheSameWay() {
        val rnd = Random(11)
        val bits = listOf("<", ">", "</w:p>", "<w:p>", "<w:tbl>", "</w:tc>", "&", "&#xD800;", "<w:ins>", "<w:del>", "<w:br w:type=\"page\"/>", "\"", "<!--", "]]>", "<?xml version=\"1.0\"?>", "\u0000")
        for (f in files()) {
            val parts = unzip(f.readBytes())
            val at = parts.indexOfFirst { it.first == "word/document.xml" }
            if (at < 0) continue
            val src = String(parts[at].second, Charsets.UTF_8)
            repeat(25) { n ->
                val sb = StringBuilder(src)
                repeat(1 + rnd.nextInt(3)) {
                    val k = rnd.nextInt(sb.length + 1)
                    when (rnd.nextInt(3)) {
                        0 -> sb.delete(k, minOf(sb.length, k + rnd.nextInt(60)))
                        1 -> sb.insert(k, bits[rnd.nextInt(bits.size)])
                        else -> { val e = minOf(sb.length, k + rnd.nextInt(200)); sb.insert(k, sb.substring(k, e)) }
                    }
                }
                val copy = parts.toMutableList(); copy[at] = parts[at].first to sb.toString().toByteArray()
                same(zip(copy), "${f.name} xml mutation $n", all = n % 5 == 0)
            }
            val raw = f.readBytes()
            repeat(10) { n ->
                val b = raw.copyOf(if (n % 3 == 0) rnd.nextInt(raw.size) else raw.size)
                if (b.isNotEmpty()) repeat(1 + rnd.nextInt(3)) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() }
                same(b, "${f.name} byte mutation $n", all = false)
            }
        }
    }

    private fun models(): List<Pair<String, DocModel>> {
        val out = ArrayList<Pair<String, DocModel>>()
        for (f in files()) for ((reject, keep, mode) in modes.take(3)) out += "${f.name} $mode" to OldDocx.read(f.inputStream(), reject, keep)
        for (f in corpus.listFiles()!!.filter { it.extension in setOf("odt", "md", "txt", "rtf") }.sortedBy { it.name })
            out += f.name to Formats.readDoc(f.inputStream(), f.extension)
        val png = ByteArrayOutputStream().also { javax.imageio.ImageIO.write(java.awt.image.BufferedImage(30, 20, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val m = DocModel(buildList {
            for (l in 0..9) { add(Para(PStyle.BULLET, "b$l").also { it.level = l }); add(Para(PStyle.NUMBER, "n$l").also { it.level = l }) }
            add(Para(PStyle.TITLE, "Title")); add(Para(PStyle.QUOTE, "Quote")); add(Para(PStyle.CODE, "code\tx\n")); add(Para(PStyle.SUBTITLE, "Sub")); add(Para(PStyle.H4, "h4"))
            add(Para(PStyle.BODY, listOf(Run("a", b = true, size = 13.75f, color = 0xFF123456.toInt(), font = "Cam\"bria&"), Run("b", hl = 0xFFFFFF00.toInt(), va = 1),
                Run(" link", link = "https://x.y/{z}&q"), Run(" more", link = "https://x.y/{z}&q"), Run(" mark", link = "#here", u = true, strike = true),
                Run(" 😀 € ε <>\\", i = true, va = 2, font = "Odd"), Run("¹ note²", link = "https://n.o"), Run(" «First Name» «x» «» «${"y".repeat(70)}» ««z»» end"))).also {
                it.align = 3; it.before = 3.33f; it.line = 1.37f; it.indent = 12.6f; it.firstLine = -7.3f; it.pageBreak = true })
            add(Para(PStyle.BODY, "first line").also { it.firstLine = 9.99f; it.after = 0f; it.align = 2 })
            add(Para().also { p -> ImageBlock.from(png, 0.35f)?.let { p.image = it }; p.align = 1 })
            add(Para().also { p -> ImageBlock.from(png, 1f)?.let { p.image = it } })
            add(Para().also { it.table = TableData(listOf(listOf("a", "b¹", "c"), listOf("1", "2\nx")), true, listOf(1f, 2f, 3f)) })
            add(Para().also { it.table = TableData(listOf(listOf("x", "rich"), listOf("rich", "y")), false).also { t ->
                t.rich[TableData.richKey(0, 1)] = listOf(Para(PStyle.H1, listOf(Run("rich", b = true, link = "https://drop.me"))).also { it.align = 1; it.indent = 5f; it.styleId = "Heading1" })
                t.rich[TableData.richKey(1, 0)] = listOf(Para(PStyle.BODY, "stale")) } })
            add(Para(PStyle.BODY, listOf(Run("kept "), Run("gone", rev = 2), Run("new\tline", rev = 1), Run("¹", rev = 1))))
            add(Para().also { it.table = TableData(listOf(listOf("last"))) })
        })
        m.footnotes.addAll(listOf("first <note>", "second"))
        m.header = "Head {PAGE} of {PAGES}{PAGE}\n{PAGESX} {PAG"; m.footer = "Foot"; m.watermark = "CONFIDENTIAL DRAFT TEXT"
        m.firstPage = true; m.firstHeader = ""; m.firstFooter = "{PAGES}"
        m.revAuthor = "Rév & Co"
        m.comments += Comment("Asha  Rao 😀", "2026-01-01T00:00:00Z", "line one\nline two", m.paras[0], "q")
        m.comments += Comment("", "", "orphan", null, "")
        m.comments += Comment("𝒜b c d", " ", "second on first", m.paras[0], "")
        m.looks = DocLooks(m.looks.byStyle, m.looks.byId, PageSetup(842f, 595f, 50.4f, 60f, 70f, 80f, 3, 20.5f))
        out += "built" to m
        out += "built styles" to DocModel(listOf(Para(PStyle.BODY, "own").also { it.styleId = "Fancy" }, Para(PStyle.H1, "h").also { it.styleId = "Fancy" },
            Para(PStyle.H2, "std").also { it.styleId = "Heading2" }, Para(PStyle.QUOTE, "q").also { it.styleId = "Gone" }),
            DocLooks.Default.let { d -> DocLooks(d.byStyle, mapOf("Fancy" to Look(font = "F", sizePt = 9.25f, color = 0xFF00FF00.toInt(), bold = true, ruleBelow = 0xFF0000FF.toInt(), contextual = true, align = 1), "Heading2" to Look()), d.page) })
        out += "empty" to DocModel()
        return out
    }

    private fun write(m: DocModel) = ByteArrayOutputStream().also { Docx.write(m, it) }.toByteArray()

    /** A file that Voffice writes opens in the old reader with the same text as in Voffice. */
    @Test fun writtenFilesOpenInTheOldReader() {
        for ((name, m) in models()) for ((reject, keep, mode) in modes.take(3)) {
            val b = write(m)
            assertEquals(text(Docx.read(ByteArrayInputStream(b), reject, keep)), text(OldDocx.read(ByteArrayInputStream(b), reject, keep)), "$name $mode")
        }
    }
}
