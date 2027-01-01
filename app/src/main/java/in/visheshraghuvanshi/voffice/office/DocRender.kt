package `in`.visheshraghuvanshi.voffice.office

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
        val pg = m.looks.page.sane()
        val pdf = PdfDocument()
        var cur: PdfDocument.Page? = null
        layoutPages(m, begin = { n -> cur = pdf.startPage(PdfDocument.PageInfo.Builder(pg.wPt.toInt(), pg.hPt.toInt(), n).create()); cur!!.canvas },
            end = { cur?.let { pdf.finishPage(it) } })
        pdf.writeTo(out); pdf.close()
    }

    /** Lays the document out on pages of its own size (points): [begin] gives the canvas of page n, [end] finishes the current page. */
fun Docx.layoutPages(doc: DocModel, begin: (Int) -> android.graphics.Canvas, end: () -> Unit) {
        val m = doc.accepted()   // pages print the text with its tracked changes accepted
        DocFonts.use(m.fonts)
        // "Page {PAGE} of {PAGES}" needs the page count before the first page is drawn: lay out once without drawing to count.
        val total = if ((m.header + m.footer + m.firstHeader + m.firstFooter + m.evenHeader + m.evenFooter + m.sections.joinToString { it.header + it.footer }).contains(Notes.PAGES)) {
            val scratch = createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
            var n = 0; layoutBody(m, { p, _ -> n = p; android.graphics.Canvas(scratch) }, {}); n
        } else 0
        val pg = m.looks.page.sane()
        val hfPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF555555.toInt(); textAlign = Paint.Align.CENTER }
        // Header and footer pictures (a logo), decoded once for all pages.
        val artBitmaps = listOf(m.headerArt, m.footerArt).map { a -> a.pic?.let { `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(it.bytes, 800) } }
        fun hf(c: android.graphics.Canvas, text: String, baseline: Float, n: Int, art: HfArt = HfArt(), bmp: android.graphics.Bitmap? = null, header: Boolean = true) {
            val pic = art.pic
            if (text.isBlank() && pic == null && art.ruleColor == null) return
            // The header's own font, colour and size, where the file gave them.
            val hfPaint = if (art.font.isEmpty() && art.textColor == null && art.size <= 0f) hfPaint else TextPaint(hfPaint).apply {
                if (art.font.isNotEmpty()) typeface = DocFonts.typeface(art.font, false, false)
                    ?: when (DocLooks.family(art.font)) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }
                art.textColor?.let { color = it }
                if (art.size > 0f) textSize = art.size.coerceIn(4f, 72f)
            }
            val lines = Notes.fields(text, n, total).split("\n")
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
        if (wm.isNotEmpty()) { val diag = Math.hypot(pg.wPt.toDouble(), pg.hPt.toDouble()).toFloat(); wmPaint.textSize = (100f * diag * 0.7f / wmPaint.measureText(wm)).coerceIn(24f, 160f) }
        fun watermark(c: android.graphics.Canvas) {
            if (wm.isEmpty()) return
            c.withRotation(-Math.toDegrees(Math.atan2(pg.hPt.toDouble(), pg.wPt.toDouble())).toFloat(), pg.wPt / 2, pg.hPt / 2) {
                c.drawText(wm, pg.wPt / 2, pg.hPt / 2 - (wmPaint.descent() + wmPaint.ascent()) / 2, wmPaint)
            }
        }
        // The objects that the text does not see lie where the file puts them, behind the text of their page or over it.
        val arts = HashMap<Int, MutableList<Triple<DocScene, Float, Float>>>()
        val wholes = WholeObjects(m.paras)
        if (m.paras.any { p -> wholes.drawings(p).any { it.place != null } }) {
            val scratch = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
            layoutBody(m, { _, _ -> android.graphics.Canvas(scratch) }, {}) { i, page, y ->
                for (d in wholes.drawings(m.paras[i])) d.place?.let { arts.getOrPut(page) { ArrayList() } += Triple(d, it.x, if (it.ofSheet) it.y else y + it.y) }
            }
        }
        val paperColor = if (pg.color != 0) pg.color else android.graphics.Color.WHITE
        fun drawn(c: android.graphics.Canvas, n: Int, behind: Boolean) {
            for ((d, x, y) in arts[n].orEmpty()) if (d.place?.behind == behind) { c.save(); c.translate(x, y); d.draw(c, 1f, paperColor); c.restore() }
        }
        var sheet: android.graphics.Canvas? = null; var sheetNo = 0
        layoutBody(m, begin = { n, sec -> begin(n).also { c ->
            // The page colour under everything on the page.
            if (pg.color != 0) c.drawColor(pg.color)
            watermark(c)
            drawn(c, n, behind = true)
            // A section with a header or footer of its own shows it, as each letter of a mail merge.
            val header = m.headerOfSection(sec).takeIf { it != m.header } ?: m.headerOn(n)
            val footer = m.footerOfSection(sec).takeIf { it != m.footer } ?: m.footerOn(n)
            // The file's logo and lines go with the default header and footer (not a different first page's or even pages').
            val own = m.hfKindOn(n) == 0
            hf(c, header, pg.top / 2 + 3f, n, if (own) m.headerArt else HfArt(), artBitmaps[0], header = true)
            hf(c, footer, pg.hPt - pg.bottom / 2 - (footer.split("\n").size - 1) * 11f + 3f, n, if (own) m.footerArt else HfArt(), artBitmaps[1], header = false)
            sheet = c; sheetNo = n
        } }, end = { sheet?.let { drawn(it, sheetNo, behind = false) }; end() })
    }

/** Draws the scene at the origin, [k] pixels for a point; [paper] is the colour under it, for text without a colour. */
fun DocScene.draw(c: android.graphics.Canvas, k: Float, paper: Int) =
    Pptx.draw(c, SlideM(slide.shapes, bg = paper, layer = true), w * k, h * k, w)

    /** The body of [layoutPages]: paragraphs, tables and pictures page by page, then the footnotes and the endnotes. */
private fun layoutBody(m: DocModel, begin: (Int, Int) -> android.graphics.Canvas, end: () -> Unit, onPara: ((Int, Int, Float) -> Unit)? = null) {
        val pg = m.looks.page.sane()
        val top = pg.top; val bottomY = pg.hPt - pg.bottom
        // Newspaper columns: text fills a column top to bottom, then the next, then the next page.
        val cols = pg.cols.coerceIn(1, 4); val gap = if (cols > 1) pg.colGap else 0f
        val width = (pg.textWidth - gap * (cols - 1)) / cols
        var col = 0
        var left = pg.left
        var pageNo = 1
        class Pg(val canvas: android.graphics.Canvas)
        var section = 0   // of the paragraph now laid out
        var page = Pg(begin(pageNo, section))
        var y = top
        fun newPage() { end(); pageNo++; page = Pg(begin(pageNo, section)); y = top; col = 0; left = pg.left }
        /** Where text goes when the current column is full: the next column, or the next page. */
        fun nextFrame() { if (col < cols - 1) { col++; left = pg.left + col * (width + gap); y = top } else newPage() }
        fun ensure(h: Float) { if (y + h > bottomY && y > top) nextFrame() }
        fun face(font: String?, bold: Boolean, italic: Boolean): Typeface {
            DocFonts.typeface(font, bold, italic)?.let { return it }
            val base = when (DocLooks.family(font)) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; else -> if (DocLooks.isLight(font) && !bold) Typeface.create("sans-serif-light", Typeface.NORMAL) else Typeface.SANS_SERIF }
            return Typeface.create(base, when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL })
        }
        /** Draws a laid-out paragraph at [x]: [plan] says how many lines go in each column or page (`doc_split_lines`). */
        fun drawLayout(l: StaticLayout, x: Float, strikes: List<Strike>, plan: List<UInt>) {
            var line = 0
            for (count in plan) {
                if (count == 0u) { nextFrame(); continue }
                if (line > 0) nextFrame()
                val end = (line + count.toInt()).coerceAtMost(l.lineCount)
                if (end <= line) break
                val c = page.canvas
                c.withTranslation(x, y - l.getLineTop(line)) { c.clipRect(0f, l.getLineTop(line).toFloat(), l.width.toFloat(), l.getLineBottom(end - 1).toFloat()); l.draw(c); drawStrikes(c, l, strikes) }
                y += l.getLineBottom(end - 1) - l.getLineTop(line)
                line = end
            }
        }
        val body = m.looks.byStyle[PStyle.BODY] ?: m.looks.body
        // Footnotes are printed after the text, under a short rule, smaller.
        val notes = (if (m.footnotes.isEmpty()) emptyList() else listOf(Para(PStyle.BODY, listOf(Run("―――――", size = 9f)))) +
            m.footnotes.mapIndexed { k, t -> Para(PStyle.BODY, listOf(Run("${Notes.sup(k + 1)} $t", size = 9f))).also { it.after = 2f } }) +
            // Endnotes come after them, under their own rule, with their own marks (i, ii, iii...).
            (if (m.endnotes.isEmpty()) emptyList() else listOf(Para(PStyle.BODY, listOf(Run("―――――", size = 9f)))) +
                m.endnotes.mapIndexed { k, t -> Para(PStyle.BODY, listOf(Run("${Notes.endSup(k + 1)} $t", size = 9f))).also { it.after = 2f } })
        /** Appends [runs] to [sb] with their own formats (bold, size, colour, font, ...); double-struck runs go into [strikes]
         *  ([size] is the paragraph's font size). */
        fun appendRuns(sb: android.text.SpannableStringBuilder, runs: List<Run>, bold: Boolean, italic: Boolean, strikes: MutableList<Strike>? = null, size: Float = body.sizePt, ink: Int = 0xFF000000.toInt()) {
            for (r in runs) {
                if (r.hidden) continue   // hidden text does not print
                // All caps print in capitals; the document keeps the text as typed.
                val st = sb.length; sb.append(if (r.caps) r.text.uppercase() else r.text); val en = sb.length
                if (r.b || r.i) sb.setSpan(android.text.style.StyleSpan(if (r.b && r.i) Typeface.BOLD_ITALIC else if (r.b) Typeface.BOLD else Typeface.ITALIC), st, en, 0)
                if (r.u) sb.setSpan(android.text.style.UnderlineSpan(), st, en, 0)
                if (r.strike && !r.doubleStrike) sb.setSpan(android.text.style.StrikethroughSpan(), st, en, 0)
                if (r.doubleStrike && en > st) strikes?.add(Strike(st, en, (if (r.size > 0f) r.size else size) * if (r.va != 0) 0.6f else 1f, if (r.color != 0) r.color else ink))
                if (r.size > 0f) sb.setSpan(android.text.style.AbsoluteSizeSpan(Math.round(r.size)), st, en, 0)
                if (r.color != 0) sb.setSpan(android.text.style.ForegroundColorSpan(r.color), st, en, 0)
                else if (r.link != null) sb.setSpan(android.text.style.ForegroundColorSpan(0xFF1155CC.toInt()), st, en, 0)
                if (r.link != null && !r.u) sb.setSpan(android.text.style.UnderlineSpan(), st, en, 0)
                if (r.hl != 0) sb.setSpan(android.text.style.BackgroundColorSpan(r.hl), st, en, 0)
                if (r.va != 0) {
                    sb.setSpan(if (r.va == 1) android.text.style.SuperscriptSpan() else android.text.style.SubscriptSpan(), st, en, 0)
                    sb.setSpan(android.text.style.RelativeSizeSpan(0.6f), st, en, 0)
                }
                r.font?.let { f -> sb.setSpan(android.text.style.TypefaceSpan(face(f, r.b || bold, r.i || italic)), st, en, 0) }
            }
        }
        val all = m.paras + notes
        val wholes = WholeObjects(m.paras)
        val pdfNums = DocLists.numbers(all)
        val frame = bottomY - top
        /** A text paragraph laid out for the column width, with its spacing, list label and line heights. */
        class Laid(val look: Look, val paint: TextPaint, val layout: StaticLayout, val before: Float, val after: Float, val label: String,
                   val hang: Float, val mark: ImageBlock?, val markW: Float, val xOff: Float, val strikes: List<Strike>, val heights: List<Float>)
        // Paragraphs laid out ahead (keep with next looks at the ones after), until they are drawn.
        val laid = HashMap<Int, Laid>()
        fun built(i: Int): Laid = laid.getOrPut(i) {
            val p = all[i]
            val look = m.looks.of(p)
            val prev = all.getOrNull(i - 1); val next = all.getOrNull(i + 1)
            fun same(o: Para?) = o != null && !o.isBlock && (o.styleId ?: o.style.name) == (p.styleId ?: p.style.name)
            val before = if (look.contextual && same(prev)) 0f else p.before ?: look.before
            val after = if (look.contextual && same(next)) 0f else p.after ?: look.after
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = look.sizePt; color = if (look.color != 0) look.color else 0xFF000000.toInt(); typeface = face(look.font, look.bold, look.italic)
            }
            val label = DocLists.label(p, pdfNums[i], m.looks)
            val hang = if (label.isNotEmpty()) 18f + 18f * p.level.coerceIn(0, DocLists.MAX) else 0f
            val strikes = ArrayList<Strike>()
            val txt = android.text.SpannableStringBuilder().also { sb ->
                if (p.runs.all { it.hidden }) sb.append(" ")
                appendRuns(sb, p.runs, look.bold, look.italic, strikes, look.sizePt, paint.color)
            }
            val align = when (p.align) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
            // A mark (a small square before a label) sits on the first line, before the text.
            val mark = p.mark
            val markW = if (mark != null) (mark.frac * width).coerceIn(2f, width / 4) else 0f
            val markGap = if (mark != null) 2f else 0f
            val layout = StaticLayout.Builder.obtain(txt, 0, txt.length, paint, (width - p.indent - hang - markW - markGap).toInt().coerceAtLeast(20)).setAlignment(align)
                .setLineSpacing(0f, (p.line ?: look.line) * 1.0f)
                .setJustificationMode(if (p.align == 3) android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD else android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE).build()
            Laid(look, paint, layout, before, after, label, hang, mark, markW, p.indent + hang + markW + markGap, strikes,
                List(layout.lineCount) { k -> (layout.getLineBottom(k) - layout.getLineTop(k)).toFloat() })
        }
        /** Where a table's columns are, its cell text paint and its cell padding. */
        class TableGeo(val cols: Int, val xs: FloatArray, val tp: TextPaint, val pad: Float)
        fun tableGeo(tb: TableData): TableGeo {
            val cols = tb.colCount.coerceAtLeast(1); val fr = tb.fractions()
            val xs = FloatArray(cols + 1).also { x -> for (c in 0 until cols) x[c + 1] = x[c] + width * fr.getOrElse(c) { 1f / cols } }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = body.sizePt; color = if (body.color != 0) body.color else 0xFF000000.toInt(); typeface = face(body.font, false, false) }
            return TableGeo(cols, xs, tp, tb.cellPad.coerceIn(0f, 30f))
        }
        /** The cells of row [r] laid out for their columns; double-struck stretches go into [strikes] (one list per column). */
        fun rowLayouts(tb: TableData, g: TableGeo, r: Int, strikes: List<MutableList<Strike>>): List<StaticLayout> {
            val row = tb.cells[r]; val tp = g.tp; val xs = g.xs; val pad = g.pad
            return (0 until g.cols).map { c ->
                val rich = tb.richAt(r, c)
                val t: CharSequence = if (!rich.isNullOrEmpty()) android.text.SpannableStringBuilder().also { sb ->
                    rich.forEachIndexed { k, cp -> if (k > 0) sb.append("\n"); if (cp.runs.all { it.hidden }) sb.append(" ") else appendRuns(sb, cp.runs, false, false, strikes[c], tp.textSize, tp.color) }
                } else row.getOrElse(c) { "" }.ifEmpty { " " }
                val al = when (rich?.firstOrNull()?.align) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
                StaticLayout.Builder.obtain(t, 0, t.length, tp, (xs[c + 1] - xs[c] - 2 * pad).toInt().coerceAtLeast(10)).setAlignment(al).build()
            }
        }
        for ((idx, p) in all.withIndex()) {
            if (idx in 1..m.paras.lastIndex && all[idx - 1].sectionBreak) section++
            if (p.pageBreak && idx > 0 && y > top) newPage()
            val im = p.image; val tb = p.table
            // The charts, shapes and groups that take room come first, each under the other.
            val hidden = wholes.hides(p)   // the object of the file shows in place of this paragraph
            val inFlow = wholes.drawings(p).filter { it.place == null }
            // One on the page has its own size and side, also where that is in the margins.
            fun free(d: DocScene) = d.x != null && cols == 1
            fun fit(d: DocScene) = minOf(1f, (if (free(d)) pg.wPt else width) / d.w, frame / d.h)
            if (inFlow.isNotEmpty() || p.drawnAlone || hidden) {
                if (onPara != null && idx < m.paras.size) {
                    val first = inFlow.firstOrNull()?.let { it.h * fit(it) } ?: 0f
                    val over = y > top && y + first > bottomY
                    onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else y)
                }
                for (d in inFlow) {
                    val k = fit(d)
                    ensure(d.h * k)
                    val x = if (free(d) && k == 1f) d.x ?: left else left + when (d.align) { 1 -> (width - d.w * k) / 2; 2 -> width - d.w * k; else -> 0f }
                    if (onPara == null) { page.canvas.save(); page.canvas.translate(x, y); d.draw(page.canvas, k, if (pg.color != 0) pg.color else 0xFFFFFFFF.toInt()); page.canvas.restore() }
                    y += d.h * k + 6f
                }
                if (hidden || p.drawnAlone && p.text.isEmpty()) continue
            }
            val placed = inFlow.isNotEmpty()   // its place is known already
            if (onPara != null && idx < m.paras.size && (im != null || tb != null)) { val over = y > top && y + 14f > bottomY; onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else y) }
            if (im != null && onPara != null) {   // only the places count: the picture need not be read
                val dh = width * im.frac * im.hPx.coerceAtLeast(1) / im.wPx.coerceAtLeast(1)
                ensure(dh); y += dh + 6f
                continue
            }
            if (im != null) {
                val bm = `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(im.bytes, 2000)   // the page is 595 pt wide: 2000 px is sharp in print
                if (bm != null) {
                    val dw = width * im.frac; val dh = dw * bm.height / bm.width
                    ensure(dh)
                    val x = left + when (p.align) { 1 -> (width - dw) / 2; 2 -> width - dw; else -> 0f }
                    page.canvas.drawBitmap(bm, null, android.graphics.RectF(x, y, x + dw, y + dh), Paint(Paint.FILTER_BITMAP_FLAG)); y += dh + 6f; bm.recycle()
                }
                continue
            }
            if (tb != null) {
                val g = tableGeo(tb); val cols = g.cols; val xs = g.xs; val pad = g.pad
                val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.5f; color = 0xFF000000.toInt() }
                // Each cell with its own fill, padding, formatted text and the file's own lines, as on screen.
                tb.cells.forEachIndexed { r, _ ->
                    val cellStrikes = List(cols) { ArrayList<Strike>() }
                    val layouts = rowLayouts(tb, g, r, cellStrikes)
                    val rh = layouts.maxOf { it.height } + pad
                    ensure(rh)
                    layouts.forEachIndexed { c, l ->
                        val x0 = left + xs[c]; val x1 = left + xs[c + 1]
                        tb.shading[TableData.richKey(r, c)]?.let { f -> page.canvas.drawRect(x0, y, x1, y + rh, Paint().apply { color = f }) }
                        // The cell's text sits at the top, in the centre or at the bottom of the row.
                        val dy = (rh - pad - l.height).coerceAtLeast(0f) * when (tb.vAlign[TableData.richKey(r, c)]) { 1 -> 0.5f; 2 -> 1f; else -> 0f }
                        page.canvas.save(); page.canvas.translate(x0 + pad, y + pad / 2 + dy); l.draw(page.canvas); drawStrikes(page.canvas, l, cellStrikes[c]); page.canvas.restore()
                        val e = tb.cellEdges(r, c)
                        if (e != null) {
                            fun ink(k: Int) = Paint().apply { color = if (e[k].color != 0) e[k].color else 0xFF000000.toInt() }
                            if (e[0].width > 0f) page.canvas.drawRect(x0, y, x1, y + e[0].width, ink(0))
                            if (e[1].width > 0f) page.canvas.drawRect(x0, y, x0 + e[1].width, y + rh, ink(1))
                            if (e[2].width > 0f) page.canvas.drawRect(x0, y + rh - e[2].width, x1, y + rh, ink(2))
                            if (e[3].width > 0f) page.canvas.drawRect(x1 - e[3].width, y, x1, y + rh, ink(3))
                        } else if (tb.borders) page.canvas.drawRect(x0, y, x1, y + rh, border)
                    }
                    y += rh
                }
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
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = 0xFF000000.toInt(); typeface = face(body.font, false, false) }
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
            val t = built(idx)
            val layout = t.layout; val look = t.look; val paint = t.paint; val label = t.label; val mark = t.mark; val markW = t.markW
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
                            val g = tableGeo(t2); need += rowLayouts(t2, g, 0, List(g.cols) { ArrayList() }).maxOf { it.height } + g.pad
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
                if (documents.core.docKeepBreakBefore(need, bottomY - y - t.before, frame, false)) nextFrame()
            }
            y += if (y > top) t.before else 0f
            // How many lines go in each column or page (keep lines together and widow / orphan control are decided in the core).
            val (_, keepLines, widow) = keepsOf(p, look)
            // A paragraph that fits whole where it is goes there as one piece: this is what the core's split gives too, and it saves
            // a call into the core for each paragraph (a 100,000-line text file is laid out again while typing).
            var plan = if (t.heights.isNotEmpty() && t.heights.sum() <= bottomY - y) listOf(t.heights.size.toUInt())
                else documents.core.docSplitLines(t.heights, bottomY - y, frame, y <= top, keepLines, widow)
            if (onPara != null && !placed && idx < m.paras.size) { val over = y > top && plan.firstOrNull() == 0u; onPara(idx, if (over) pageNo + 1 else pageNo, if (over) top else y) }
            if (plan.firstOrNull() == 0u) { nextFrame(); plan = documents.core.docSplitLines(t.heights, bottomY - y, frame, true, keepLines, widow) }
            if (label.isNotEmpty() && layout.lineCount > 0) {   // the list label hangs in the indent, on the first line
                ensure((layout.getLineBottom(0) - layout.getLineTop(0)).toFloat())
                page.canvas.drawText(label, left + p.indent, y + layout.getLineBaseline(0), paint)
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
            drawLayout(layout, left + t.xOff, t.strikes, plan)
            laid.remove(idx)
            if (look.ruleBelow != 0) { page.canvas.drawLine(left, y + 4f, left + width, y + 4f, Paint().apply { color = look.ruleBelow; strokeWidth = 0.75f }); y += 5f }
            y += t.after
        }
        end()
    }

/** The pagination that applies to [p]: its own setting, else its style's (keep with next, keep lines together, widow control). */
private fun keepsOf(p: Para, look: Look) = Triple(p.keepNext ?: look.keepNext, p.keepLines ?: look.keepLines, p.widow ?: look.widow)

/** A double-struck stretch of a laid-out text: [start] until [end], drawn for a font of [size] points in [color]. */
private class Strike(val start: Int, val end: Int, val size: Float, val color: Int)

/** Two lines through each [Strike] of [l], on the canvas the layout was drawn on (Android draws one line through text). */
private fun drawStrikes(c: android.graphics.Canvas, l: StaticLayout, strikes: List<Strike>) {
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
    layoutBody(m.accepted(), { _, _ -> android.graphics.Canvas(scratch) }, {}) { i, page, y -> if (i < n) { at.pages[i] = page; at.tops[i] = y } }
    scratch.recycle()
    return at
}
