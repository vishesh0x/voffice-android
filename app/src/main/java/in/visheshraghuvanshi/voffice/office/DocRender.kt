package `in`.visheshraghuvanshi.voffice.office

import documents.core.DocAround
import documents.core.DocBlock
import documents.core.docFree
import documents.core.docSpotAt
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import java.io.OutputStream

// Android layout and PDF export of documents (the document model, readers and writers are in the shared module).

    /** Paginated PDF export (A4) drawn with StaticLayout. */
    /**
     * PDF of the document as it looks: its page size and margins, each style's font, size, colour, spacing and line height, run
     * formatting, page breaks, tables and pictures. Paragraphs break across pages line by line.
     */
fun Docx.exportPdf(m: DocModel, out: OutputStream) {
        val pdf = PdfDocument()
        var cur: PdfDocument.Page? = null
        fun page(n: Int, pg: PageSetup): android.graphics.Canvas { cur = pdf.startPage(PdfDocument.PageInfo.Builder(pg.wPt.toInt(), pg.hPt.toInt(), n).create()); return cur!!.canvas }
        layoutPages(m, begin = { n -> page(n, m.looks.page.sane()) }, sheet = ::page,
            end = { cur?.let { pdf.finishPage(it) } })
        pdf.writeTo(out); pdf.close()
    }

    /**
     * Lays the document out on pages of its own size (points): [begin] gives the canvas of page n, [end] finishes the current page.
     * [sheet], where there is one, gives it for the size of the page, because each section can have another.
     */
fun Docx.layoutPages(doc: DocModel, begin: (Int) -> android.graphics.Canvas, end: () -> Unit, sheet: ((Int, PageSetup) -> android.graphics.Canvas)? = null) {
        val m = doc.accepted()   // pages print the text with its tracked changes accepted
        DocFonts.use(m.fonts)
        val sheets = m.paperPages(); val maker = ParaMaker(m); val heads = PageHeads(m, maker, sheets)
        fun count(each: (Int) -> Unit) { val scratch = createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888); layoutBody(m, maker, sheets, heads, { _, sec -> each(sec); android.graphics.Canvas(scratch) }, {}) }
        // "Page {PAGE} of {PAGES}" needs the page count before the first page is drawn, and a file can number its pages section by
        // section: lay out once without drawing to count.
        val sections = ArrayList<Int>()
        val counts = (m.header + m.footer + m.firstHeader + m.firstFooter + m.evenHeader + m.evenFooter + m.sections.joinToString { it.header + it.footer }).let { it.contains(Notes.PAGES) || m.kept != null && it.contains(Notes.PAGE) }
        if (counts) count { sections += it }
        val total = sections.size
        val numbers = if (counts) m.kept?.pageNumbers(sections.map { it.toUInt() }) else null
        val pg = m.looks.page.sane()
        val hfPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF555555.toInt(); textAlign = Paint.Align.CENTER }
        // Header and footer pictures (a logo), decoded once for all pages.
        val artBitmaps = listOf(m.headerArt, m.footerArt).map { a -> a.pic?.let { `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(it.bytes, 800) } }
        fun hf(c: android.graphics.Canvas, text: String, baseline: Float, n: Int, art: HfArt = HfArt(), bmp: android.graphics.Bitmap? = null, header: Boolean = true, pg: PageSetup = sheets[0].page) {
            val pic = art.pic
            if (text.isBlank() && pic == null && art.ruleColor == null) return
            // The header's own font, colour and size, where the file gave them.
            val hfPaint = if (art.font.isEmpty() && art.textColor == null && art.size <= 0f) hfPaint else TextPaint(hfPaint).apply {
                if (art.font.isNotEmpty()) typeface = DocFonts.typeface(art.font, false, false)
                    ?: when (DocLooks.family(art.font)) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }
                art.textColor?.let { color = it }
                if (art.size > 0f) textSize = art.size.coerceIn(4f, 72f)
            }
            val lines = Notes.fields(numbers?.getOrNull(n - 1)?.let { text.replace(Notes.PAGE, it) } ?: text, n, total).split("\n")
            // The picture sits at the start of its tab place on the first line, as in Word.
            val picW = if (pic != null && bmp != null) (pic.frac * pg.textWidth).coerceIn(4f, pg.textWidth) else 0f
            val picH = if (picW > 0f) picW / pic!!.aspect.coerceIn(0.1f, 20f) else 0f
            // Text at tab stops: left at the left margin, centre in the middle, right at the right margin.
            lines.forEachIndexed { i, l ->
                val (left, mid, right) = Notes.tabParts(l)
                val y = baseline + i * 11f
                val gap = if (i == 0 && picW > 0f) picW + 4f else 0f
                if (i == 0 && picW > 0f && bmp != null) {
                    val textW = when (art.slot) { 0 -> hfPaint.measureText(left); 1 -> hfPaint.measureText(mid); else -> hfPaint.measureText(right) }
                    val x = when (art.slot) { 0 -> pg.left; 1 -> pg.wPt / 2 - (picW + 4f + textW) / 2; else -> pg.wPt - pg.right - textW - (if (textW > 0f) 4f else 0f) - picW }
                    val top = y - 3f - picH / 2
                    c.drawBitmap(bmp, null, android.graphics.RectF(x, top, x + picW, top + picH), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                if (left.isNotEmpty()) c.drawText(left, pg.left + (if (art.slot == 0) gap else 0f) + hfPaint.measureText(left) / 2, y, hfPaint)
                if (mid.isNotEmpty()) c.drawText(mid, pg.wPt / 2 + (if (art.slot == 1) gap / 2 else 0f), y, hfPaint)
                if (right.isNotEmpty()) c.drawText(right, pg.wPt - pg.right - hfPaint.measureText(right) / 2, y, hfPaint)
            }
            // The line under the header or over the footer, across the text width.
            art.ruleColor?.let { col ->
                val tall = maxOf(11f, picH)
                val ly = if (header) baseline + (lines.size - 1) * 11f + maxOf(6f, picH / 2) else baseline - tall + 1f
                c.drawLine(pg.left, ly, pg.wPt - pg.right, ly, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; strokeWidth = 0.5f })
            }
        }
        // The watermark is drawn first, so the page's text lies over it: large, light grey, corner to corner.
        val wm = m.watermark.trim()
        val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40888888; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD; textSize = 100f }
        fun watermark(c: android.graphics.Canvas, pg: PageSetup) {
            if (wm.isEmpty()) return
            val diag = Math.hypot(pg.wPt.toDouble(), pg.hPt.toDouble()).toFloat(); wmPaint.textSize = 100f; wmPaint.textSize = (100f * diag * 0.7f / wmPaint.measureText(wm)).coerceIn(24f, 160f)
            c.withRotation(-Math.toDegrees(Math.atan2(pg.hPt.toDouble(), pg.wPt.toDouble())).toFloat(), pg.wPt / 2, pg.hPt / 2) {
                c.drawText(wm, pg.wPt / 2, pg.hPt / 2 - (wmPaint.descent() + wmPaint.ascent()) / 2, wmPaint)
            }
        }
        // The objects that the text does not see lie where the file puts them, behind the text of their page or over it.
        val arts = HashMap<Int, MutableList<Triple<DocScene, Float, Float>>>()
        val wholes = WholeObjects(m.paras)
        if (m.paras.any { p -> wholes.drawings(p).any { it.place != null } }) {
            val scratch = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
            layoutBody(m, maker, sheets, heads, { _, _ -> android.graphics.Canvas(scratch) }, {}) { i, page, y ->
                for (d in wholes.drawings(m.paras[i])) d.place?.let { arts.getOrPut(page) { ArrayList() } += Triple(d, it.x, if (it.ofSheet) it.y else y + it.y) }
            }
        }
        val paperColor = if (pg.color != 0) pg.color else android.graphics.Color.WHITE
        fun drawn(c: android.graphics.Canvas, n: Int, behind: Boolean) {
            for ((d, x, y) in arts[n].orEmpty()) if (d.place?.behind == behind) { c.save(); c.translate(x, y); d.draw(c, 1f, paperColor, maker); c.restore() }
        }
        var canvas: android.graphics.Canvas? = null; var sheetNo = 0; var before = -1; var over: (() -> Unit)? = null
        layoutBody(m, maker, sheets, heads, begin = { n, sec -> val pg = sheets[sec.coerceIn(0, sheets.lastIndex)].page; (sheet?.invoke(n, pg) ?: begin(n)).also { c ->
            canvas = c; sheetNo = n
            // The page colour under everything on the page.
            if (pg.color != 0) c.drawColor(pg.color)
            // A page that is only there because the next one is a left or a right page.
            if (heads.blank(n)) { over = null; return@also }
            watermark(c, pg)
            val opens = sec != before; before = sec
            val lines = sheets[sec.coerceIn(0, sheets.lastIndex)].borders
            if (lines?.behind == true) drawPageLines(c, lines, opens)
            over = if (lines?.behind == false) ({ drawPageLines(c, lines, opens) }) else null
            val number = numbers?.getOrNull(n - 1) ?: n.toString()
            val shown = listOf(false, true).map { heads.on(n, sec, opens, it, number, total.toString()) }
            for (f in 0..1) shown[f]?.let { heads.draw(c, it, sec, f == 1) }
            drawn(c, n, behind = true)
            // A section with a header or footer of its own shows it, as each letter of a mail merge.
            val header = shown[0]?.text ?: m.headerOfSection(sec).takeIf { it != m.header } ?: m.headerOn(n)
            val footer = shown[1]?.text ?: m.footerOfSection(sec).takeIf { it != m.footer } ?: m.footerOn(n)
            // The file's logo and lines go with the default header and footer (not a different first page's or even pages').
            val own = !(m.firstPage && n == 1) && !(m.evenOdd && heads.number(n) % 2 == 0)
            if (shown[0]?.lay == null) hf(c, header, pg.top / 2 + 3f, n, if (own) m.headerArt else HfArt(), artBitmaps[0], header = true, pg = pg)
            if (shown[1]?.lay == null) hf(c, footer, pg.hPt - pg.bottom / 2 - (footer.split("\n").size - 1) * 11f + 3f, n, if (own) m.footerArt else HfArt(), artBitmaps[1], header = false, pg = pg)
        } }, end = { canvas?.let { drawn(it, sheetNo, behind = false) }; over?.invoke(); end() })
    }

/** Whether the object stands in a line of text: on a line, and not too high for a page. */
internal val DocScene.standsInLine: Boolean get() = at != null && inText && place == null && h <= 500f && w > 0f

/** Draws the scene at the origin, [k] pixels for a point; [paper] is the colour under it, for text without a colour. */
fun DocScene.draw(c: android.graphics.Canvas, k: Float, paper: Int) = draw(c, k, paper, null)

/** The same, with the text of its shapes as [maker] lays out paragraphs: with its pictures, tables and lists. */
internal fun DocScene.draw(c: android.graphics.Canvas, k: Float, paper: Int, maker: ParaMaker?) {
    val own = if (maker == null || words == null && links.isEmpty()) null else slide.shapes.withIndex().associate { (i, sh) -> sh to i }
    Pptx.draw(c, SlideM(slide.shapes, bg = paper, layer = true), w * k, h * k, w, part = ShapePart(words = own?.let { all -> words@{ sh, l, t, bw, bh, onDark ->
        val shape = all[sh] ?: return@words false; val flow = maker!!.part(this, shape, onDark); val i = texts.indexOf(shape)
        if (flow == null && i < 0) return@words false
        val r = SlideText.room(sh, bw, bh, k); val wide = (r.width() / k).coerceAtLeast(8f); val high = (r.height() / k).coerceAtLeast(0f)
        val lay = flow?.lay ?: maker.box(this, i, wide, high, if (sh.anchor in 1..2) sh.anchor else 0, onDark) ?: return@words false
        c.withTranslation(l + bw / 2, t + bh / 2) {
            SlideText.turn(sh).let { if (it != 0f) rotate(it) }
            translate(r.left, r.top); scale(k, k)
            if (flow != null) { if (flow.to > flow.from) lay.draw(this, 0f, 0f, 0, flow.from, flow.to, flow.to < lay.heights[0]); return@withTranslation }
            // Text that is higher than its shape goes over the edge that it does not stand at.
            val over = lay.heights[0] - high
            lay.draw(this, 0f, if (over > 0f) when (sh.anchor) { 1 -> -over / 2; 2 -> -over; else -> 0f } else 0f, 0, 0f, lay.heights[0], false)
        }
        true
    } }))
}

    /** The body of [layoutPages]: paragraphs, tables and pictures page by page, then the footnotes and the endnotes. */
private fun layoutBody(m: DocModel, maker: ParaMaker, sheets: List<PaperPage>, heads: PageHeads, begin: (Int, Int) -> android.graphics.Canvas, end: () -> Unit, onPara: ((Int, Int, Float) -> Unit)? = null) {
        val known = Known()
        fun DocAround.early() = y.from.toInt() != 2 || y.by < 0f || y.align.toInt() != 0
        if (sheets.indices.any { (sheets[it].columns?.size ?: sheets[it].page.cols) > 1 && it < sheets.lastIndex && sheets[it + 1].starts == 1 } || sheets.any { it.stands % 2 == 1 } ||
            m.paras.any { p -> p.drawings.any { it.around != null } || p.piece?.look?.around != null || p.table != null && p.tablePlace(m.kept)?.around?.early() == true }) {
            val scratch = createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
            for (k in 1..6) { val even = HashMap(known.even); val early = known.early; val free = HashMap(known.free); layoutRun(m, maker, sheets, heads, known, { _, _ -> android.graphics.Canvas(scratch) }, {}, null); if (even == known.even && free == known.free && early == known.early) break }
        }
        layoutRun(m, maker, sheets, heads, known, begin, end, onPara)
}

/** What one run of the layout learns for the next one. */
private class Known {
    /** Columns over a section that goes on on the same page have the same height: for each section and page. */
    val even = HashMap<Pair<Int, Int>, Float>()
    /** For each page, the objects that reach over the paragraph that they belong to: the text before it goes around them too. */
    var early: Map<Int, Map<Long, DocBlock>> = emptyMap()
    /** The space that the text leaves free on each page where it does not stand at the top. */
    val free = HashMap<Int, Float>()
}

private fun layoutRun(m: DocModel, maker: ParaMaker, sheets: List<PaperPage>, heads: PageHeads, known: Known, begin: (Int, Int) -> android.graphics.Canvas, end: () -> Unit, onPara: ((Int, Int, Float) -> Unit)? = null) {
        val even = known.even; val early = HashMap<Int, LinkedHashMap<Long, DocBlock>>()
        /** The objects on this page that the text goes around. */
        var blocks = LinkedHashMap<Long, DocBlock>()
        var section = 0   // of the paragraph now laid out
        var sheet = sheets[0]; var pg = sheet.page
        var pageNo = 1; var opens = true
        var top = pg.top; var floor = pg.hPt - pg.bottom
        /** How high the page is for its text, and where that stands on it. */
        var high = 0f; var stands = 0
        fun room(blank: Boolean = false) {
            heads.begin(pageNo, section, blank)
            heads.room(pageNo, section, opens).let { top = it.first; floor = it.second }
            high = floor - top; stands = sheet.stands
            known.free[pageNo]?.let { top += when (stands) { 1 -> it / 2; 3 -> it; else -> 0f } }
        }
        /** This section has a column break: its columns end where the file says. */
        var cut = false
        // Newspaper columns: text fills a column top to bottom, then the next, then the next page.
        var cols = 1; var width = 0f; var col = 0; var left = 0f
        /** The widths of the columns, and the gap after each. */
        var wide = listOf(0f to 0f); var uneven = false
        // Paragraphs and tables laid out ahead (keep with next looks at the ones after), until they are drawn.
        val laid = HashMap<Int, Laid>()
        val tables = HashMap<Int, TableLay>()
        /** Goes to column [k]. What is laid out ahead for another width is laid out again. */
        fun toColumn(k: Int) { col = k; left = pg.left + wide.take(k).sumOf { (it.first + it.second).toDouble() }.toFloat(); if (width != wide[k].first) { width = wide[k].first; laid.clear(); tables.clear() } }
        /** Where the columns of this section start on this page, and how high those are that are full. */
        var band = 0f; val full = ArrayList<Float>()
        fun take() {
            val own = sheet.columns?.filter { it.w.isFinite() && it.gap.isFinite() }?.takeIf { it.isNotEmpty() }
            cols = (own?.size ?: pg.cols).coerceIn(1, 45)
            val gap = if (cols > 1) pg.colGap else 0f
            wide = own?.take(cols)?.map { it.w.coerceIn(20f, 5000f) to it.gap.coerceIn(0f, 5000f) } ?: List(cols) { ((pg.textWidth - gap * (cols - 1)) / cols).coerceAtLeast(20f) to gap }
            uneven = wide.any { kotlin.math.abs(it.first - wide[0].first) > 0.5f }
            toColumn(0); cut = false
        }
        class Pg(val canvas: android.graphics.Canvas)
        fun fresh() { blocks = LinkedHashMap(known.early[pageNo] ?: emptyMap()) }
        take(); room(); band = top; fresh()
        var page = Pg(begin(pageNo, section))
        var y = top
        /** The lower end of this column. */
        var bottomY = floor
        fun limit() { bottomY = if (col < cols - 1) even[section to pageNo]?.let { minOf(band + it, floor) } ?: floor else floor }
        limit()
        /** The line between the columns that have text, as long as the longest of them. */
        fun divide() {
            if (!sheet.columnLine || col == 0) return
            val low = band + maxOf(full.maxOrNull() ?: 0f, y - band); var x = pg.left
            for (k in 0 until col) { x += wide[k].first + wide[k].second; (x - wide[k].second / 2).let { page.canvas.drawLine(it, band, it, low, Paint().apply { strokeWidth = 0.5f; color = 0xFF000000.toInt() }) } }
        }
        /** The page is full, or its text ends. */
        fun done() {
            if (stands % 2 == 1) known.free[pageNo] = if (cols == 1 && blocks.isEmpty()) (high - (y - top) - 0.5f).coerceAtLeast(0f) else 0f
            end()
        }
        fun newPage() { divide(); done(); pageNo++; opens = false; fresh(); room(); page = Pg(begin(pageNo, section)); y = top; band = top; full.clear(); toColumn(0); limit() }
        /** Where text goes when the current column is full: the next column, or the next page. */
        fun nextFrame() { if (col < cols - 1) { full += y - band; toColumn(col + 1); y = band; limit() } else newPage() }
        fun ensure(h: Float) { if (y + h > bottomY && y > top) nextFrame() }
        /** Columns over a section that goes on are of one height: the next run knows it. */
        fun makeEven() {
            if (cols < 2 || cut) return
            val last = y - band; val key = section to pageNo; val now = even[key]
            if (now == null) even[key] = (full.sum() + last) / cols + 1f
            // The last column has more than the others: all get a part of it.
            else if (col == cols - 1 && last > now + 0.5f) even[key] = now + (last - now) / cols + 1f
        }
        /** The next section starts on a new page, which can have another size, or it goes on here with other columns. */
        fun nextSection() {
            val next = sheets[(section + 1).coerceAtMost(sheets.lastIndex)]
            laid.clear(); tables.clear()
            val same = kotlin.math.abs(next.page.wPt - pg.wPt) < 1f && kotlin.math.abs(next.page.hPt - pg.hPt) < 1f
            if (next.starts == 1 && same) {
                makeEven(); divide()
                y = maxOf(y, band + (full.maxOrNull() ?: 0f)); section++; sheet = next; pg = next.page; take(); band = y; full.clear(); limit()
                return
            }
            divide(); done()
            // A section that starts on an odd or an even page can need an empty page before it.
            if (next.starts == 2 + heads.number(pageNo) % 2) { pageNo++; opens = false; fresh(); room(blank = true); stands = 0; page = Pg(begin(pageNo, section)); end() }
            section++; sheet = next; pg = next.page; take()
            pageNo++; opens = true; fresh(); room(); page = Pg(begin(pageNo, section)); y = top; band = top; full.clear(); limit()
        }
        /** Draws a laid-out paragraph [off] from the left: [plan] says how many lines go in each column or page (`doc_split_lines`). [next] is told of each part after the first. */
        fun drawLayout(l: StaticLayout, heights: List<Float>, off: Float, strikes: List<Strike>, plan: List<UInt>, next: (Int, Int) -> Unit) {
            var line = 0
            for (count in plan) {
                if (count == 0u) { nextFrame(); continue }
                if (line > 0) nextFrame()
                val end = (line + count.toInt()).coerceAtMost(l.lineCount)
                if (end <= line) break
                if (line > 0) next(line, end - line)
                val c = page.canvas
                c.withTranslation(left + off, y - l.getLineTop(line)) { c.clipRect(0f, l.getLineTop(line).toFloat(), l.width.toFloat(), l.getLineBottom(end - 1).toFloat()); l.draw(c); drawStrikes(c, l, strikes) }
                y += heights.subList(line, end).sum()
                line = end
            }
        }
        // Footnotes are printed after the text, under a short rule, smaller.
        val notes = (if (m.footnotes.isEmpty()) emptyList() else listOf(Para(PStyle.BODY, listOf(Run("―――――", size = 9f)))) +
            m.footnotes.mapIndexed { k, t -> Para(PStyle.BODY, listOf(Run("${Notes.sup(k + 1)} $t", size = 9f))).also { it.after = 2f } }) +
            // Endnotes come after them, under their own rule, with their own marks (i, ii, iii...).
            (if (m.endnotes.isEmpty()) emptyList() else listOf(Para(PStyle.BODY, listOf(Run("―――――", size = 9f)))) +
                m.endnotes.mapIndexed { k, t -> Para(PStyle.BODY, listOf(Run("${Notes.endSup(k + 1)} $t", size = 9f))).also { it.after = 2f } })
        val all = m.paras + notes
        val wholes = WholeObjects(m.paras)
        val labels = DocLists.labels(all, m.looks, m.kept)
        fun built(i: Int): Laid = laid.getOrPut(i) {
            val p = all[i]; val look = m.looks.of(p); val mine = i < m.paras.size
            maker.lay(p, look, labels[i], if (mine) m.space(i, top = true) else p.before ?: look.before, if (mine) m.space(i, top = false) else p.after ?: look.after, width)
        }
        /** Whether paragraphs [a] and [b] stand in one box of lines and colour. */
        fun sameBox(a: Int, b: Int): Boolean {
            val p = m.paras.getOrNull(a)?.place(m.kept) ?: return false
            return m.paras.getOrNull(b)?.let { !it.pageBreak && p.joins(it.place(m.kept)) } == true
        }
        /** The colour and the lines around the part of paragraph [i] that stands in this column: [n] lines from line [from]. */
        fun drawBox(f: documents.core.DocParaPlace, heights: List<Float>, from: Int, n: Int, i: Int) {
            val above = from > 0 || sameBox(i - 1, i); val below = sameBox(i, i + 1)
            val whole = from + n >= heights.size
            val y0 = y - if (from == 0 && above && y > top) built(i).before.coerceAtMost(y - top) else 0f
            val y1 = (if (above) y else y + f.rules[0].room) + heights.subList(from, (from + n).coerceAtMost(heights.size)).sum() + if (whole) (if (below) built(i).after else f.rules[2].room) else 0f
            val x0 = left + (if (f.rtl == true) f.right else f.start) - f.rules[1].room; val x1 = left + width - (if (f.rtl == true) f.start else f.right) + f.rules[3].room
            drawParaBox(page.canvas, f, android.graphics.RectF(x0, y0, x1, y1), topLine = !above, bottomLine = whole && !below)
        }
        /** Gives an object of [w] by [h] that the text goes around its place, when the top of its paragraph is at [own]: its corner. */
        fun place(key: Long, a: DocAround, w: Float, h: Float, own: Float): Pair<Float, Float> {
            val x = docSpotAt(a.x, w, pg.wPt, pg.left, pg.wPt - pg.right, left, left + width)
            var at = docSpotAt(a.y, h, pg.hPt, pg.top, pg.hPt - pg.bottom, own, own)
            if (a.y.from.toInt() == 2) at = at.coerceAtMost(floor - h).coerceAtLeast(0f)   // it stays on the page of its paragraph
            val b = DocBlock(x - a.room[0], at - a.room[1], x + w + a.room[2], at + h + a.room[3], a.side)
            blocks[key] = b
            if (b.top < y - 0.5f) early.getOrPut(pageNo) { LinkedHashMap() }[key] = b
            return x to at
        }
        /** Whether an object of a paragraph at [own] has no room over the end of this page, and has it on the next one: only text that stands beside it can stay with it here. */
        fun crowds(a: DocAround, w: Float, h: Float, own: Float): Boolean {
            if (a.y.from.toInt() != 2 || own <= top + 0.5f) return false
            val at = docSpotAt(a.y, h, pg.hPt, pg.top, pg.hPt - pg.bottom, own, own)
            if (at + h <= floor + 0.5f || at - own + h > floor - top) return false
            if (a.side.toInt() == 4) return true
            val x = docSpotAt(a.x, w, pg.wPt, pg.left, pg.wPt - pg.right, left, left + width); val up = floor - h
            return blocks.values.any { it.left < x + w && it.right > x && it.top < floor && it.bottom > up }
        }
        /** What is [w] wide and [h] high and cannot go around an object goes on under it. */
        fun pass(x: Float, w: Float, h: Float) {
            if (blocks.isEmpty()) return
            val all = blocks.values.toList()
            while (y < bottomY) { val f = docFree(all, x, x + w, y, h); if (f.whole) break; y = f.next }
        }
        /** Draws the lines of paragraph [i] beside the objects of the page, and the others under them. */
        fun drawAround(i: Int, t: Laid, text: CharSequence, justRtl: Boolean, widow: Boolean) {
            val margin = (t.layout.text as? android.text.Spanned)?.getSpans(0, 1, android.text.style.LeadingMarginSpan::class.java)?.firstOrNull()
            val rest = (margin?.getLeadingMargin(false) ?: 0).toFloat(); val first = if (t.cap != null) rest else (margin?.getLeadingMargin(true) ?: 0).toFloat()
            val far = (width - t.xOff - t.layout.width).coerceAtLeast(0f)   // the indent at the other side
            val shade = t.place?.shade ?: 0
            var pos = 0; var h = t.heights[0]; var misses = 0
            while (pos < text.length) {
                val all = blocks.values.toList(); val lead = if (pos == 0) first else rest
                if (pos > 0 && !uneven && docFree(all, left, left + width, y, 1e6f).whole && known.early[pageNo + 1].isNullOrEmpty()) {
                    val l = t.part(text, pos, text.length, (t.layout.width - rest).toInt())
                    val hs = t.high(l)
                    val room = (floor - band).coerceAtLeast(20f)
                    var plan = documents.core.docSplitLines(hs, bottomY - y, room, y <= top, false, widow)
                    if (plan.firstOrNull() == 0u) { nextFrame(); plan = documents.core.docSplitLines(hs, bottomY - y, room, true, false, widow) }
                    fun back(n: Int) { if (shade != 0) page.canvas.drawRect(left + t.xOff, y, left + width - far, y + hs.take(n).sum(), Paint().apply { color = shade }) }
                    back(plan.firstOrNull()?.toInt() ?: 0)
                    drawLayout(l, hs, t.xOff + if (justRtl) 0f else rest, t.strikes, plan) { a, n -> if (shade != 0) page.canvas.drawRect(left + t.xOff, y, left + width - far, y + hs.subList(a, a + n).sum(), Paint().apply { color = shade }) }
                    return
                }
                if (y + h > bottomY && y > top) { nextFrame(); continue }
                val f = docFree(all, left, left + width, y, h)
                // Where nothing is free on page after page, the text stands over the objects.
                val parts = if (misses > 50) listOf(left, left + width) else f.parts
                val line = ArrayList<Pair<Float, StaticLayout>>(); var end = pos
                for (k in parts.indices step 2) {
                    val near = if (k == 0) t.xOff + if (justRtl) 0f else lead else 0f
                    val l0 = parts[k] + near; var w = parts[k + 1] - l0 - if (k + 2 == parts.size) far + if (justRtl) lead else 0f else 0f
                    // A column that is no wider than the indents has some room all the same.
                    if (w < 20f) { if (!f.whole && misses <= 50) continue; w = 20f }
                    val l = t.part(text, end, minOf(text.length, end + 1500), w.toInt()); val e = l.getLineEnd(0)
                    // A part that is too narrow for one word stays empty.
                    if (e < text.length && e > end && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit() && !Character.isIdeographic(text[e].code) && !f.whole && misses <= 50) continue
                    line += l0 to l; end = e
                    if (end >= text.length || end > 0 && text[end - 1] == '\n') break
                }
                if (line.isEmpty()) { misses++; if (f.next + h > bottomY && y > top) nextFrame() else y = f.next; continue }
                val base = line.maxOf { it.second.getLineBaseline(0) }; val high = line.maxOf { t.high(it.second).first() }
                if (high > h + 0.5f && misses <= 50) { h = high; continue }   // a higher line can reach an object that the lower one did not
                if (pos == 0 && onPara != null && i < m.paras.size) onPara(i, pageNo, y)
                val c = page.canvas
                if (shade != 0) for (k in parts.indices step 2) c.drawRect(parts[k] + if (k == 0) t.xOff else 0f, y, parts[k + 1] - if (k + 2 == parts.size) far else 0f, y + high, Paint().apply { color = shade })
                if (pos == 0 && t.label.isNotEmpty()) c.drawText(t.label, parts[0] + t.labelX, y + base, t.labelPaint)
                for ((x, l) in line) c.withTranslation(x, y + base - l.getLineBaseline(0)) { c.clipRect(0f, 0f, l.width.toFloat(), l.getLineBottom(0).toFloat()); l.draw(c); drawStrikes(c, l, t.strikes) }
                y += high; h = high; pos = end
            }
        }
        val bareTop = m.kept?.spacing()?.bareTop == true
        fun tableLay(i: Int): TableLay = tables.getOrPut(i) { TableLay(maker, TableGrid(all[i], m.kept, width)) }
        for ((idx, p) in all.withIndex()) {
            if (idx in 1..m.paras.lastIndex && all[idx - 1].sectionBreak) nextSection()
            // The space over a paragraph counts at the top of a page only where the file starts that page, and not where the one before is full.
            val starts = (idx == 0 || all[idx - 1].sectionBreak || p.pageBreak) && !bareTop
            if (p.colBreak) { nextFrame(); cut = true } else if (p.pageBreak && idx > 0 && (y > top || col > 0)) newPage()
            // The room of the next column or page.
            val frame = when { col + 1 == cols - 1 -> floor - band; col + 1 < cols -> (even[section to pageNo] ?: (floor - band)).coerceAtMost(floor - band); else -> floor - top }.coerceAtLeast(20f)
            val im = p.image; val tb = p.table
            // The charts, shapes and groups that take room come first, each under the other.
            val hidden = wholes.hides(p)   // the object of the file shows in place of this paragraph
            val inLine = !hidden && p.drawings.any { it.standsInLine }
            val (beside, inFlow) = wholes.drawings(p).filter { it.place == null && !it.standsInLine }.partition { it.around != null && it.h <= floor - top }
            if (beside.isNotEmpty()) {
                // They stay with the first line of their paragraph. Their place is from its start, and that is over its space.
                val words = if (!hidden && (inLine || !(p.drawnAlone && p.text.isEmpty())) && im == null && tb == null && p.textBox == null) built(idx) else null
                if (y > top) {
                    val (_, lines, widow) = if (words != null) keepsOf(p, words.look) else Triple(false, false, false)
                    if (documents.core.docSplitLines(words?.heights ?: listOf(14f), bottomY - y - (words?.before ?: 0f), frame, false, lines, widow).firstOrNull() == 0u) nextFrame()
                    else if (beside.any { crowds(it.around!!, it.w, it.h, y) }) nextFrame()
                }
                if (onPara != null && idx < m.paras.size && words == null) onPara(idx, pageNo, y)
                beside.forEachIndexed { k, d ->
                    val (x, at) = place((idx.toLong() shl 20) + k, d.around!!, d.w, d.h, y)
                    if (onPara == null) page.canvas.withTranslation(x, at) { d.draw(page.canvas, 1f, if (pg.color != 0) pg.color else 0xFFFFFFFF.toInt(), maker) }
                }
            }
            // One on the page has its own size and side, also where that is in the margins.
            fun free(d: DocScene) = d.x != null && cols == 1
            fun fit(d: DocScene) = minOf(1f, (if (free(d)) pg.wPt else width) / d.w, frame / d.h)
            if (inFlow.isNotEmpty() || p.drawnAlone && !inLine || hidden) {
                if (onPara != null && idx < m.paras.size) {
                    val first = inFlow.firstOrNull()?.let { it.h * fit(it) } ?: 0f
                    val over = y > top && y + first > bottomY
                    onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else y)
                }
                for (d in inFlow) {
                    val k = fit(d)
                    pass(left, minOf(width, d.w * k), d.h * k); ensure(d.h * k)
                    val x = if (free(d) && k == 1f) d.x ?: left else left + when (d.align) { 1 -> (width - d.w * k) / 2; 2 -> width - d.w * k; else -> 0f }
                    if (onPara == null) { page.canvas.save(); page.canvas.translate(x, y); d.draw(page.canvas, k, if (pg.color != 0) pg.color else 0xFFFFFFFF.toInt(), maker); page.canvas.restore() }
                    y += d.h * k + 6f
                }
                if (hidden || p.drawnAlone && p.text.isEmpty() && !inLine) continue
            }
            val placed = inFlow.isNotEmpty() || beside.isNotEmpty() && im != null   // its place is known already
            if (onPara != null && idx < m.paras.size && im != null) { val over = y > top && y + 14f > bottomY; onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else y) }
            if (im != null && onPara != null) {   // only the places count: the picture need not be read
                val dh = width * im.frac * im.hPx.coerceAtLeast(1) / im.wPx.coerceAtLeast(1)
                pass(left, width * im.frac, dh); ensure(dh); y += dh + 6f
                continue
            }
            if (im != null) {
                val bm = `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(im.bytes, 2000)   // the page is 595 pt wide: 2000 px is sharp in print
                if (bm != null) {
                    val dw = width * im.frac; val dh = dw * bm.height / bm.width
                    pass(left, dw, dh); ensure(dh)
                    val x = left + when (p.align) { 1 -> (width - dw) / 2; 2 -> width - dw; else -> 0f }
                    page.canvas.drawBitmap(bm, null, android.graphics.RectF(x, y, x + dw, y + dh), Paint(Paint.FILTER_BITMAP_FLAG)); y += dh + 6f; bm.recycle()
                }
                continue
            }
            if (tb != null) {
                val lay = tableLay(idx); tables.remove(idx); val grid = lay.grid
                val around = grid.place?.around; val high = lay.heights.sum()
                if (around != null && high <= floor - top && grid.width <= pg.wPt) {
                    if (y > top && y + 14f > bottomY) nextFrame()
                    if (onPara != null && idx < m.paras.size) onPara(idx, pageNo, y)
                    val (x, at) = place(idx.toLong() shl 20, around, grid.width, high, y)
                    var down = at
                    for (r in 0 until lay.rows) { lay.draw(page.canvas, x, down, r, 0f, lay.heights[r], false); down += lay.heights[r] }
                    continue
                }
                pass(left + grid.x, grid.width, lay.heights.firstOrNull() ?: 0f)
                if (y > top) y += grid.place?.over?.coerceIn(0f, 500f) ?: 0f
                fun put(r: Int, from: Float, to: Float, more: Boolean) { lay.draw(page.canvas, left + grid.x, y, r, from, to, more); y += lay.pieceHeight(r, from, to) }
                val head = if (tb.repeatHeader && lay.rows > 1 && lay.heights[0] < frame / 2) lay.heights[0] else 0f
                fun turn(r: Int) { nextFrame(); if (head > 0f && r > 0) put(0, 0f, lay.heights[0], false) }
                for (r in 0 until lay.rows) {
                    val h = lay.heights[r]
                    if (y > top && y + h > bottomY) {
                        // The row goes to the next page, unless a part of it can stay here or it is higher than a page.
                        val at = lay.cut(r, 0f, bottomY - y)
                        // One whose text all fits, with only empty space over the end of the page, moves as a whole.
                        val part = grid.splits(r) && at > 0.5f && lay.pieceHeight(r, 0f, lay.textEnd(r)) > bottomY - y
                        if (!part && (h <= frame - head || at <= 0.5f)) turn(r)
                    } else if (r == 0 && head > 0f && y > top && y + h + minOf(lay.heights[1], lay.least(1)) > bottomY) nextFrame()
                    if (r == 0 && onPara != null && idx < m.paras.size) onPara(idx, pageNo, y)
                    var from = 0f; var turns = 0
                    while (true) {
                        val room = bottomY - y
                        if (lay.pieceHeight(r, from, h) <= room + 0.5f || turns > 2000) { put(r, from, h, false); break }
                        val fresh = y <= top + head + 0.5f
                        var to = lay.cut(r, from, room)
                        if (to <= from + 0.5f) { if (!fresh) { turn(r); turns++; continue }; to = from + room.coerceAtLeast(20f) }   // one line that is higher than the page
                        if (to >= h) { put(r, from, h, false); break }
                        put(r, from, to, true); from = to
                        // Only empty space is left of a very high row: some pages of it are enough.
                        if (++turns > 20 && from > lay.textEnd(r)) break
                        turn(r)
                    }
                }
                y += grid.place?.under?.coerceIn(0f, 500f) ?: 0f
                if (grid.place != null) continue
                y += 6f
                continue
            }
            val box = p.textBox
            if (box != null) {   // as on screen: in the middle, 85 % of the width, with its outline and its colour
                val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.75f; color = 0xFF000000.toInt() }
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = box.fill }
                val x0 = left + width * 0.075f; val x1 = left + width * 0.925f
                if (box.shape == 3) {
                    ensure(20f)
                    if (onPara != null && idx < m.paras.size) onPara(idx, pageNo, y)
                    if (box.fill != 0) ink.color = box.fill
                    page.canvas.drawLine(left + width * 0.1f, y + 10f, left + width * 0.9f, y + 10f, ink.apply { strokeWidth = 1.5f }); y += 20f
                    continue
                }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFF000000.toInt(); typeface = maker.face(maker.body.font, false, false) }
                val padX = 14f; val padY = 10f
                val l = StaticLayout.Builder.obtain(box.text, 0, box.text.length, tp, (x1 - x0 - 2 * padX).toInt().coerceAtLeast(20)).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
                ensure(minOf(l.height + 2 * padY, frame))
                if (onPara != null && idx < m.paras.size) onPara(idx, pageNo, y)
                // A box that is higher than the page goes on, as a box of its own, on the next one.
                var line = 0
                while (line < l.lineCount) {
                    var end = line + 1
                    while (end < l.lineCount && l.getLineBottom(end) - l.getLineTop(line) + 2 * padY <= bottomY - y) end++
                    val h = l.getLineBottom(end - 1) - l.getLineTop(line) + 2 * padY
                    val r = android.graphics.RectF(x0, y, x1, y + h); val round = when (box.shape) { 1 -> 12f; 2 -> h / 2; else -> 0f }
                    val c = page.canvas
                    if (box.fill != 0) c.drawRoundRect(r, round, round, fill)
                    c.drawRoundRect(r, round, round, ink)
                    c.save(); c.translate(x0 + padX, y + padY - l.getLineTop(line)); c.clipRect(0f, l.getLineTop(line).toFloat(), l.width.toFloat(), l.getLineBottom(end - 1).toFloat()); l.draw(c); c.restore()
                    y += h; line = end
                    if (line < l.lineCount) nextFrame()
                }
                y += 6f
                continue
            }
            if (p.vanishes) { if (onPara != null && !placed && idx < m.paras.size) onPara(idx, pageNo, y); continue }
            var t = built(idx); val look = t.look
            // Keep with next: this paragraph, the ones after it that keep with next too, and the lines of the one after them
            // that have to stay with it start on the next column or page when they do not fit here but fit on an empty one.
            if (keepsOf(p, look).first && y > top) {
                var need = 0f; var j = idx
                while (j < all.size && need <= frame) {
                    val q = all[j]
                    if (q.isBlock) {
                        // A table after a paragraph that keeps with next: its first row stays with the paragraph, as in Word.
                        val t2 = q.table
                        if (j > idx && t2 != null && t2.cells.isNotEmpty()) {
                            need += minOf(tableLay(j).least(0), tableLay(j).heights[0])
                        }
                        break
                    }
                    val b = built(j)
                    val (kn, kl, wc) = keepsOf(q, b.look)
                    if (j > idx && !kn) { need += b.before + documents.core.docKeptHeight(b.heights, kl, wc); break }
                    need += (if (j > idx) b.before else 0f) + b.heights.sum() + b.after
                    if (!kn) break
                    j++
                }
                if (documents.core.docKeepBreakBefore(need, bottomY - y - t.before, frame, false)) { nextFrame(); t = built(idx) }
            }
            val own = y
            y += if (y > top || starts) t.before else 0f
            // How many lines go in each column or page (keep lines together and widow / orphan control are decided in the core).
            val (_, keepLines, widow) = keepsOf(p, look)
            // A paragraph that fits whole where it is goes there as one piece: this is what the core's split gives too, and it saves
            // a call into the core for each paragraph (a 100,000-line text file is laid out again while typing).
            var plan = if (t.heights.isNotEmpty() && t.heights.sum() <= bottomY - y) listOf(t.heights.size.toUInt())
                else documents.core.docSplitLines(t.heights, bottomY - y, frame, y <= top, keepLines, widow)
            if (onPara != null && !placed && idx < m.paras.size) { val over = y > top && plan.firstOrNull() == 0u; onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else own) }
            if (plan.firstOrNull() == 0u) { nextFrame(); t = built(idx); plan = documents.core.docSplitLines(t.heights, bottomY - y, frame, true, keepLines, widow) }
            // The large first letters stay with the lines beside them.
            t.cap?.let { k ->
                val n = minOf(k.lines, t.heights.size); val now = plan.first { it > 0u }.toInt()
                if (now < n && y > top && k.high <= frame) { nextFrame(); t = built(idx); plan = documents.core.docSplitLines(t.heights, bottomY - y, frame, true, keepLines, widow) }
            }
            val layout = t.layout; val paint = t.paint; val label = t.label; val mark = t.mark; val markW = t.markW
            val around = t.place?.takeIf { it.framed }
            // Beside an object each line has its own width, and so it has in columns of different widths.
            val shared = t.mark == null && t.heights.isNotEmpty() && layout.text.isNotEmpty() && (uneven && plan.size > 1 || blocks.isNotEmpty() && !docFree(blocks.values.toList(), left, left + width, y, t.heights.sum()).whole ||
                y + t.heights.sum() > bottomY && !known.early[pageNo + 1].isNullOrEmpty())
            if (shared) {
                // Beside an object they are an object too.
                t.cap?.let { k ->
                    if (y + k.high > bottomY && y > top) nextFrame()
                    val rtl = t.place?.rtl == true
                    val at = if (rtl) 0f else (docFree(blocks.values.toList(), left, left + width, y, t.heights[0]).parts.firstOrNull() ?: left) - left
                    if (onPara == null) k.draw(page.canvas, left + at, y)
                    val x = if (rtl) left + width - k.side else left + at
                    if (k.side > 0f) blocks[(idx.toLong() shl 20) + 0xFFFFF] = DocBlock(x, y, x + k.side, y + k.high - 0.5f, 0u)
                }
                val text = android.text.SpannableStringBuilder(layout.text).also { s -> s.getSpans(0, s.length, android.text.style.LeadingMarginSpan::class.java).forEach(s::removeSpan) }
                drawAround(idx, t, text, t.place?.rtl == true, widow); laid.remove(idx); y += t.after
                continue
            }
            if (around != null && onPara == null) drawBox(around, t.heights, 0, plan.firstOrNull()?.toInt() ?: 0, idx)
            if (around != null && !sameBox(idx - 1, idx)) y += around.rules[0].room
            if (label.isNotEmpty() && layout.lineCount > 0) {   // the list label hangs in the indent, on the first line
                ensure((layout.getLineBottom(0) - layout.getLineTop(0)).toFloat())
                page.canvas.drawText(label, left + t.labelX, y + layout.getLineBaseline(0), t.labelPaint)
            }
            if (mark != null && layout.lineCount > 0) {
                ensure((layout.getLineBottom(0) - layout.getLineTop(0)).toFloat())
                `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(mark.bytes, 200)?.let { bm ->
                    val h = markW / mark.aspect.coerceIn(0.1f, 20f)
                    val mid = y + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
                    val mx = left + p.indent + t.hang
                    page.canvas.drawBitmap(bm, null, android.graphics.RectF(mx, mid - h / 2, mx + markW, mid + h / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                }
            }
            if (onPara == null) t.cap?.draw(page.canvas, left, y)
            drawLayout(layout, t.heights, t.xOff, t.strikes, plan) { from, n -> if (around != null && onPara == null) drawBox(around, t.heights, from, n, idx) }
            if (around != null && !sameBox(idx, idx + 1)) y += around.rules[2].room
            laid.remove(idx)
            if (look.ruleBelow != 0 && t.place == null) { page.canvas.drawLine(left, y + 4f, left + width, y + 4f, Paint().apply { color = look.ruleBelow; strokeWidth = 0.75f }); y += 5f }
            y += t.after
        }
        known.early = early
        divide(); done()
    }

/** The pagination that applies to [p]: its own setting, else its style's (keep with next, keep lines together, widow control). */
private fun keepsOf(p: Para, look: Look) = Triple(p.keepNext ?: look.keepNext, p.keepLines ?: look.keepLines, p.widow ?: look.widow)

/** The room that a line at a side of a paragraph needs. */
internal val documents.core.DocRule.room: Float get() = if (width > 0f) width.coerceIn(0f, 100f) + space.coerceIn(0f, 100f) else 0f

/** The colour and the lines around a paragraph, in [r]. */
internal fun drawParaBox(c: android.graphics.Canvas, f: documents.core.DocParaPlace, r: android.graphics.RectF, topLine: Boolean, bottomLine: Boolean) {
    if (f.shade != 0) c.drawRect(r, Paint().apply { color = f.shade })
    drawRules(c, f.rules, r, topLine, bottomLine)
}

/** The lines around a page: [first] says whether it is the first one of its section. */
private fun drawPageLines(c: android.graphics.Canvas, b: documents.core.DocPageBorders, first: Boolean) {
    if (b.pages.toInt() == 1 && !first || b.pages.toInt() == 2 && first || b.corners.size < 4) return
    drawRules(c, b.rules, android.graphics.RectF(b.corners[0], b.corners[1], b.corners[2], b.corners[3]))
}

/** Lines at the sides of [r], inside it: top, left, bottom, right. */
private fun drawRules(c: android.graphics.Canvas, rules: List<documents.core.DocRule>, r: android.graphics.RectF, topLine: Boolean = true, bottomLine: Boolean = true) {
    rules.forEachIndexed { side, rule ->
        if (rule.width <= 0f || side == 0 && !topLine || side == 2 && !bottomLine) return@forEachIndexed
        val w = rule.width.coerceIn(0.1f, 100f); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (rule.color != 0) rule.color else 0xFF000000.toInt(); style = Paint.Style.STROKE; strokeWidth = w }
        fun line(at: Float) = when (side) {
            0 -> c.drawLine(r.left, r.top + at, r.right, r.top + at, p); 1 -> c.drawLine(r.left + at, r.top, r.left + at, r.bottom, p)
            2 -> c.drawLine(r.left, r.bottom - at, r.right, r.bottom - at, p); else -> c.drawLine(r.right - at, r.top, r.right - at, r.bottom, p)
        }
        when (rule.kind.toInt()) {
            1 -> { p.strokeWidth = w / 3; line(w / 6); line(w * 5 / 6) }
            2 -> { p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(w * 4, w * 3), 0f); line(w / 2) }
            3 -> { p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(w, w), 0f); line(w / 2) }
            else -> line(w / 2)
        }
    }
}

/** A tab as wide as its stop needs, filled with [lead]. */
internal class TabSpan(private val wide: Float, private val lead: Char?) : android.text.style.ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) paint.getFontMetricsInt(fm)
        return wide.toInt().coerceAtLeast(1)
    }
    override fun draw(canvas: android.graphics.Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val em = paint.textSize; val to = x + wide
        if (lead == null || wide < em * 0.3f) return
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paint.color; strokeWidth = (em * 0.06f).coerceAtLeast(0.3f) }
        if (lead == '_') { canvas.drawLine(x, y + p.strokeWidth, to, y + p.strokeWidth, p); return }
        // The marks stand on one grid in all lines, so that those of two lines are one under the other.
        val step = em * if (lead == '-') 0.35f else 0.27f; val at = if (lead == '.') y - p.strokeWidth else y - em * 0.27f
        var k = kotlin.math.ceil(x / step) * step
        while (k + step * 0.6f <= to) { if (lead == '-') canvas.drawLine(k, at, k + step * 0.6f, at, p) else canvas.drawCircle(k + step * 0.3f, at, p.strokeWidth, p); k += step }
    }
}

/** A double-struck stretch of a laid-out text: [start] until [end], drawn for a font of [size] points in [color]. */
internal class Strike(val start: Int, val end: Int, val size: Float, val color: Int)

/** Two lines through each [Strike] of [l], on the canvas the layout was drawn on (Android draws one line through text). */
internal fun drawStrikes(c: android.graphics.Canvas, l: StaticLayout, strikes: List<Strike>) {
    for (s in strikes) {
        val e = minOf(s.end, l.text.length); if (s.start >= e) continue
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.color; strokeWidth = (s.size * 0.05f).coerceAtLeast(0.4f) }
        for (line in l.getLineForOffset(s.start)..l.getLineForOffset(e - 1)) {
            val a = maxOf(s.start, l.getLineStart(line)); val b = minOf(e, l.getLineEnd(line))
            if (a >= b) continue
            val x1 = l.getPrimaryHorizontal(a); val x2 = if (b == l.getLineEnd(line)) l.getLineRight(line) else l.getPrimaryHorizontal(b)
            val base = l.getLineBaseline(line).toFloat()
            for (h in floatArrayOf(0.38f, 0.22f)) c.drawLine(minOf(x1, x2), base - s.size * h, maxOf(x1, x2), base - s.size * h, paint)
        }
    }
}

/** The page (1-based) each of the document's paragraphs starts on, as the PDF export and printing lay it out. */
fun Docx.pagesOf(m: DocModel): IntArray = placesOf(m).pages

/** Where each paragraph starts in print: its page (1-based), and in points from the top of that page. */
class DocPlaces(val pages: IntArray, val tops: FloatArray)

fun Docx.placesOf(m: DocModel): DocPlaces {
    val n = m.paras.size
    val at = DocPlaces(IntArray(n) { 1 }, FloatArray(n))
    val scratch = createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
    val now = m.accepted(); val sheets = now.paperPages(); val maker = ParaMaker(now)
    layoutBody(now, maker, sheets, PageHeads(now, maker, sheets), { _, _ -> android.graphics.Canvas(scratch) }, {}) { i, page, y -> if (i < n) { at.pages[i] = page; at.tops[i] = y } }
    scratch.recycle()
    return at
}
