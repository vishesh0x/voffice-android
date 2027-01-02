package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.placesOf
import `in`.visheshraghuvanshi.voffice.office.snap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The headers, the footers and the sections of Word files on the pages of print. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WordPagesTest {
    private val red = "FF0000"; private val blue = "0000FF"; private val green = "00C000"; private val pink = "FF00FF"; private val sky = "00C8FF"; private val gold = "C8A000"
    private fun m(rgb: String, text: String = "MM", size: Int = 40) = "<w:r><w:rPr><w:color w:val=\"$rgb\"/><w:sz w:val=\"$size\"/></w:rPr><w:t>$text</w:t></w:r>"
    private val tight = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>"
    private val brk = "<w:r><w:br w:type=\"page\"/></w:r>"
    private fun of(b: Bitmap, rgb: String) = box(b, rgb) ?: throw AssertionError("no $rgb")
    private fun shape(rgb: String, x: Int, y: Int, w: Int = 40, h: Int = 20) = "<w:r><w:drawing><wp:anchor behindDoc=\"0\"><wp:simplePos x=\"0\" y=\"0\"/><wp:positionH relativeFrom=\"page\"><wp:posOffset>${x * 12700}</wp:posOffset></wp:positionH><wp:positionV relativeFrom=\"page\"><wp:posOffset>${y * 12700}</wp:posOffset></wp:positionV><wp:extent cx=\"${w * 12700}\" cy=\"${h * 12700}\"/><wp:wrapNone/><wp:docPr id=\"1\" name=\"s\"/><a:graphic><a:graphicData uri=\"http://schemas.microsoft.com/office/word/2010/wordprocessingShape\"><wps:wsp><wps:cNvSpPr/><wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${w * 12700}\" cy=\"${h * 12700}\"/></a:xfrm><a:prstGeom prst=\"rect\"/><a:solidFill><a:srgbClr val=\"$rgb\"/></a:solidFill></wps:spPr><wps:bodyPr/></wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>"
    private fun ref(id: String, kind: String = "default") = "<w:${if (id[0] == 'f') "footer" else "header"}Reference w:type=\"$kind\" r:id=\"$id\"/>"
    private fun read(body: String, sect: String, vararg heads: Pair<String, String>) = Formats.readDoc(docx(body, heads = heads.toMap(), sect = sect).inputStream(), "docx")

    /** A letterhead: a word, a shape at a place on the sheet, and a table of two coloured cells 30 high. */
    private val letter = p(m(red) + shape(blue, 500, 10), tight) + "<w:tbl><w:tblPr><w:tblW w:w=\"4000\" w:type=\"dxa\"/><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid><w:gridCol w:w=\"2000\"/><w:gridCol w:w=\"2000\"/></w:tblGrid><w:tr><w:trPr><w:trHeight w:val=\"600\" w:hRule=\"exact\"/></w:trPr>" +
        listOf(green, pink).joinToString("") { "<w:tc><w:tcPr><w:tcW w:w=\"2000\" w:type=\"dxa\"/><w:shd w:val=\"clear\" w:fill=\"$it\"/></w:tcPr>${p("")}</w:tc>" } + "</w:tr></w:tbl>" + p("", tight)

    @Test fun aHeaderStandsAsTheFileHasIt() {
        val foot = p(m(gold, "Page ") + "<w:r><w:rPr><w:color w:val=\"$gold\"/><w:sz w:val=\"40\"/></w:rPr><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText> PAGE </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>" + m(gold, "1") + "<w:r><w:fldChar w:fldCharType=\"end\"/></w:r>", "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:jc w:val=\"right\"/></w:pPr>")
        val doc = read(p(m(sky), tight) + p(brk + m(sky), tight), section(heads = ref("h1") + ref("f1")), "h1" to letter, "f1" to foot)
        val all = pages(doc)
        assertEquals(2, all.size)
        for (b in all) {
            val word = of(b, red); val g = of(b, green); val k = of(b, pink)
            assertEquals("the header starts 20 under the edge", 50f, word.left.toFloat(), 3f); assertTrue("$word", word.top in 20..30)
            near("the shape is where the sheet has it", android.graphics.Rect(500, 10, 540, 30), of(b, blue))
            assertEquals(50f, g.left.toFloat(), 1.5f); assertEquals(100f, g.width().toFloat(), 1.5f); assertEquals(30f, g.height().toFloat(), 1.5f); assertEquals(150f, k.left.toFloat(), 1.5f)
            assertTrue("the text starts under a high header", of(b, sky).top > g.bottom)
            val f = of(b, gold)
            assertEquals("the footer is at the right", 550f, f.right.toFloat(), 4f); assertTrue("and 20 over the edge: $f", f.bottom in 765..780)
        }
        // The places that the editor uses are the same.
        assertEquals(of(all[0], sky).top.toFloat(), Docx.placesOf(doc).tops[0], 8f)
    }

    @Test fun theFirstPageAndEachSectionHaveTheirOwn() {
        val first = section(heads = ref("h1") + ref("h2", "first"), kind = "<w:titlePg/>").replace("<w:titlePg/>", "").replace("</w:sectPr>", "<w:titlePg/></w:sectPr>")
        val doc = read(p(t("a")) + p(brk + t("b")) + p(t("c"), "<w:pPr>$first</w:pPr>") + p(t("d")), section(heads = ref("h3")), "h1" to p(m(red)), "h2" to p(m(blue)), "h3" to p(m(green)))
        val all = pages(doc)
        assertEquals(3, all.size)
        for ((n, rgb) in listOf(blue, red, green).withIndex()) for (c in listOf(blue, red, green)) if (c == rgb) assertNotNull("page $n", box(all[n], c)) else assertNull("page $n has $c", box(all[n], c))
    }

    @Test fun aPageOnItsSideIsWider() {
        val doc = read(p(m(red), tight) + p(m(red), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>${section()}</w:pPr>") + p(m(blue), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:jc w:val=\"right\"/>${section(800, 600)}</w:pPr>") + p(m(green), tight), section())
        val all = sheets(doc)
        assertEquals(listOf(600 to 800, 800 to 600, 600 to 800), all.map { it.width to it.height })
        assertEquals(750f, of(all[1], blue).right.toFloat(), 4f)
        assertEquals(50f, of(all[2], green).left.toFloat(), 4f)
    }

    @Test fun columnsInTheMiddleOfAPage() {
        fun sect(cols: Int) = section(more = if (cols > 1) "<w:cols w:num=\"$cols\" w:space=\"400\"/>" else "", kind = "<w:type w:val=\"continuous\"/>")
        val doc = read(p(m(red), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>${sect(1)}</w:pPr>") + (1..5).joinToString("") { p(m(blue), tight) } + p(m(pink), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>${sect(2)}</w:pPr>") + p(m(green), tight), sect(1))
        val b = sheets(doc).single(); val r = of(b, red); val u = of(b, blue); val k = of(b, pink); val g = of(b, green)
        assertTrue("under the title", u.top >= r.bottom)
        assertEquals("the second column: (500 - 20) / 2 + 20 further", 310f, k.left.toFloat(), 4f)
        assertTrue("the columns are about the same height: $u $k", k.bottom <= u.bottom + 2 && k.bottom > u.bottom - 30)
        assertTrue("the text after them is under both", g.top >= u.bottom); assertEquals(50f, g.left.toFloat(), 4f)
    }

    @Test fun aLongParagraphGoesOnInTheNextColumn() {
        val b = sheets(read(p(m(red, "word ".repeat(150), 40), tight), section(more = "<w:cols w:num=\"2\" w:space=\"400\"/>")))[0]
        val r = of(b, red)
        assertTrue("from the first column into the second: $r", r.left < 60 && r.right > 400)
    }

    @Test fun theColourOfAParagraphGoesOnOnTheNextPage() {
        val all = sheets(read(p(t("word ".repeat(1500)), "<w:pPr><w:shd w:val=\"clear\" w:fill=\"$green\"/></w:pPr>"), section()))
        assertTrue(all.size > 1)
        for (b in all) assertEquals(500f, of(b, green).width().toFloat(), 8f)
    }

    private val col = "<w:r><w:br w:type=\"column\"/></w:r>"
    private fun cols(n: Int, kind: String = "") = section(more = "<w:cols w:num=\"$n\" w:space=\"400\"/>", kind = kind)

    @Test fun textAfterAColumnBreakStartsTheNextColumn() {
        for ((what, body) in listOf("in a paragraph" to p(m(red) + col + m(blue), tight), "at a start" to p(m(red), tight) + p(col + m(blue), tight))) {
            val b = sheets(read(body + p(m(green), tight), cols(2))).single(); val r = of(b, red); val u = of(b, blue); val g = of(b, green)
            assertEquals(what, 310f, u.left.toFloat(), 4f); assertEquals(what, r.top.toFloat(), u.top.toFloat(), 2f)
            assertTrue(what, g.left > 300 && g.top >= u.bottom)
        }
        // Word and LibreOffice: the end of the paragraph is an empty line at the top of the column.
        val b = sheets(read(p(m(red) + col, tight) + p(m(blue), tight), cols(2))).single()
        assertTrue("${of(b, blue)}", of(b, blue).let { it.left > 300 && it.top > of(b, red).top + 8 })
    }

    @Test fun aColumnBreakInTheLastColumnStartsAPage() {
        for (n in 1..2) {
            val all = sheets(read(p(m(red), tight) + (1..n).joinToString("") { p(col + m(blue), tight) }, cols(n)))
            assertEquals("$n columns", 2, all.size); assertEquals(50f, of(all[1], blue).left.toFloat(), 4f)
        }
    }

    @Test fun columnsWithABreakStayAsTheyAre() {
        val body = (1..3).joinToString("") { p(m(red), tight) } + p(col + m(blue), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/>${cols(2, "<w:type w:val=\"continuous\"/>")}</w:pPr>") + p(m(green), tight)
        val b = sheets(read(body, cols(1, "<w:type w:val=\"continuous\"/>"))).single()
        assertTrue("all three lines are in the first column", of(b, red).let { it.right < 300 && it.height() > 40 })
        assertEquals(310f, of(b, blue).left.toFloat(), 4f); assertTrue(of(b, green).top >= of(b, red).bottom)
    }

    @Test fun aSaveKeepsColumnBreaks() {
        val doc = read(p(t("One") + col + t("Two")) + p(t("End")), cols(2))
        assertEquals(listOf(false, true, false), doc.paras.map { it.colBreak })
        doc.paras[1] = doc.paras[1].snap().toPara()
        val out = java.io.ByteArrayOutputStream(); Docx.write(doc, out)
        val xml = java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { z -> generateSequence { z.nextEntry }.first { it.name == "word/document.xml" }; z.readBytes().decodeToString() }
        assertTrue(xml, "w:type=\"column\"" in xml && "pageBreakBefore" !in xml)
        doc.paras[1].pageBreak = false
        assertEquals("no break at all", false, doc.paras[1].colBreak)
    }

    private val narrow = "<w:cols w:num=\"2\" w:sep=\"1\" w:space=\"400\" w:equalWidth=\"0\"><w:col w:w=\"2000\" w:space=\"400\"/><w:col w:w=\"7600\"/></w:cols>"

    @Test fun columnsHaveTheirOwnWidths() {
        val right = "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/><w:jc w:val=\"right\"/></w:pPr>"
        val b = sheets(read(p(m(red), right) + p(col + m(blue), tight) + p(m(green), right), section(more = narrow))).single()
        assertEquals(150f, of(b, red).right.toFloat(), 4f); assertEquals(170f, of(b, blue).left.toFloat(), 4f); assertEquals(550f, of(b, green).right.toFloat(), 4f)
        // The line in the middle of the gap is as long as the longest column.
        fun dark(x: Int, y: Int) = b.getPixel(x, y).let { android.graphics.Color.red(it) < 200 && android.graphics.Color.blue(it) < 200 && android.graphics.Color.green(it) < 200 }
        fun line(y: Int) = (158..162).any { dark(it, y) }
        assertTrue(line(of(b, red).top) && line(of(b, green).bottom - 8)); assertTrue(!line(of(b, green).bottom + 40))
    }

    @Test fun aParagraphTakesTheWidthOfEachColumn() {
        val b = sheets(read(p(m(red, "word ".repeat(120), 40), tight) + p(m(blue), tight), section(more = narrow)))[0]
        var first = 0; var second = 0
        for (y in 0 until b.height) for (x in 0 until b.width) { val c = b.getPixel(x, y); if (android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 80) { if (x < 160) first = maxOf(first, x) else second = maxOf(second, x) } }
        assertTrue("in the first column: $first", first in 100..151); assertTrue("as wide as the second: $second", second in 480..551)
        assertTrue("${of(b, blue)}", of(b, blue).left > 165 && of(b, blue).top >= of(b, red).top)
    }

    @Test fun moreThanFourColumns() {
        val b = sheets(read((0..4).joinToString("") { p((if (it > 0) col else "") + m(if (it == 4) blue else red, "M"), tight) }, section(more = "<w:cols w:num=\"5\" w:space=\"200\"/>"))).single()
        assertEquals(50f + 4 * 102, of(b, blue).left.toFloat(), 4f)
    }

    @Test(timeout = 60_000) fun aColumnWithNoRoomForTheIndentsHasText() {
        val thin = narrow.replace("7600", "500").replace("2000", "7000")
        val all = sheets(read(p(m(red, "word ".repeat(300)), "<w:pPr><w:ind w:left=\"600\" w:right=\"400\"/></w:pPr>") + p(m(blue), tight), section(more = thin)))
        assertTrue("${all.size}", all.size in 2..20); assertNotNull(box(all.last(), blue))
    }

    private fun frame(rgb: String, attrs: String, val_: String = "single") = "<w:pgBorders $attrs>" + listOf("top", "left", "bottom", "right").joinToString("") { "<w:$it w:val=\"$val_\" w:sz=\"16\" w:space=\"24\" w:color=\"$rgb\"/>" } + "</w:pgBorders>"

    @Test fun linesStandAroundThePages() {
        val body = p(t("a")) + p(brk + t("b")) + p(brk + t("c"))
        for ((show, want) in listOf("" to listOf(true, true, true), "w:display=\"firstPage\"" to listOf(true, false, false), "w:display=\"notFirstPage\"" to listOf(false, true, true))) {
            val all = sheets(read(body, section(more = frame(red, "w:offsetFrom=\"page\" $show"))))
            assertEquals(show, want, all.map { box(it, red) != null })
            near(show, android.graphics.Rect(24, 24, 576, 776), of(all[want.indexOf(true)], red))
        }
        // From the text: 50 - 24 - 2.
        near("at the text", android.graphics.Rect(24, 24, 576, 776), of(sheets(read(p(t("a")), section(more = frame(blue, ""))))[0], blue))
        // Two lines with a gap between them.
        val b = sheets(read(p(t("a")), section(more = frame(red, "w:offsetFrom=\"page\"", "double"))))[0]
        fun red(x: Int) = b.getPixel(x, 400).let { android.graphics.Color.red(it) > 200 && android.graphics.Color.green(it) < 90 }
        assertEquals(listOf(true, false, true), listOf(24, 27, 29).map { red(it) })
    }

    @Test fun theSpaceBetweenParagraphsThatWordFinds() {
        fun line(rgb: String, ppr: String) = "<w:p><w:pPr>$ppr</w:pPr><w:r><w:rPr><w:b/><w:color w:val=\"$rgb\"/><w:sz w:val=\"40\"/></w:rPr><w:t>HHHH</w:t></w:r></w:p>"
        fun sp(t: String) = "<w:spacing w:line=\"240\" w:lineRule=\"auto\" $t/>"
        val no = sp("w:before=\"0\" w:after=\"0\""); val auto = sp("w:before=\"100\" w:beforeAutospacing=\"1\" w:after=\"100\" w:afterAutospacing=\"1\"")
        val ten = sp("w:before=\"200\" w:after=\"200\"")
        fun tops(vararg ppr: String): List<Int> {
            val doc = Formats.readDoc(docx(line("FF0000", ppr[0]) + line("0000FF", ppr[1]) + line("00C000", ppr[2])).inputStream(), "docx")
            val again = doc.paras.map { it.snap().toPara().tight }
            assertEquals("undo keeps it", doc.paras.map { it.tight }, again)
            val b = sheets(doc)[0]
            return listOf("FF0000", "0000FF", "00C000").map { box(b, it)!!.top }
        }
        val (a, b, c) = tops(no, no, no)
        val (d, e, f) = tops(auto, auto, auto)
        assertEquals("no space over the first one, 14 points between the others", listOf(a, b + 14, c + 28), listOf(d, e, f))
        val (g, h, i) = tops(ten, "$ten<w:contextualSpacing/>", ten)
        assertEquals("the second one has no space of its own", listOf(a + 10, b + 20, c + 30), listOf(g, h, i))
        val (k, l, m) = tops(ten, "$ten<w:contextualSpacing/>", "$ten<w:contextualSpacing/>")
        assertEquals("the last two have none between them", listOf(a + 10, b + 20, c + 20), listOf(k, l, m))
    }

    /** A section that starts on a right page has an empty page before it where the page before is a right one too, and the headers follow the numbers. */
    @Test fun leftAndRightPages() {
        fun doc(kind: String, first: Int?) = Formats.readDoc(docx(p(m(gold)) + p(t("c"), "<w:pPr>${section(heads = ref("h1") + ref("h2", "even"))}</w:pPr>") + p(m(sky)),
            sect = section(heads = ref("h3") + ref("h4", "even"), kind = "<w:type w:val=\"$kind\"/>").replace("</w:sectPr>", (if (first != null) "<w:pgNumType w:start=\"$first\"/>" else "") + "</w:sectPr>"),
            heads = mapOf("h1" to p(m(red)), "h2" to p(m(blue)), "h3" to p(m(green)), "h4" to p(m(pink))), settings = "<w:evenAndOddHeaders/>").inputStream(), "docx")
        fun colours(b: Bitmap) = listOf(gold, sky, red, blue, green, pink).filter { box(b, it) != null }
        assertEquals("the next page is a left one", listOf(listOf(gold, red), listOf(sky, pink)), pages(doc("evenPage", null)).map { colours(it) })
        assertEquals("an empty page", listOf(listOf(gold, red), emptyList(), listOf(sky, green)), pages(doc("oddPage", null)).map { colours(it) })
        assertEquals("page 8 is a left one", listOf(listOf(gold, red), listOf(sky, pink)), pages(doc("nextPage", 8)).map { colours(it) })
    }

    @Test fun textStandsInTheMiddleOrAtTheBottomOfItsPage() {
        fun at(v: String, body: String = p(m(red), tight) + p(m(blue), tight)) = pages(read(body, section().replace("</w:sectPr>", "<w:vAlign w:val=\"$v\"/></w:sectPr>")))
        val top = at("top")[0]; val mid = at("center")[0]; val low = at("bottom")[0]
        val a = of(top, red).top; val down = of(low, red).top - a
        assertTrue("$down", down > 400); assertEquals(a + down / 2f, of(mid, red).top.toFloat(), 1.5f)
        assertEquals("the lines stay together", (of(top, blue).top - a).toFloat(), (of(mid, blue).top - of(mid, red).top).toFloat(), 1f)
        // A full page stays as it is, and the last one has its rest in the middle.
        val many = (1..60).joinToString("") { p(m(if (it == 1) red else if (it == 60) blue else gold), tight) }
        val plain = at("top", many); val all = at("center", many)
        assertEquals(plain.size, all.size); assertEquals(of(plain[0], red).top.toFloat(), of(all[0], red).top.toFloat(), 14f)
        assertTrue(of(all.last(), blue).bottom > of(plain.last(), blue).bottom + 20)
    }

    @Test fun linesStandOnTheGridOfThePage() {
        fun tops(grid: String, rule: String = ""): List<Int> {
            val b = sheets(read(listOf(red, blue, green).joinToString("") { p(m(it), "<w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/>$rule</w:pPr>") }, section(more = grid)))[0]
            return listOf(red, blue, green).map { of(b, it).top }
        }
        val on = "<w:docGrid w:type=\"lines\" w:linePitch=\"1000\"/>"
        val plain = tops(""); val grid = tops(on)
        assertEquals("each line is 50 high", listOf(50, 50), listOf(grid[1] - grid[0], grid[2] - grid[1]))
        assertEquals("and its letters stand in the middle", plain[0] + (50 - (plain[1] - plain[0])) / 2f, grid[0].toFloat(), 1f)
        assertEquals("a line that is too high takes two", 32, tops("<w:docGrid w:type=\"lines\" w:linePitch=\"320\"/>").let { it[1] - it[0] })
        assertEquals("a paragraph can leave the grid", plain, tops(on, "<w:snapToGrid w:val=\"0\"/>"))
        assertEquals("a grid without lines is none", plain, tops("<w:docGrid w:linePitch=\"1000\"/>"))
    }
}
