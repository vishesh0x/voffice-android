package `in`.visheshraghuvanshi.voffice.office.oracle

import `in`.visheshraghuvanshi.voffice.office.*
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The old Kotlin .docx codec, kept as the reference for the Rust port (rust/core/src/doc/docx.rs). */
object OldDocx {
    /**
     * Tracked changes in the document tree: accepting keeps insertions and drops deletions, rejecting does the opposite (deleted
     * text comes back as ordinary text). Moves count as a deletion at the old place and an insertion at the new one.
     */
    private fun resolveChanges(n: Node, accept: Boolean) {
        val out = ArrayList<Node>()
        for (c in n.children) when (c.name) {
            "w:ins", "w:moveTo" -> if (accept) { resolveChanges(c, accept); out.addAll(c.children) }
            "w:del", "w:moveFrom" -> if (!accept) { resolveChanges(c, accept); out.addAll(c.children) }
            "w:delText" -> out += if (accept) c else Node("w:t", c.attrs).also { it.text = c.text }
            else -> { resolveChanges(c, accept); out += c }
        }
        n.children.clear(); n.children.addAll(out)
    }

    /** The runs of a paragraph in order, each with the hyperlink it sits in (a URL from the relationships, or "#bookmark"). */
    private fun linkedRuns(n: Node, link: String?, rels: Map<String, String>, rev: Int = 0): List<Triple<Node, String?, Int>> {
        val out = ArrayList<Triple<Node, String?, Int>>()
        for (c in n.children) when (c.name) {
            "w:r" -> out += Triple(c, link, rev)
            "w:hyperlink" -> out += linkedRuns(c, c.attr("r:id")?.let { rels[it] } ?: c.attr("w:anchor")?.let { "#$it" } ?: link, rels, rev)
            "w:ins", "w:moveTo" -> out += linkedRuns(c, link, rels, 1)
            "w:del", "w:moveFrom" -> out += linkedRuns(c, link, rels, 2)
            "w:pPr", "w:rPr" -> {}
            else -> out += linkedRuns(c, link, rels, rev)
        }
        return out
    }

    /** Word's named highlight colours, and a cell-style shading behind the text. */
    private val HIGHLIGHTS = mapOf("yellow" to 0xFFFFFF00, "green" to 0xFF00FF00, "cyan" to 0xFF00FFFF, "magenta" to 0xFFFF00FF, "blue" to 0xFF0000FF,
        "red" to 0xFFFF0000, "darkBlue" to 0xFF000080, "darkCyan" to 0xFF008080, "darkGreen" to 0xFF008000, "darkMagenta" to 0xFF800080,
        "darkRed" to 0xFF800000, "darkYellow" to 0xFF808000, "darkGray" to 0xFF808080, "lightGray" to 0xFFC0C0C0, "black" to 0xFF000000, "white" to 0xFFFFFFFF)
        .mapValues { it.value.toInt() }
    private fun highlightOf(rpr: Node?): Int {
        rpr?.child("w:highlight")?.attr("w:val")?.let { v -> HIGHLIGHTS[v]?.let { return it } }
        val fill = rpr?.child("w:shd")?.attr("w:fill") ?: return 0
        return if (fill.length == 6 && fill != "auto") runCatching { (0xFF000000L or fill.toLong(16)).toInt() }.getOrDefault(0) else 0
    }

    /** Reads a .docx; tracked changes are accepted, or rejected with [rejectChanges] (the document as it was before them). */
    fun read(input: InputStream, rejectChanges: Boolean = false, keepChanges: Boolean = false): DocModel {
        val z = readZip(input)
        val xml = z["word/document.xml"] ?: throw java.io.IOException("Not a .docx file")
        val body = parseXml(xml).child("w:body") ?: return DocModel()
        val rels = HashMap<String, String>()
        z["word/_rels/document.xml.rels"]?.let { r -> for (n in parseXml(r).all("Relationship")) { val id = n.attr("Id"); val t = n.attr("Target"); if (id != null && t != null) rels[id] = t } }
        val out = mutableListOf<Para>()
        val looks = OldDocxLooks(z)
        // Notes: footnotes and endnotes become footnotes numbered in the order they are referenced.
        fun noteTexts(part: String, tag: String): Map<String, String> = z[part]?.let { b -> parseXml(b).all(tag).filter { it.attr("w:type") == null }
            .associate { n -> (n.attr("w:id") ?: "") to n.all("w:p").joinToString("\n") { p -> p.all("w:t").joinToString("") { it.text } }.trim() } } ?: emptyMap()
        val footSrc = noteTexts("word/footnotes.xml", "w:footnote"); val endSrc = noteTexts("word/endnotes.xml", "w:endnote")
        val notes = ArrayList<String>()
        // Comments: their text from comments.xml; the paragraph and the words they cover from the markers in the body.
        class Src(val author: String, val date: String, val text: String)
        val commentSrc = z["word/comments.xml"]?.let { b -> parseXml(b).all("w:comment").associate { c ->
            (c.attr("w:id") ?: "") to Src(c.attr("w:author") ?: "", c.attr("w:date") ?: "", c.all("w:p").joinToString("\n") { p -> p.all("w:t").joinToString("") { it.text } }.trim()) } } ?: emptyMap()
        val anchorOf = HashMap<String, Node>(); val quoteOf = HashMap<String, StringBuilder>()
        if (commentSrc.isNotEmpty()) {
            val open = LinkedHashSet<String>()
            fun scan(n: Node, p: Node?) {
                for (c in n.children) when (c.name) {
                    "w:commentRangeStart" -> c.attr("w:id")?.let { id -> open += id; quoteOf.putIfAbsent(id, StringBuilder()); if (p != null) anchorOf.putIfAbsent(id, p) }
                    "w:commentRangeEnd" -> c.attr("w:id")?.let { open -= it }
                    "w:commentReference" -> c.attr("w:id")?.let { id -> if (p != null) anchorOf.putIfAbsent(id, p) }
                    "w:t" -> for (id in open) quoteOf[id]?.append(c.text)
                    "w:p" -> scan(c, c)
                    else -> scan(c, p)
                }
            }
            scan(body, null)
        }
        val paraOf = HashMap<Node, Para>()
        val tracked = body.all("w:ins").count() + body.all("w:del").count() + body.all("w:moveFrom").count() + body.all("w:moveTo").count()
        // Kept changes stay marked in the text (for the editor to accept or reject one by one); in tables they are accepted.
        var author: String? = null
        if (tracked > 0 && keepChanges && !rejectChanges) { author = (body.all("w:ins").firstOrNull() ?: body.all("w:del").firstOrNull())?.attr("w:author"); body.all("w:tbl").forEach { resolveChanges(it, true) } }
        else if (tracked > 0) resolveChanges(body, accept = !rejectChanges)
        // Lists: a paragraph is in a list through its own w:numPr or through its style's (python-docx and Word's "List Bullet" style).
        // numbering.xml says whether that list level is a bullet or a number.
        val numbering = z["word/numbering.xml"]?.let { runCatching { parseXml(it) }.getOrNull() }
        val abstractFmt = HashMap<String, Map<String, String>>()   // abstractNumId -> (ilvl -> numFmt)
        numbering?.kids("w:abstractNum")?.forEach { a -> a.attr("w:abstractNumId")?.let { id -> abstractFmt[id] = a.kids("w:lvl").associate { (it.attr("w:ilvl") ?: "0") to (it.child("w:numFmt")?.attr("w:val") ?: "bullet") } } }
        val numToAbstract = numbering?.kids("w:num")?.associate { (it.attr("w:numId") ?: "") to (it.child("w:abstractNumId")?.attr("w:val") ?: "") } ?: emptyMap()
        val styleNum = HashMap<String, Pair<String, String>>()     // styleId (lowercase) -> (numId, ilvl)
        z["word/styles.xml"]?.let { runCatching { parseXml(it) }.getOrNull() }?.kids("w:style")?.forEach { st ->
            val np = st.child("w:pPr")?.child("w:numPr")
            val id = st.attr("w:styleId")?.lowercase()
            if (np != null && id != null) styleNum[id] = (np.child("w:numId")?.attr("w:val") ?: "") to (np.child("w:ilvl")?.attr("w:val") ?: "0")
        }
        fun listKind(numId: String?, ilvl: String?): PStyle? {
            if (numId == null || numId == "0") return null
            val fmt = abstractFmt[numToAbstract[numId]]?.get(ilvl ?: "0") ?: "bullet"
            return if (fmt == "bullet" || fmt == "none") PStyle.BULLET else PStyle.NUMBER
        }
        fun on(n: Node?): Boolean { if (n == null) return false; val v = n.attr("w:val"); return v == null || (v != "0" && v != "false" && v != "none") }
        fun imageOf(p: Node): ImageBlock? {
            val blip = p.all("a:blip").firstOrNull { it.attr("r:embed") != null } ?: return null
            val target = rels[blip.attr("r:embed")!!] ?: return null
            val bytes = z[if (target.startsWith("/")) target.drop(1) else "word/$target"] ?: return null
            val cx = p.all("wp:extent").firstOrNull()?.attr("cx")?.toLongOrNull()
            return ImageBlock.from(bytes, if (cx != null) (cx / TEXT_WIDTH_EMU).coerceIn(0.1f, 1f) else 0.6f)
        }
        var breakNext = false
        fun para(p: Node) {
            val ppr = p.child("w:pPr")
            val styleRaw = ppr?.child("w:pStyle")?.attr("w:val")
            val sty = (styleRaw ?: "").lowercase()
            val numPr = ppr?.child("w:numPr")
            val list = if (numPr != null) listKind(numPr.child("w:numId")?.attr("w:val"), numPr.child("w:ilvl")?.attr("w:val"))
                else styleNum[sty]?.let { (id, lvl) -> listKind(id, lvl) }
                    ?: when { sty.contains("listbullet") || sty.contains("list bullet") -> PStyle.BULLET; sty.contains("listnumber") || sty.contains("list number") -> PStyle.NUMBER; else -> null }
            var style = when {
                sty == "title" || sty.startsWith("title_") -> PStyle.TITLE
                sty.startsWith("heading1") || sty == "h1" -> PStyle.H1
                sty == "subtitle" || sty.startsWith("subtitle_") -> PStyle.SUBTITLE
                sty.startsWith("heading2") || sty == "h2" -> PStyle.H2
                sty.startsWith("heading3") || sty == "h3" -> PStyle.H3
                sty.startsWith("heading") -> PStyle.H4
                sty.startsWith("htmlpreformatted") || sty == "code" || sty.startsWith("sourcecode") -> PStyle.CODE
                sty.contains("quote") -> PStyle.QUOTE
                sty.startsWith("listparagraph_") && list == null -> PStyle.BODY
                list != null -> list
                else -> PStyle.BODY
            }
            val runs = mutableListOf<Run>()
            var breakAfter = false
            for ((r, link, rev) in linkedRuns(p, null, rels)) {
                // Direct run formatting, on top of the run's character style (Strong, Emphasis, Hyperlink...).
                val rpr = r.child("w:rPr")
                val ch = looks.charLook(rpr?.child("w:rStyle")?.attr("w:val"), rpr)
                val sb = StringBuilder()
                for (c in r.children) when (c.name) {
                    "w:t", "w:delText" -> sb.append(c.text); "w:tab" -> sb.append('\t')
                    "w:br" -> if (c.attr("w:type") == "page") { if (sb.isEmpty() && runs.isEmpty()) breakNext = true else breakAfter = true } else sb.append('\n')
                    "w:cr" -> sb.append('\n')
                    "w:footnoteReference", "w:endnoteReference" -> {
                        val src = if (c.name == "w:footnoteReference") footSrc else endSrc
                        notes += src[c.attr("w:id")] ?: ""; sb.append(Notes.sup(notes.size))
                    }
                }
                if (sb.isNotEmpty()) runs += Run(sb.toString(), ch.bold == true, ch.italic == true, on(rpr?.child("w:u")),
                    size = ch.size ?: 0f, color = ch.color ?: 0, font = ch.font, strike = on(rpr?.child("w:strike")) || on(rpr?.child("w:dstrike")),
                    hl = highlightOf(rpr), va = when (rpr?.child("w:vertAlign")?.attr("w:val")) { "superscript" -> 1; "subscript" -> 2; else -> 0 }, link = link, rev = rev)
            }
            val img = imageOf(p)
            if (runs.isNotEmpty() || img == null) {
                if (runs.isEmpty() && img == null && breakNext && p.all("w:br").any { it.attr("w:type") == "page" }) return   // a paragraph that is only a page break
                val para = Para(style, Runs.norm(runs))
                if (style == PStyle.BULLET || style == PStyle.NUMBER) para.level = ((numPr?.child("w:ilvl")?.attr("w:val") ?: styleNum[sty]?.second)?.toIntOrNull() ?: 0).coerceIn(0, DocLists.MAX)
                para.styleId = styleRaw ?: looks.defaultId
                val look = looks.look(para.styleId)
                para.align = ppr?.child("w:jc")?.attr("w:val")?.let { looks.jc(it) } ?: look.align.takeIf { it >= 0 } ?: 0
                ppr?.child("w:spacing")?.let { sp -> sp.attr("w:before")?.toFloatOrNull()?.let { para.before = it / 20f }; sp.attr("w:after")?.toFloatOrNull()?.let { para.after = it / 20f }
                    if (sp.attr("w:lineRule").let { it == null || it == "auto" }) sp.attr("w:line")?.toFloatOrNull()?.let { para.line = (it / 240f).coerceIn(0.8f, 3f) } }
                ppr?.child("w:ind")?.let { ind -> (ind.attr("w:left") ?: ind.attr("w:start"))?.toFloatOrNull()?.let { para.indent = it / 20f }
                    ind.attr("w:firstLine")?.toFloatOrNull()?.let { para.firstLine = it / 20f }; ind.attr("w:hanging")?.toFloatOrNull()?.let { para.firstLine = -it / 20f } }
                if (breakNext || ppr?.child("w:pageBreakBefore")?.let { on(it) } == true) { para.pageBreak = true; breakNext = false }
                out += para
                paraOf[p] = para
            }
            if (img != null) out += Para().also { it.image = img; if (breakNext) { it.pageBreak = true; breakNext = false }; paraOf.putIfAbsent(p, it) }
            if (breakAfter) breakNext = true
        }
        fun table(t: Node) {
            // Each cell's paragraphs are read like body paragraphs (keeping their look), then taken back out of the body.
            val rich = HashMap<Int, List<Para>>()
            val keepBreak = breakNext
            val rows = t.kids("w:tr").mapIndexed { r, tr -> tr.kids("w:tc").mapIndexed { c, tc ->
                val n0 = out.size
                // Paragraphs anywhere in the cell: directly, in content controls (w:sdt) or in a nested table.
                fun inCell(n: Node) { for (k in n.children) when (k.name) { "w:p" -> para(k); "w:tcPr", "w:tblPr", "w:trPr", "w:sdtPr" -> {}; else -> inCell(k) } }
                inCell(tc)
                val ps = out.subList(n0, out.size).toList(); repeat(out.size - n0) { out.removeAt(out.size - 1) }
                if (ps.any { it.image == null && it.text.isNotEmpty() }) rich[TableData.richKey(r, c)] = ps
                TableData.richText(ps)
            }.toList() }.toList()
            breakNext = keepBreak
            val cols = rows.maxOfOrNull { it.size } ?: 0
            if (rows.isEmpty() || cols == 0) return
            // Lines: the table's own borders (or a "Grid" table style), unless every cell turns all four of its sides off.
            fun visible(side: Node?) = side != null && side.attr("w:val") !in setOf("nil", "none") && side.attr("w:sz") != "0"
            fun anyLine(b: Node?) = b != null && b.children.any { visible(it) }
            val tblPr = t.child("w:tblPr")
            val tableLines = tblPr?.child("w:tblBorders")?.let { anyLine(it) } ?: (tblPr?.child("w:tblStyle")?.attr("w:val")?.contains("Grid", ignoreCase = true) == true)
            val tcs = t.kids("w:tr").flatMap { it.kids("w:tc") }.toList()
            val cellsOff = tcs.isNotEmpty() && tcs.all { tc -> tc.child("w:tcPr")?.child("w:tcBorders")?.let { b -> listOf("w:top", "w:left", "w:bottom", "w:right").none { visible(b.child(it)) } } == true }
            val widths = t.child("w:tblGrid")?.kids("w:gridCol")?.mapNotNull { it.attr("w:w")?.toFloatOrNull() }?.toList()
            val tp = Para().also { it.table = TableData(rows.map { r -> r + List(cols - r.size) { "" } }, tableLines && !cellsOff, widths).also { td -> td.rich.putAll(rich) } }
            out += tp
            // Comments anchored inside the table belong to the table block.
            val inCells = rich.values.flatten().toHashSet()
            for (k in paraOf.keys.toList()) if (paraOf[k] in inCells) paraOf[k] = tp
        }
        fun walk(n: Node) {
            when (n.name) {
                "w:p" -> para(n); "w:tbl" -> table(n)
                "w:sectPr", "w:pPr", "w:tblPr" -> {}
                else -> n.children.forEach { walk(it) }
            }
        }
        body.children.forEach { walk(it) }
        return DocModel(out, looks.looks(looks::idFor)).also { m ->
            m.footnotes.addAll(notes)
            m.trackedChanges = tracked
            author?.let { m.revAuthor = it }
            for ((id, c) in commentSrc) {
                val para = anchorOf[id]?.let { paraOf[it] } ?: out.lastOrNull()
                m.comments += Comment(c.author, c.date, c.text, para, quoteOf[id]?.toString()?.trim().orEmpty())
            }
            // Header and footer of the (last) section: the default ones, else the first given.
            val sect = body.all("w:sectPr").lastOrNull()
            fun part(tag: String): String {
                val refs = sect?.kids(tag) ?: return ""
                val ref = refs.firstOrNull { it.attr("w:type") == "default" } ?: refs.firstOrNull { it.attr("w:type") != "first" } ?: return ""
                val target = rels[ref.attr("r:id")] ?: return ""
                val bytes = z[if (target.startsWith("/")) target.drop(1) else "word/" + target] ?: return ""
                return parseXml(bytes).all("w:p").map { fieldText(it) }.toList().joinToString("\n").trim()
            }
            fun partOf(tag: String, type: String): String? {
                val ref = sect?.kids(tag)?.firstOrNull { it.attr("w:type") == type } ?: return null
                val target = rels[ref.attr("r:id")] ?: return null
                val bytes = z[if (target.startsWith("/")) target.drop(1) else "word/" + target] ?: return null
                return parseXml(bytes).all("w:p").map { fieldText(it) }.toList().joinToString("\n").trim()
            }
            m.header = part("w:headerReference"); m.footer = part("w:footerReference")
            m.firstPage = sect?.child("w:titlePg")?.let { it.attr("w:val").let { v -> v == null || v == "1" || v == "true" || v == "on" } } == true
            if (m.firstPage) { m.firstHeader = partOf("w:headerReference", "first").orEmpty(); m.firstFooter = partOf("w:footerReference", "first").orEmpty() }
            // A watermark is a WordArt shape in a header: its text is the textpath's string.
            m.watermark = sect?.kids("w:headerReference")?.firstNotNullOfOrNull { ref ->
                rels[ref.attr("r:id")]?.let { t -> z[if (t.startsWith("/")) t.drop(1) else "word/" + t] }?.let { b -> runCatching { parseXml(b) }.getOrNull() }
                    ?.all("v:textpath")?.firstNotNullOfOrNull { it.attr("string")?.takeIf { s -> s.isNotBlank() } }
            }.orEmpty()
        }
    }

    /** A header / footer paragraph as text, with PAGE / NUMPAGES fields (simple or complex) as {PAGE} / {PAGES}. */
    private fun fieldText(p: Node): String {
        val sb = StringBuilder(); var inField = 0; var shown = true
        fun token(instr: String) = when (instr.trim().substringBefore(' ').uppercase()) { "PAGE" -> Notes.PAGE; "NUMPAGES", "SECTIONPAGES" -> Notes.PAGES; else -> null }
        fun walk(n: Node) {
            for (c in n.children) when (c.name) {
                "w:fldSimple" -> { val t = token(c.attr("w:instr") ?: ""); if (t != null) sb.append(t) else walk(c) }
                "w:fldChar" -> when (c.attr("w:fldCharType")) { "begin" -> { inField++; shown = false }; "end" -> { inField = (inField - 1).coerceAtLeast(0); shown = inField == 0 }; else -> {} }
                "w:instrText" -> token(c.text)?.let { sb.append(it) }
                "w:t" -> if (shown) sb.append(c.text)
                "w:tab" -> if (shown) sb.append('\t')
                else -> walk(c)
            }
        }
        walk(p); return sb.toString()
    }

    private const val TEXT_WIDTH_EMU = 5731510f // A4 with 1" margins

    private val stdIds = mapOf(PStyle.BODY to "Normal", PStyle.TITLE to "Title", PStyle.H1 to "Heading1", PStyle.H2 to "Heading2", PStyle.H3 to "Heading3",
        PStyle.SUBTITLE to "Subtitle", PStyle.H4 to "Heading4", PStyle.CODE to "HTMLPreformatted", PStyle.QUOTE to "Quote", PStyle.BULLET to "ListParagraph", PStyle.NUMBER to "ListParagraph")
    private val stdNames = mapOf("Normal" to "Normal", "Title" to "Title", "Heading1" to "heading 1", "Heading2" to "heading 2", "Heading3" to "heading 3",
        "Subtitle" to "Subtitle", "Heading4" to "heading 4", "HTMLPreformatted" to "HTML Preformatted", "Quote" to "Quote", "ListParagraph" to "List Paragraph")

    /** The style a paragraph is saved with: the file's own style while it still has that look, else the standard one for its app style. */
    private fun styleIdFor(m: DocModel, p: Para): String {
        val own = p.styleId
        val std = stdIds[p.style] ?: "Normal"
        if (own == null || !m.looks.byId.containsKey(own) || own in stdIds.values) return std
        // Body text keeps the file's own style; headings, titles, quotes and lists get the standard id as a prefix ("Heading1_P2"),
        // so the exact look is kept and Word / this app still read the paragraph as that kind.
        return if (p.style == PStyle.BODY) own else "${std}_$own"
    }

    private fun hex(c: Int) = "%06X".format(c and 0xFFFFFF)

    /** One paragraph style with every property of its look written out (so it looks the same whatever Word's defaults are). */
    private fun styleXml(id: String, name: String, l: Look, default: Boolean = false): String {
        val sb = StringBuilder("<w:style w:type=\"paragraph\"${if (default) " w:default=\"1\"" else ""} w:styleId=\"${esc(id)}\"><w:name w:val=\"${esc(name)}\"/>")
        if (!default) sb.append("<w:basedOn w:val=\"Normal\"/>")
        sb.append("<w:qFormat/><w:pPr><w:spacing w:before=\"${Math.round(l.before * 20)}\" w:after=\"${Math.round(l.after * 20)}\" w:line=\"${Math.round(l.line * 240)}\" w:lineRule=\"auto\"/>")
        if (l.contextual) sb.append("<w:contextualSpacing/>")
        if (l.ruleBelow != 0) sb.append("<w:pBdr><w:bottom w:val=\"single\" w:sz=\"8\" w:space=\"4\" w:color=\"${hex(l.ruleBelow)}\"/></w:pBdr>")
        when (l.align) { 1 -> sb.append("<w:jc w:val=\"center\"/>"); 2 -> sb.append("<w:jc w:val=\"right\"/>"); 3 -> sb.append("<w:jc w:val=\"both\"/>") }
        sb.append("</w:pPr><w:rPr><w:rFonts w:ascii=\"${esc(l.font)}\" w:hAnsi=\"${esc(l.font)}\" w:cs=\"${esc(l.font)}\"/>")
        sb.append(if (l.bold) "<w:b/>" else "<w:b w:val=\"0\"/>").append(if (l.italic) "<w:i/>" else "<w:i w:val=\"0\"/>")
        sb.append("<w:color w:val=\"${if (l.color != 0) hex(l.color) else "auto"}\"/><w:sz w:val=\"${Math.round(l.sizePt * 2)}\"/><w:szCs w:val=\"${Math.round(l.sizePt * 2)}\"/></w:rPr></w:style>")
        return sb.toString()
    }

    private fun stylesXml(m: DocModel): String {
        val lk = m.looks
        val body = lk.body
        val sb = StringBuilder("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        sb.append("<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"${esc(body.font)}\" w:hAnsi=\"${esc(body.font)}\" w:cs=\"${esc(body.font)}\"/><w:sz w:val=\"${Math.round(body.sizePt * 2)}\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr/></w:pPrDefault></w:docDefaults>")
        val written = HashSet<String>()
        for ((st, id) in stdIds) if (written.add(id)) sb.append(styleXml(id, stdNames[id]!!, lk.byStyle[st] ?: body, default = id == "Normal"))
        // The file's own styles that paragraphs still use (Subtitle, Intense Quote...), with their looks.
        for (p in m.paras) {
            val own = p.styleId ?: continue; val l = lk.byId[own] ?: continue
            val id = styleIdFor(m, p)
            if (id !in stdIds.values && written.add(id)) sb.append(styleXml(id, if (id == own) own else (stdNames[stdIds[p.style]] ?: own) + " ($own)", l))
        }
        return sb.append("</w:styles>").toString()
    }

    /** A run with its direct formatting; line breaks and tabs become w:br / w:tab. */
    /** A formatted paragraph inside a table cell: its style, alignment, spacing and runs (links and notes are written as text). */
    private fun cellParaXml(m: DocModel, p: Para): String {
        val sb = StringBuilder("<w:p><w:pPr><w:pStyle w:val=\"${esc(styleIdFor(m, p))}\"/>")
        if (p.before != null || p.after != null || p.line != null)
            sb.append("<w:spacing${p.before?.let { " w:before=\"${Math.round(it * 20)}\"" } ?: ""}${p.after?.let { " w:after=\"${Math.round(it * 20)}\"" } ?: ""}${p.line?.let { " w:line=\"${(it * 240).toInt()}\" w:lineRule=\"auto\"" } ?: ""}/>")
        if (p.indent != 0f) sb.append("<w:ind w:left=\"${(p.indent * 20).toInt()}\"/>")
        sb.append(when (p.align) { 1 -> "<w:jc w:val=\"center\"/>"; 2 -> "<w:jc w:val=\"right\"/>"; 3 -> "<w:jc w:val=\"both\"/>"; else -> "" })
        sb.append("</w:pPr>")
        for (r in p.runs) if (r.text.isNotEmpty()) sb.append(markedRunsXml(r.copy(link = null), m.footnotes.size))
        return sb.append("</w:p>").toString()
    }

    /** A run whose footnote marks (¹, ²...) of notes 1..[notes] become footnote references, as in body paragraphs. */
    private fun markedRunsXml(r: Run, notes: Int): String = Notes.split(r.text, notes).joinToString("") { (t, n) ->
        if (n != 0) "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"$n\"/></w:r>"
        else if (t.isEmpty()) "" else runXml(r.copy(text = t))
    }

    /** A run whose «Field» placeholders are written as MERGEFIELD fields (showing «Field», as Word does). */
    private fun fieldRunsXml(r: Run): String {
        if (!r.text.contains('«')) return runXml(r)
        val sb = StringBuilder(); var at = 0
        for (mr in MailMerge.FIELD.findAll(r.text)) {
            if (mr.range.first > at) sb.append(runXml(r.copy(text = r.text.substring(at, mr.range.first))))
            val name = mr.groupValues[1].trim()
            val q = if (name.contains(' ')) "&quot;${esc(name).replace("\"", "&quot;")}&quot;" else esc(name).replace("\"", "&quot;")
            sb.append("<w:fldSimple w:instr=\" MERGEFIELD $q \\* MERGEFORMAT \">${runXml(r.copy(text = mr.value))}</w:fldSimple>")
            at = mr.range.last + 1
        }
        if (at < r.text.length) sb.append(runXml(r.copy(text = r.text.substring(at))))
        return sb.toString()
    }

    private fun runXml(r: Run): String {
        val pr = StringBuilder()
        r.font?.let { pr.append("<w:rFonts w:ascii=\"${esc(it)}\" w:hAnsi=\"${esc(it)}\" w:cs=\"${esc(it)}\"/>") }
        if (r.b) pr.append("<w:b/>"); if (r.i) pr.append("<w:i/>"); if (r.strike) pr.append("<w:strike/>")
        if (r.color != 0) pr.append("<w:color w:val=\"${hex(r.color)}\"/>")
        if (r.size > 0f) pr.append("<w:sz w:val=\"${(r.size * 2).toInt()}\"/><w:szCs w:val=\"${(r.size * 2).toInt()}\"/>")
        if (r.u) pr.append("<w:u w:val=\"single\"/>")
        if (r.hl != 0) pr.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"${hex(r.hl)}\"/>")
        if (r.va != 0) pr.append("<w:vertAlign w:val=\"${if (r.va == 1) "superscript" else "subscript"}\"/>")
        val body = StringBuilder()
        val parts = r.text.split('\n')
        parts.forEachIndexed { k, line ->
            line.split('\t').forEachIndexed { t, seg -> if (t > 0) body.append("<w:tab/>"); if (seg.isNotEmpty()) body.append("<w:t xml:space=\"preserve\">${esc(seg)}</w:t>") }
            if (k < parts.lastIndex) body.append("<w:br/>")
        }
        return "<w:r><w:rPr>$pr</w:rPr>$body</w:r>"
    }

    private fun imageXml(im: ImageBlock, n: Int): String {
        val cx = (im.frac * TEXT_WIDTH_EMU).toLong(); val cy = cx * im.hPx / im.wPx
        return "<w:p><w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"$cx\" cy=\"$cy\"/><wp:docPr id=\"$n\" name=\"Picture $n\"/>" +
            "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">" +
            "<pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:nvPicPr><pic:cNvPr id=\"$n\" name=\"image$n.${im.ext}\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"rIdImg$n\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
            "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>" +
            "</a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"
    }

    private fun tableXml(t: TableData, textWidthPt: Float = 451.3f, notes: Int = 0, cellPara: (Para) -> String = { "" }): String {
        // Word's "Table Grid": full text width, 0.5 pt black lines, no paragraph spacing inside cells.
        val total = Math.round(textWidthPt * 20)
        val cols = t.colCount.coerceAtLeast(1); val ws = t.fractions().map { Math.round(it * total) }
        val line = if (t.borders) "w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"" else "w:val=\"none\" w:sz=\"0\" w:space=\"0\" w:color=\"auto\""
        val sb = StringBuilder("<w:tbl><w:tblPr><w:tblW w:w=\"$total\" w:type=\"dxa\"/><w:tblBorders>")
        for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV")) sb.append("<w:$side $line/>")
        sb.append("</w:tblBorders><w:tblCellMar><w:left w:w=\"100\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid>")
        for (c in 0 until cols) sb.append("<w:gridCol w:w=\"${ws.getOrElse(c) { total / cols }}\"/>")
        sb.append("</w:tblGrid>")
        for (row in t.cells) {
            sb.append("<w:tr>")
            for (c in 0 until cols) {
                val text = row.getOrElse(c) { "" }
                sb.append("<w:tc><w:tcPr><w:tcW w:w=\"${ws.getOrElse(c) { total / cols }}\" w:type=\"dxa\"/></w:tcPr>")
                val rp = t.richAt(t.cells.indexOf(row), c)
                if (rp != null) rp.filter { it.image == null && it.table == null }.forEach { sb.append(cellPara(it)) }
                else for (ln in text.split("\n")) sb.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>${markedRunsXml(Run(ln), notes)}</w:p>")
                sb.append("</w:tc>")
            }
            sb.append("</w:tr>")
        }
        return sb.append("</w:tbl>").toString()
    }

    /** A header / footer as WordprocessingML paragraphs: centred lines, {PAGE} / {PAGES} as fields. */
    private fun hfXml(tag: String, text: String, watermark: String = ""): String {
        val tok = Regex("\\{PAGES?}")
        val ps = text.split("\n").joinToString("") { line ->
            val parts = tok.split(line); val toks = tok.findAll(line).map { it.value }.toList()
            "<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr>" + parts.indices.joinToString("") { k ->
                (if (parts[k].isNotEmpty()) "<w:r><w:t xml:space=\"preserve\">${esc(parts[k])}</w:t></w:r>" else "") +
                    (toks.getOrNull(k)?.let { "<w:fldSimple w:instr=\" ${if (it == Notes.PAGE) "PAGE" else "NUMPAGES"} \"><w:r><w:t>1</w:t></w:r></w:fldSimple>" } ?: "")
            } + "</w:p>"
        }
        val mark = if (watermark.isBlank()) "" else watermarkXml(watermark)
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:$tag xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" " +
            "xmlns:v=\"urn:schemas-microsoft-com:vml\" xmlns:o=\"urn:schemas-microsoft-com:office:office\">$mark$ps</w:$tag>"
    }

    /** Word's text watermark: a WordArt shape behind the text, silver and half transparent, at 315° across the page. */
    private fun watermarkXml(text: String): String {
        val f = listOf("sum #0 0 10800", "prod #0 2 1", "sum 21600 0 @1", "sum 0 0 @2", "sum 21600 0 @3", "if @0 @3 0", "if @0 21600 @1", "if @0 0 @2",
            "if @0 @4 21600", "mid @5 @6", "mid @8 @5", "mid @7 @8", "mid @6 @7", "sum @6 0 @5").joinToString("") { "<v:f eqn=\"$it\"/>" }
        val w = (text.length * 52).coerceIn(150, 468)
        return "<w:p><w:pPr><w:pStyle w:val=\"Header\"/></w:pPr><w:r><w:pict>" +
            "<v:shapetype id=\"_x0000_t136\" coordsize=\"21600,21600\" o:spt=\"136\" adj=\"10800\" path=\"m@7,l@8,m@5,21600l@6,21600e\"><v:formulas>$f</v:formulas>" +
            "<v:path textpathok=\"t\" o:connecttype=\"custom\" o:connectlocs=\"@9,0;@10,10800;@11,21600;@12,10800\" o:connectangles=\"270,180,90,0\"/><v:textpath on=\"t\" fitshape=\"t\"/>" +
            "<o:lock v:ext=\"edit\" text=\"t\" shapetype=\"t\"/></v:shapetype>" +
            "<v:shape id=\"PowerPlusWaterMarkObject\" o:spid=\"_x0000_s2049\" type=\"#_x0000_t136\" style=\"position:absolute;margin-left:0;margin-top:0;width:${w}pt;height:${w / 4}pt;rotation:315;z-index:-251657216;" +
            "mso-position-horizontal:center;mso-position-horizontal-relative:margin;mso-position-vertical:center;mso-position-vertical-relative:margin\" o:allowincell=\"f\" fillcolor=\"silver\" stroked=\"f\">" +
            "<v:fill opacity=\".5\"/><v:textpath style=\"font-family:&quot;Calibri&quot;;font-size:1pt\" string=\"${esc(text)}\"/></v:shape></w:pict></w:r></w:p>"
    }

    fun write(m: DocModel, out: OutputStream) {
        val images = m.paras.mapNotNull { it.image }
        // External links get a relationship each (rIdLink1...); "#name" links point at a bookmark inside the document.
        val links = m.paras.flatMap { p -> p.runs.mapNotNull { it.link } }.filter { !it.startsWith("#") }.distinct()
        val hasHeader = m.header.isNotBlank() || m.watermark.isNotBlank(); val hasFooter = m.footer.isNotBlank(); val notes = m.footnotes.toList()
        // With "different first page" the first page gets its own parts, written even when blank so it really is blank.
        val first = m.firstPage
        val comments = m.comments.filter { c -> m.paras.any { it === c.para } }
        var revId = 0
        val revDate = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
        ZipOutputStream(out).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="png" ContentType="image/png"/><Default Extension="jpeg" ContentType="image/jpeg"/><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>${if (hasHeader) "<Override PartName=\"/word/header1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/>" else ""}${if (hasFooter) "<Override PartName=\"/word/footer1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml\"/>" else ""}${if (first) "<Override PartName=\"/word/header2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml\"/><Override PartName=\"/word/footer2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml\"/>" else ""}${if (notes.isNotEmpty()) "<Override PartName=\"/word/footnotes.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml\"/>" else ""}${if (comments.isNotEmpty()) "<Override PartName=\"/word/comments.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.comments+xml\"/>" else ""}</Types>""")
            put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            put("word/_rels/document.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>${images.mapIndexed { k, im -> "<Relationship Id=\"rIdImg${k + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/image${k + 1}.${im.ext}\"/>" }.joinToString("")}${if (hasHeader) "<Relationship Id=\"rIdHdr\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/header\" Target=\"header1.xml\"/>" else ""}${if (hasFooter) "<Relationship Id=\"rIdFtr\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer\" Target=\"footer1.xml\"/>" else ""}${if (first) "<Relationship Id=\"rIdHdr1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/header\" Target=\"header2.xml\"/><Relationship Id=\"rIdFtr1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer\" Target=\"footer2.xml\"/>" else ""}${if (notes.isNotEmpty()) "<Relationship Id=\"rIdNotes\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes\" Target=\"footnotes.xml\"/>" else ""}${if (comments.isNotEmpty()) "<Relationship Id=\"rIdComments\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/comments\" Target=\"comments.xml\"/>" else ""}${links.mapIndexed { k, l -> "<Relationship Id=\"rIdLink${k + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink\" Target=\"${esc(l)}\" TargetMode=\"External\"/>" }.joinToString("")}</Relationships>""")
            if (comments.isNotEmpty()) put("word/comments.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:comments xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
                comments.mapIndexed { k, c -> "<w:comment w:id=\"$k\" w:author=\"${esc(c.author)}\"${if (c.date.isNotBlank()) " w:date=\"${esc(c.date)}\"" else ""} w:initials=\"${esc(c.author.split(' ').filter { it.isNotEmpty() }.joinToString("") { it.take(1) }.take(3))}\">" +
                    c.text.split("\n").joinToString("") { "<w:p><w:r><w:t xml:space=\"preserve\">${esc(it)}</w:t></w:r></w:p>" } + "</w:comment>" }.joinToString("") + "</w:comments>")
            if (hasHeader) put("word/header1.xml", hfXml("hdr", m.header, m.watermark))
            if (hasFooter) put("word/footer1.xml", hfXml("ftr", m.footer))
            if (first) { put("word/header2.xml", hfXml("hdr", m.firstHeader, m.watermark)); put("word/footer2.xml", hfXml("ftr", m.firstFooter)) }
            if (notes.isNotEmpty()) put("word/footnotes.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:footnotes xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
                "<w:footnote w:type=\"separator\" w:id=\"-1\"><w:p><w:r><w:separator/></w:r></w:p></w:footnote><w:footnote w:type=\"continuationSeparator\" w:id=\"0\"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>" +
                notes.mapIndexed { k, t -> "<w:footnote w:id=\"${k + 1}\"><w:p><w:pPr><w:spacing w:after=\"0\"/></w:pPr><w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteRef/></w:r><w:r><w:t xml:space=\"preserve\"> ${esc(t)}</w:t></w:r></w:p></w:footnote>" }.joinToString("") + "</w:footnotes>")
            put("word/styles.xml", stylesXml(m))
            put("word/numbering.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">${(0..DocLists.MAX).joinToString("", "<w:abstractNum w:abstractNumId=\"0\"><w:multiLevelType w:val=\"hybridMultilevel\"/>", "</w:abstractNum>") { l -> "<w:lvl w:ilvl=\"$l\"><w:start w:val=\"1\"/><w:numFmt w:val=\"bullet\"/><w:lvlText w:val=\"${DocLists.bullet(l)}\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"${720 + 360 * l}\" w:hanging=\"360\"/></w:pPr></w:lvl>" }}${(0..DocLists.MAX).joinToString("", "<w:abstractNum w:abstractNumId=\"1\"><w:multiLevelType w:val=\"hybridMultilevel\"/>", "</w:abstractNum>") { l -> "<w:lvl w:ilvl=\"$l\"><w:start w:val=\"1\"/><w:numFmt w:val=\"${listOf("decimal", "lowerLetter", "lowerRoman")[l % 3]}\"/><w:lvlText w:val=\"%${l + 1}.\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\"${720 + 360 * l}\" w:hanging=\"360\"/></w:pPr></w:lvl>" }}<w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num><w:num w:numId="2"><w:abstractNumId w:val="1"/></w:num></w:numbering>""")
            val sb = StringBuilder("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:body>""")
            images.forEachIndexed { k, im -> z.putNextEntry(ZipEntry("word/media/image${k + 1}.${im.ext}")); z.write(im.bytes); z.closeEntry() }
            for (p in m.paras) {
                val im = p.image; val tb = p.table
                if (im != null) { sb.append(imageXml(im, images.indexOf(im) + 1)); continue }
                if (tb != null) { sb.append(tableXml(tb, m.looks.page.textWidth, notes.size) { cp -> cellParaXml(m, cp) }); continue }
                sb.append("<w:p><w:pPr>")
                sb.append("<w:pStyle w:val=\"${esc(styleIdFor(m, p))}\"/>")
                when (p.style) {
                    PStyle.BULLET -> sb.append("<w:numPr><w:ilvl w:val=\"${p.level.coerceIn(0, DocLists.MAX)}\"/><w:numId w:val=\"1\"/></w:numPr>")
                    PStyle.NUMBER -> sb.append("<w:numPr><w:ilvl w:val=\"${p.level.coerceIn(0, DocLists.MAX)}\"/><w:numId w:val=\"2\"/></w:numPr>")
                    else -> {}
                }
                if (p.pageBreak) sb.append("<w:pageBreakBefore/>")
                if (p.before != null || p.after != null || p.line != null)
                    sb.append("<w:spacing${p.before?.let { " w:before=\"${Math.round(it * 20)}\"" } ?: ""}${p.after?.let { " w:after=\"${Math.round(it * 20)}\"" } ?: ""}${p.line?.let { " w:line=\"${(it * 240).toInt()}\" w:lineRule=\"auto\"" } ?: ""}/>")
                if (p.indent != 0f || p.firstLine != 0f)
                    sb.append("<w:ind w:left=\"${(p.indent * 20).toInt()}\"${if (p.firstLine > 0) " w:firstLine=\"${(p.firstLine * 20).toInt()}\"" else if (p.firstLine < 0) " w:hanging=\"${(-p.firstLine * 20).toInt()}\"" else ""}/>")
                sb.append(when (p.align) { 1 -> "<w:jc w:val=\"center\"/>"; 2 -> "<w:jc w:val=\"right\"/>"; 3 -> "<w:jc w:val=\"both\"/>"; else -> "" })
                sb.append("</w:pPr>")
                // A comment covers its whole paragraph (the file's own range is not kept when the text is edited here).
                val mine = comments.withIndex().filter { it.value.para === p }.map { it.index }
                for (k in mine) sb.append("<w:commentRangeStart w:id=\"$k\"/>")
                var openLink: String? = null
                fun linkTo(l: String?) {
                    if (l == openLink) return
                    if (openLink != null) sb.append("</w:hyperlink>")
                    if (l != null) sb.append(if (l.startsWith("#")) "<w:hyperlink w:anchor=\"${esc(l.drop(1))}\">" else "<w:hyperlink r:id=\"rIdLink${links.indexOf(l) + 1}\" w:history=\"1\">")
                    openLink = l
                }
                for (r in p.runs) if (r.text.isNotEmpty()) for ((t, n) in Notes.split(r.text, notes.size)) {
                    linkTo(if (n == 0) r.link else null)
                    if (n == 0 && r.rev != 0 && t.isNotEmpty()) {
                        // A tracked change: Word's w:ins / w:del around the run, deleted text as w:delText.
                        revId++
                        val attrs = "w:id=\"${1000 + revId}\" w:author=\"${esc(m.revAuthor)}\" w:date=\"$revDate\""
                        if (r.rev == 1) sb.append("<w:ins $attrs>${runXml(r.copy(text = t))}</w:ins>")
                        else sb.append("<w:del $attrs>${runXml(r.copy(text = t)).replace("<w:t ", "<w:delText ").replace("</w:t>", "</w:delText>")}</w:del>")
                    }
                    else if (n == 0) { if (t.isNotEmpty()) sb.append(fieldRunsXml(r.copy(text = t))) }
                    else sb.append("<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"$n\"/></w:r>")
                }
                linkTo(null)
                for (k in mine) sb.append("<w:commentRangeEnd w:id=\"$k\"/><w:r><w:commentReference w:id=\"$k\"/></w:r>")
                sb.append("</w:p>")
            }
            if (m.paras.lastOrNull()?.table != null) sb.append("<w:p/>")
            val pg = m.looks.page
            fun tw(v: Float) = Math.round(v * 20)
            sb.append("<w:sectPr>${if (hasHeader) "<w:headerReference w:type=\"default\" r:id=\"rIdHdr\"/>" else ""}${if (hasFooter) "<w:footerReference w:type=\"default\" r:id=\"rIdFtr\"/>" else ""}${if (first) "<w:headerReference w:type=\"first\" r:id=\"rIdHdr1\"/><w:footerReference w:type=\"first\" r:id=\"rIdFtr1\"/>" else ""}<w:pgSz w:w=\"${tw(pg.wPt)}\" w:h=\"${tw(pg.hPt)}\"${if (pg.wPt > pg.hPt) " w:orient=\"landscape\"" else ""}/><w:pgMar w:top=\"${tw(pg.top)}\" w:right=\"${tw(pg.right)}\" w:bottom=\"${tw(pg.bottom)}\" w:left=\"${tw(pg.left)}\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>${if (pg.cols > 1) "<w:cols w:num=\"${pg.cols}\" w:space=\"${tw(pg.colGap)}\"/>" else ""}${if (first) "<w:titlePg/>" else ""}</w:sectPr></w:body></w:document>")
            put("word/document.xml", sb.toString())
        }
    }

}

/**
 * Reads the looks of a .docx: theme fonts (major / minor), document defaults, the style tree (basedOn chains) and the page from the
 * section properties. Run and paragraph properties are applied in Word's order: defaults, then each style from the root of its chain.
 */
internal class OldDocxLooks(private val z: Map<String, ByteArray>) {
    private fun xml(name: String) = z[name]?.let { runCatching { parseXml(it) }.getOrNull() }
    private val styles = xml("word/styles.xml")
    private val theme = xml("word/theme/theme1.xml")
    private val major = theme?.all("a:majorFont")?.firstOrNull()?.child("a:latin")?.attr("typeface")?.takeIf { it.isNotBlank() } ?: "Calibri Light"
    private val minor = theme?.all("a:minorFont")?.firstOrNull()?.child("a:latin")?.attr("typeface")?.takeIf { it.isNotBlank() } ?: "Calibri"
    private val byId = styles?.kids("w:style")?.filter { it.attr("w:type") == "paragraph" }?.associateBy { it.attr("w:styleId") ?: "" } ?: emptyMap()
    val defaultId: String? = byId.values.firstOrNull { it.attr("w:default") == "1" || it.attr("w:default") == "true" }?.attr("w:styleId") ?: byId.keys.firstOrNull { it == "Normal" }

    private fun on(n: Node?): Boolean? = n?.let { val v = it.attr("w:val"); v == null || (v != "0" && v != "false" && v != "none") }

    /** A run font from w:rFonts: the Latin face, or the theme's major / minor font. */
    fun font(rFonts: Node?): String? {
        rFonts ?: return null
        rFonts.attr("w:ascii")?.let { return it }
        rFonts.attr("w:hAnsi")?.let { return it }
        val t = rFonts.attr("w:asciiTheme") ?: rFonts.attr("w:hAnsiTheme") ?: return null
        return if (t.startsWith("major")) major else minor
    }

    fun color(n: Node?): Int? = n?.attr("w:val")?.takeIf { it != "auto" && it.length == 6 }?.let { runCatching { (0xFF000000 or it.toLong(16)).toInt() }.getOrNull() }

    /** Applies a w:rPr to a look. */
    fun applyRun(l: Look, r: Node?): Look {
        r ?: return l
        var x = l
        font(r.child("w:rFonts"))?.let { x = x.copy(font = it) }
        r.child("w:sz")?.attr("w:val")?.toFloatOrNull()?.let { x = x.copy(sizePt = it / 2f) }
        r.child("w:color")?.let { c -> x = x.copy(color = color(c) ?: 0) }
        on(r.child("w:b"))?.let { x = x.copy(bold = it) }
        on(r.child("w:i"))?.let { x = x.copy(italic = it) }
        return x
    }

    /** Applies a w:pPr to a look (spacing in twentieths of a point; line in 240ths of a line when the rule is auto). */
    fun applyPara(l: Look, p: Node?): Look {
        p ?: return l
        var x = l
        p.child("w:spacing")?.let { sp ->
            sp.attr("w:before")?.toFloatOrNull()?.let { x = x.copy(before = it / 20f) }
            sp.attr("w:after")?.toFloatOrNull()?.let { x = x.copy(after = it / 20f) }
            val line = sp.attr("w:line")?.toFloatOrNull()
            if (line != null) x = when (sp.attr("w:lineRule")) {
                "exact", "atLeast" -> x.copy(line = ((line / 20f) / (x.sizePt * 1.17f)).coerceIn(0.8f, 3f))
                else -> x.copy(line = (line / 240f).coerceIn(0.8f, 3f))
            }
        }
        p.child("w:jc")?.attr("w:val")?.let { x = x.copy(align = jc(it)) }
        p.child("w:pBdr")?.child("w:bottom")?.let { b -> if (b.attr("w:val") != "nil" && b.attr("w:val") != "none") x = x.copy(ruleBelow = b.attr("w:color")?.takeIf { it.length == 6 }?.let { runCatching { (0xFF000000 or it.toLong(16)).toInt() }.getOrNull() } ?: 0xFF000000.toInt()) }
        if (p.child("w:contextualSpacing") != null) x = x.copy(contextual = on(p.child("w:contextualSpacing")) == true)
        return x
    }

    fun jc(v: String) = when (v) { "center" -> 1; "right", "end" -> 2; "both", "distribute" -> 3; else -> 0 }

    private val base: Look = run {
        val d = styles?.child("w:docDefaults")
        // Word's built-in defaults when the file has none: 10 pt Times-like text, no spacing.
        var l = Look(font = minor, sizePt = 10f, after = 0f, line = 1f)
        l = applyRun(l, d?.child("w:rPrDefault")?.child("w:rPr"))
        applyPara(l, d?.child("w:pPrDefault")?.child("w:pPr"))
    }

    private val cache = HashMap<String, Look>()
    /** The look of a paragraph style, following basedOn to the root. */
    fun look(id: String?): Look {
        val key = id ?: defaultId ?: return base
        cache[key]?.let { return it }
        val chain = ArrayList<Node>(); var cur = byId[key]; var guard = 0
        while (cur != null && guard++ < 20) { chain.add(0, cur); cur = cur.child("w:basedOn")?.attr("w:val")?.let { byId[it] } }
        if (chain.isEmpty() && key != defaultId) return look(defaultId)
        var l = base
        for (st in chain) { l = applyPara(l, st.child("w:pPr")); l = applyRun(l, st.child("w:rPr")) }
        return l.also { cache[key] = it }
    }

    val page: PageSetup = run {
        val sect = xml("word/document.xml")?.all("w:sectPr")?.lastOrNull()
        fun tw(n: Node?, a: String) = n?.attr(a)?.toFloatOrNull()?.div(20f)
        val sz = sect?.child("w:pgSz"); val mar = sect?.child("w:pgMar")
        val d = PageSetup()
        val cols = sect?.child("w:cols")
        PageSetup(tw(sz, "w:w") ?: d.wPt, tw(sz, "w:h") ?: d.hPt, tw(mar, "w:left") ?: d.left, tw(mar, "w:right") ?: d.right, tw(mar, "w:top") ?: d.top, tw(mar, "w:bottom") ?: d.bottom,
            cols?.attr("w:num")?.toIntOrNull()?.coerceIn(1, 4) ?: 1, tw(cols, "w:space") ?: d.colGap).sane()
    }

    private val charById = styles?.kids("w:style")?.filter { it.attr("w:type") == "character" }?.associateBy { it.attr("w:styleId") ?: "" } ?: emptyMap()

    /** Effective run formatting from a character style chain and direct w:rPr (null = not set, the paragraph style decides). */
    class RunFmt(val bold: Boolean?, val italic: Boolean?, val size: Float?, val color: Int?, val font: String?)
    fun charLook(styleId: String?, direct: Node?): RunFmt {
        val chain = ArrayList<Node>(); var cur = styleId?.let { charById[it] }; var guard = 0
        while (cur != null && guard++ < 10) { chain.add(0, cur); cur = cur.child("w:basedOn")?.attr("w:val")?.let { charById[it] } }
        var b: Boolean? = null; var i: Boolean? = null; var sz: Float? = null; var col: Int? = null; var f: String? = null
        for (r in chain.mapNotNull { it.child("w:rPr") } + listOfNotNull(direct)) {
            on(r.child("w:b"))?.let { b = it }; on(r.child("w:i"))?.let { i = it }
            r.child("w:sz")?.attr("w:val")?.toFloatOrNull()?.let { sz = it / 2f }
            r.child("w:color")?.let { c -> color(c)?.let { col = it } }
            font(r.child("w:rFonts"))?.let { f = it }
        }
        return RunFmt(b, i, sz, col, f)
    }

    /** Looks for every paragraph style of the file plus the app styles mapped to the file's standard ones. */
    fun looks(idOf: (PStyle) -> String?): DocLooks {
        val ids = byId.keys.associateWith { look(it) }
        val std = PStyle.entries.associateWith { s -> idOf(s)?.let { id -> ids[id] } ?: DocLooks.Default.byStyle[s]!!.let { d -> if (s == PStyle.BODY) look(null) else d } }
        return DocLooks(std, ids, page)
    }

    /** The file's style id for an app style: by the conventional ids and names Word and LibreOffice use. */
    fun idFor(s: PStyle): String? {
        fun find(vararg names: String) = byId.entries.firstOrNull { (id, n) -> names.any { it.equals(id, true) || it.equals(n.child("w:name")?.attr("w:val"), true) } }?.key
        return when (s) {
            PStyle.BODY -> defaultId; PStyle.TITLE -> find("Title"); PStyle.H1 -> find("Heading1", "heading 1"); PStyle.H2 -> find("Heading2", "heading 2")
            PStyle.H3 -> find("Heading3", "heading 3"); PStyle.QUOTE -> find("Quote"); PStyle.SUBTITLE -> find("Subtitle"); PStyle.H4 -> find("Heading4", "heading 4")
            PStyle.CODE -> find("HTMLPreformatted", "HTML Preformatted", "SourceCode", "Source Code", "Code"); PStyle.BULLET -> find("ListBullet", "List Bullet", "ListParagraph", "List Paragraph")
            PStyle.NUMBER -> find("ListNumber", "List Number", "ListParagraph", "List Paragraph")
            PStyle.H5 -> find("Heading5", "heading 5"); PStyle.H6 -> find("Heading6", "heading 6")
        }
    }
}
