package `in`.visheshraghuvanshi.voffice.office

import documents.core.CoreException
import documents.core.DocBookmark
import documents.core.DocCellPara
import documents.core.DocCellSpan
import documents.core.DocCellValue
import documents.core.DocEdge
import documents.core.DocHfArt
import documents.core.DocSection
import documents.core.DocTextBox
import documents.core.DocData
import documents.core.DocIdLook
import documents.core.DocPage
import documents.core.DocRichCell
import documents.core.DocStyleLook
import java.io.IOException
import documents.core.DocComment as NComment
import documents.core.DocImage as NImage
import documents.core.DocLook as NLook
import documents.core.DocPara as NPara
import documents.core.DocRun as NRun
import documents.core.DocTable as NTable

/**
 * Glue to the Rust document codecs (rust/core/src/doc). A file is read by Rust into plain records and copied into the
 * Compose-observable [DocModel] the editor changes; saving copies the model back and lets Rust write the file.
 *
 * Pictures come from Rust as the file holds them; [ImageBlock.from] keeps PNG / JPEG and re-encodes the rest on the platform.
 * A picture the platform cannot read is left out, as the Kotlin readers did.
 */
object RustDoc {
    private val styles = PStyle.values()

    private fun NRun.kotlin() = Run(text, b, i, u, size, color, font, strike, hl, va, link, rev, uStyle, spacing, smallCaps, doubleStrike, caps, hidden, off.toInt(), asian)
    private fun Run.native() = NRun(text, b, i, u, size, color, font, strike, hl, va, link, rev, uStyle, spacing, smallCaps, doubleStrike, caps, hidden, off.toUByte(), asian)
    private fun NLook.kotlin() = Look(font, sizePt, color, bold, italic, before, after, line, align, ruleBelow, contextual, keepNext, keepLines, widow)
    private fun Look.native() = NLook(font, sizePt, color, bold, italic, before, after, line, align, ruleBelow, contextual, keepNext, keepLines, widow)
    private fun DocHfArt.kotlin() = HfArt(pic?.block(), slot, rule, font, color, size)

    /** The picture as the model holds it, with its crop, turn and wrap; null when the platform cannot read it. */
    private fun NImage.block(): ImageBlock? = ImageBlock.from(bytes, frac)?.let {
        ImageBlock(it.bytes, it.ext, it.wPx, it.hPx, frac, cropL, cropT, cropR, cropB, rotation, wrap, smaller || it.smaller)
    }
    private fun HfArt.native() = DocHfArt(pic?.native(), slot, rule, font, color, size)
    private fun ImageBlock.native() = NImage(bytes, ext, wPx, hPx, frac, cropL, cropT, cropR, cropB, rotation, wrap, smaller)
    private fun style(i: UByte) = styles.getOrElse(i.toInt()) { PStyle.BODY }

    /** A paragraph, or null when it is a picture the platform cannot read. */
    private fun para(s: UByte, id: String?, rs: List<NRun>, align: Int, im: NImage?, table: NTable?, before: Float?, after: Float?, line: Float?,
                     indent: Float, first: Float, pageBreak: Boolean, level: Int, joined: Boolean, dropCap: Boolean = false, sectionBreak: Boolean = false, textBox: DocTextBox? = null, mark: NImage? = null, start: Int = 0,
                     keeps: Triple<Boolean?, Boolean?, Boolean?> = Triple(null, null, null), inCell: Boolean = false): Para? {
        val p = Para(style(s), rs.map { it.kotlin() })
        p.styleId = id; p.align = align; p.before = before; p.after = after; p.line = line; p.indent = indent; p.firstLine = first
        p.pageBreak = pageBreak; p.level = level; p.joined = joined; p.dropCap = dropCap; p.sectionBreak = sectionBreak; p.start = start
        p.keepNext = keeps.first; p.keepLines = keeps.second; p.widow = keeps.third
        if (textBox != null) p.textBox = TextBoxBlock(textBox.text, textBox.shape, textBox.fill)
        // A mark the platform cannot decode is left out; the text stays.
        if (mark != null) p.mark = mark.block()
        // In a cell a picture that the platform cannot read stays, without a look: a cell with a paragraph less than in the file would
        // lose the picture at a save.
        if (im != null) p.image = im.block() ?: if (inCell) with(im) { ImageBlock(bytes, ext, w, h, frac, cropL, cropT, cropR, cropB, rotation, wrap, smaller) } else return null
        if (table != null) p.table = table(table)
        return p
    }

    private fun documents.core.DocDrawing.scene(): DocScene? = if (w > 0f && h > 0f && w.isFinite() && h.isFinite())
        DocScene(SlideM(with(RustDeck) { shapes.map { it.kotlin() } }, layer = true), w, h, align, alt, inText, place, x, around, at?.toInt(), words, texts.map { it.toInt() }, links, press) else null

    internal fun table(table: NTable): TableData = TableData(table.rows, table.borders, table.widths.ifEmpty { null }).also { t ->
        for (sp in table.spans) t.spans[TableData.richKey(sp.row.toInt(), sp.col.toInt())] = sp.rowSpan.toInt() to sp.colSpan.toInt()
        for (v in table.shading) t.shading[TableData.richKey(v.row.toInt(), v.col.toInt())] = v.value
        for (v in table.textDir) t.textDir[TableData.richKey(v.row.toInt(), v.col.toInt())] = v.value
        for (v in table.vAlign) t.vAlign[TableData.richKey(v.row.toInt(), v.col.toInt())] = v.value
        t.cellPad = table.cellPad; t.borderStyle = table.borderStyle; t.repeatHeader = table.repeatHeader
        t.lines = table.lines.map { TableEdge(it.width, it.color) }
        for (c in table.rich) t.rich[TableData.richKey(c.row.toInt(), c.col.toInt())] = c.paras.mapNotNull { cp ->
            para(cp.style, cp.styleId, cp.runs, cp.align, cp.image, null, cp.before, cp.after, cp.line, cp.indent, cp.firstLine, cp.pageBreak, cp.level, false, cp.dropCap, inCell = true)?.also { it.standIn = cp.standIn; it.tight = cp.tight }
        }
    }

    private fun Para.draws(p: NPara) = holds(p.drawings, p.piece)
    /** The objects of the file in this paragraph. */
    internal fun Para.holds(list: List<documents.core.DocDrawing>, of: documents.core.DocPiece?) {
        of?.let { piece = FilePiece(it.`object`.toInt(), it.pieces.toInt(), it.look?.scene(), textBox?.copy(), image?.let(FilePiece::shown)) }
        if (list.isEmpty()) return
        drawings = list.mapNotNull { it.scene() }
        drawnAlone = !isBlock && text.isEmpty() && drawings.any { it.inText }
    }

    /**
     * [trimEnd]: drop empty paragraphs at the end again once pictures the platform cannot read are left out (the RTF reader
     * does this for its own result).
     */
    fun model(d: DocData, trimEnd: Boolean = false): DocModel {
        val n = d.paras.size
        val got = arrayOfNulls<Para>(n)
        for ((k, p) in d.paras.withIndex()) if (!p.standIn)
            got[k] = para(p.style, p.styleId, p.runs, p.align, p.image, p.table, p.before, p.after, p.line, p.indent, p.firstLine, p.pageBreak, p.level, p.joined, p.dropCap, p.sectionBreak, p.textBox, p.mark, p.start,
                Triple(p.keepNext, p.keepLines, p.widow))?.also { it.colBreak = p.colBreak; it.tight = p.tight; it.hidden = p.hidden; it.kept = p.kept.toInt(); it.draws(p) }
        // Which stand-ins stay, which page breaks they take over and what the end trim drops is
        // decided in the Rust core (core_more.rs); making the paragraphs stays here, because a
        // picture the platform cannot read is only known here.
        val plan = documents.core.rustDocPlan(
            d.paras.map { it.standIn },
            d.paras.map { it.image != null },
            got.map { it != null },
            d.paras.map { it.pageBreak },
            d.paras.mapIndexed { k, p -> p.drawings.isEmpty() && if (p.standIn) p.runs.all { it.text.isEmpty() } else got[k]?.text?.isEmpty() ?: true },
            d.paras.mapIndexed { k, p -> if (p.standIn) false else got[k]?.isBlock ?: false },
            d.paras.mapIndexed { k, p -> if (p.standIn) false else got[k]?.let { it.image != null || it.table != null } ?: false },
            trimEnd,
        )
        for ((k, p) in d.paras.withIndex()) {
            if (!p.standIn || !plan.keep[k]) continue
            got[k] = para(p.style, p.styleId, p.runs, p.align, null, null, p.before, p.after, p.line, p.indent, p.firstLine, p.pageBreak, p.level, p.joined)?.also { it.standIn = true; it.colBreak = p.colBreak; it.tight = p.tight; it.draws(p) }
        }
        for (k in 0 until n) if (plan.clearBreak[k]) got[k]?.pageBreak = false
        val paras = ArrayList<Para>(n)
        val at = IntArray(n) { -1 }   // index of each read paragraph in the model (pictures left out shift the rest)
        for (k in 0 until n) { if (!plan.keep[k]) continue; val q = got[k] ?: continue; at[k] = paras.size; paras += q }
        val pg = d.page
        val looks = DocLooks(d.byStyle.associateTo(LinkedHashMap()) { style(it.style) to it.look.kotlin() },
            d.byId.associateTo(LinkedHashMap()) { it.id to it.look.kotlin() }, PageSetup(pg.w, pg.h, pg.left, pg.right, pg.top, pg.bottom, pg.cols, pg.colGap, pg.lineNumbers, pg.color), d.bullets)
        val m = DocModel(paras, looks)
        m.header = d.header; m.footer = d.footer; m.firstPage = d.firstPage; m.firstHeader = d.firstHeader; m.firstFooter = d.firstFooter
        m.headerArt = d.headerArt.kotlin(); m.footerArt = d.footerArt.kotlin()
        m.fonts = d.fonts.map { EmbeddedFont(it.family, it.bold, it.italic, it.data) }
        m.damaged = d.damaged; m.kept = d.kept
        // Pictures that the platform cannot read: a save has them again.
        m.leftOut = d.leftOut + d.paras.withIndex().filter { (k, p) -> p.kept > 0u && got[k] == null }.map { it.value.kept - 1u }
        m.watermark = d.watermark; m.trackedChanges = d.trackedChanges; m.revAuthor = d.revAuthor; m.footnotes.addAll(d.footnotes)
        m.endnotes.addAll(d.endnotes)
        m.evenOdd = d.evenOdd; m.evenHeader = d.evenHeader; m.evenFooter = d.evenFooter
        for (b in d.bookmarks) m.bookmarks += Bookmark(b.name, b.para?.toInt()?.let { at.getOrNull(it) }?.let { m.paras.getOrNull(it) })
        for (sec in d.sections) m.sections += SectionProps(sec.header, sec.footer)
        for (c in d.comments) m.comments += Comment(c.author, c.date, c.text, c.para?.toInt()?.let { at.getOrNull(it) }?.let { m.paras.getOrNull(it) }, c.quote)
        d.comments.forEachIndexed { k, c -> m.comments[k].done = c.done; m.comments[k].parent = c.parent?.toInt()?.takeIf { it != k }?.let { m.comments.getOrNull(it) } }
        return m
    }

    private fun Para.cell() = DocCellPara(style.ordinal.toUByte(), styleId, runs.map { it.native() }, align, image?.native(), before, after, line, indent, firstLine, pageBreak, level, standIn, dropCap, tight)

    /** The paragraphs that go to the core: all but the place of a picture that comes back at a save, as long as nobody typed there. */
    fun sent(m: DocModel): List<Para> = m.paras.filterNot { m.leftOut.isNotEmpty() && it.standIn && !it.isBlock && it.text.isEmpty() }.ifEmpty { m.paras.toList() }
    fun data(m: DocModel): DocData {
        val live = sent(m)
        fun at(p: Para?) = live.indexOfFirst { it === p }.takeIf { it >= 0 }?.toUInt()
        val paras = live.map { p ->
            val t = p.table?.let { t ->
                NTable(t.cells.map { it.toList() }, t.borders, t.widths.toList(),
                    t.rich.entries.sortedBy { it.key }.map { (k, ps) -> DocRichCell((k ushr 16).toUInt(), (k and 0xFFFF).toUInt(), ps.map { it.cell() }) },
                    t.spans.entries.sortedBy { it.key }.map { (k, v) -> DocCellSpan((k ushr 16).toUInt(), (k and 0xFFFF).toUInt(), v.first.toUInt(), v.second.toUInt()) },
                    t.shading.entries.sortedBy { it.key }.map { (k, v) -> DocCellValue((k ushr 16).toUInt(), (k and 0xFFFF).toUInt(), v) },
                    t.textDir.entries.sortedBy { it.key }.map { (k, v) -> DocCellValue((k ushr 16).toUInt(), (k and 0xFFFF).toUInt(), v) },
                    t.cellPad, t.borderStyle, t.repeatHeader, t.lines.map { DocEdge(it.width, it.color) },
                    t.vAlign.entries.sortedBy { it.key }.map { (k, v) -> DocCellValue((k ushr 16).toUInt(), (k and 0xFFFF).toUInt(), v) })
            }
            NPara(p.style.ordinal.toUByte(), p.styleId, p.runs.map { it.native() }, p.align, p.image?.native(), t, p.before, p.after, p.line, p.indent, p.firstLine, p.pageBreak, p.level, p.joined, false, p.dropCap, p.sectionBreak, p.textBox?.let { DocTextBox(it.text, it.shape, it.fill) }, p.mark?.native(), p.start,
                p.keepNext, p.keepLines, p.widow, p.hidden, p.kept.toUInt(), colBreak = p.colBreak, tight = p.tight)
        }
        val lk = m.looks; val pg = lk.page
        return DocData(paras, lk.byStyle.map { (s, l) -> DocStyleLook(s.ordinal.toUByte(), l.native()) }, lk.byId.map { (id, l) -> DocIdLook(id, l.native()) },
            DocPage(pg.wPt, pg.hPt, pg.left, pg.right, pg.top, pg.bottom, pg.cols, pg.colGap, pg.lineNumbers, pg.color), m.header, m.footer, m.firstPage, m.firstHeader, m.firstFooter,
            m.watermark, m.comments.map { c -> NComment(c.author, c.date, c.text, at(c.para), c.quote,
                c.parent?.let { p -> m.comments.indexOfFirst { it === p }.takeIf { it >= 0 }?.toUInt() }, c.done) },
            m.trackedChanges, m.revAuthor, m.footnotes.toList(),
            m.bookmarks.map { b -> DocBookmark(b.name, at(b.para)) },
            m.sections.map { DocSection(it.header, it.footer) }, lk.bullets, m.headerArt.native(), m.footerArt.native(),
            m.fonts.map { documents.core.DocFontData(it.family, it.bold, it.italic, it.data) }, m.damaged,
            endnotes = m.endnotes.toList(), evenOdd = m.evenOdd, evenHeader = m.evenHeader, evenFooter = m.evenFooter,
            kept = m.kept, leftOut = m.leftOut)
    }

    private inline fun <T> io(f: () -> T): T = try { f() } catch (e: CoreException) { throw IOException(e.message, e) } catch (e: documents.core.InternalException) { throw IOException("Internal fault in the core: ${e.message}", e) }

    fun readRtf(bytes: ByteArray, keepChanges: Boolean = false): DocModel =
        io { model(if (keepChanges) documents.core.readRtfChanges(bytes) else documents.core.readRtf(bytes), trimEnd = true) }
    /** An EPUB book: its chapters in reading order, with their pictures (a book with DRM gives an error that says so). */
    fun readEpub(bytes: ByteArray): DocModel = io { model(documents.core.docFromEpub(bytes)) }
    fun readDocx(bytes: ByteArray, rejectChanges: Boolean = false, keepChanges: Boolean = false): DocModel =
        io { model(documents.core.readDocx(bytes, rejectChanges, keepChanges)) }
    fun writeDocx(m: DocModel): ByteArray = documents.core.writeDocx(data(m))
    fun readOdt(bytes: ByteArray, rejectChanges: Boolean = false, keepChanges: Boolean = false): DocModel =
        io { model(if (keepChanges) documents.core.readOdtChanges(bytes) else documents.core.readOdt(bytes, rejectChanges)) }
    fun writeOdt(m: DocModel): ByteArray = documents.core.writeOdt(data(m))
    fun writeRtf(m: DocModel): ByteArray = documents.core.writeRtf(data(m))

    /** The document as one HTML page (pictures inline), written by the Rust core. */
    fun toHtml(m: DocModel, xhtml: Boolean = false): String = documents.core.docToHtml(data(m.accepted()), xhtml)

    /** Reads an HTML page (headings, paragraphs, lists, tables, data-URL pictures, links, inline formats). */
    fun fromHtml(html: String): DocModel = model(documents.core.docFromHtml(html))

    /** The document as an EPUB 3 book (chapters at each Heading 1). [modifiedUtc] is "YYYY-MM-DDThh:mm:ssZ". */
    fun toEpub(m: DocModel, title: String, language: String = "en", id: String = "urn:uuid:voffice", modifiedUtc: String): ByteArray =
        io { documents.core.docToEpub(data(m.accepted()), title, language, id, modifiedUtc) }

    /** The text of a document as it is now, for [grammar]: a long check then runs away from the main thread. */
    class CheckText(m: DocModel) {
        internal val paras = m.paras.indices.filter { !m.paras[it].isBlock }
        internal val texts = paras.map { m.paras[it].text }
        /** Text that Track Changes marked deleted: it still shows, and it is not checked. */
        internal val deleted = paras.flatMapIndexed { k, i ->
            var at = 0
            m.paras[i].runs.mapNotNull { r -> val from = at; at += r.text.length
                if (r.rev == 2) documents.core.DeletedText(k.toUInt(), from.toUInt(), at.toUInt()) else null }
        }
    }

    /**
     * One possible grammar or typing problem in paragraph [para], whose text was [text] at the check; [start] and [end] are UTF-16
     * offsets in it. [before], [fault] and [after] are the words to show, and [labels] those for the button of each suggestion.
     */
    data class GrammarIssue(val para: Int, val text: String, val start: Int, val end: Int, val rule: String, val message: String,
                            val suggestions: List<String>, val before: String, val fault: String, val after: String, val labels: List<String>)

    /** Grammar and typing checks for a document (Rust core). The text says its language; [language] (the app's) counts only where it cannot. */
    fun grammar(t: CheckText, language: String): List<GrammarIssue> =
        documents.core.grammarCheckDocument(t.texts, t.deleted, language).map { d ->
            val i = d.issue; val k = d.paragraph.toInt()
            GrammarIssue(t.paras[k], t.texts[k], i.start.toInt(), i.end.toInt(), i.rule, i.message, i.suggestions, d.before, d.fault, d.after, d.labels)
        }

    enum class WordKind { NOUN, VERB, ADJECTIVE, ADVERB }
    /** Words for one meaning of a word. [meaning] is a few words, or empty. */
    data class Sense(val kind: WordKind, val meaning: String, val words: List<String>)

    /** Offline thesaurus (Rust core): the words for each meaning of [word], with its ending and capitals. Empty when unknown. */
    fun thesaurus(word: String): List<Sense> =
        documents.core.thesaurusLookup(word).map { Sense(WordKind.entries[it.kind.toInt()], it.meaning, it.words) }

    /** The word to look up: the selection without the spaces around it, or the word at the caret. Empty when there is none. */
    fun wordAt(text: String, from: Int, to: Int): IntRange =
        documents.core.thesaurusWordAt(text, minOf(from, to).coerceIn(0, text.length).toUInt(), maxOf(from, to).coerceIn(0, text.length).toUInt())
            .let { it[0].toInt() until it[1].toInt() }

    /** The result of [compare]: [doc] is the revised document with differences as tracked changes. */
    data class Comparison(val doc: DocModel, val insertions: Int, val deletions: Int, val changedParagraphs: Int)

    /** Compares two documents; accept/reject the marked changes in the result as usual. */
    fun compare(original: DocModel, revised: DocModel, author: String = "Author"): Comparison {
        val r = documents.core.docCompare(data(original.accepted()), data(revised.accepted()), author)
        return Comparison(model(r.doc), r.insertions.toInt(), r.deletions.toInt(), r.changedParagraphs.toInt())
    }

    /** An equation written in LaTeX as plain Unicode text ("x² + y² = r²"), MathML, or Office Math for .docx. */
    fun equationText(latex: String): String = documents.core.equationText(latex)
    fun equationMathml(latex: String): String = documents.core.equationToMathml(latex)
    fun equationOmml(latex: String): String = documents.core.equationToOmml(latex)
    fun equationFromOmml(xml: String): String = documents.core.equationFromOmml(xml)
}
