package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

// A paragraph laid out for the print and the PDF export. Lengths are in points.

/** A text paragraph laid out for a width, with its spacing, list label and line heights. */
internal class Laid(val look: Look, val paint: TextPaint, val layout: StaticLayout, val before: Float, val after: Float, val label: String,
           val hang: Float, val mark: ImageBlock?, val markW: Float, val xOff: Float, val strikes: List<Strike>, val heights: List<Float>,
           val place: documents.core.DocParaPlace?, val labelPaint: TextPaint, val labelX: Float,
           /** Lays a part of the same text out for another width. */
           val part: (CharSequence, Int, Int, Int) -> StaticLayout,
           /** The heights of the lines of such a part. */
           val high: (StaticLayout) -> List<Float>,
           /** Its large first letters, which are not in [layout]. */
           val cap: LaidCap? = null)

/** The large first letters of a paragraph, [x] from the start of its column, beside the first [lines] of its lines; [side] is the room that these leave for them. */
internal class LaidCap(val layout: StaticLayout, val x: Float, val side: Float, val lines: Int, /** From the top of the lines to what the letters stand on. */ val base: Float, /** How high the lines are together. */ val high: Float) {
    fun draw(c: android.graphics.Canvas, left: Float, top: Float) { val s = c.save(); c.translate(left + x, top + base - layout.getLineBaseline(0)); layout.draw(c); c.restoreToCount(s) }
}

/** The room that the first [lines] lines leave for the large letters, and where the others start. */
private class CapMargin(private val lines: Int, private val first: Int, private val rest: Int) : android.text.style.LeadingMarginSpan.LeadingMarginSpan2 {
    override fun getLeadingMargin(first: Boolean): Int = if (first) this.first else rest
    override fun getLeadingMarginLineCount(): Int = lines
    override fun drawLeadingMargin(c: android.graphics.Canvas?, p: Paint?, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence?, start: Int, end: Int, first: Boolean, layout: Layout?) = Unit
}

/** Lays out the paragraphs of [m], in the text and in the cells of its tables. */
internal class ParaMaker(val m: DocModel, /** What holds the places of the paragraphs. */ val kept: documents.core.DocKept? = m.kept,
                         /** The colour of text without one. */ private val ink: Int = 0xFF000000.toInt()) {
    /** The number of the page that is drawn, and how many there are: for the text of shapes in a header. */
    var page = "1" to "1"
    private val boxes = HashMap<Triple<DocScene, Int, Pair<String, String>?>, TableLay?>()
    private val inner = HashMap<Pair<documents.core.DocKept, Boolean>, ParaMaker>()

    /** The boxes whose text goes on from one to the next. */
    private val chains by lazy(LazyThreadSafetyMode.NONE) { BoxChains(m) }

    /** What shape number [shape] of [d] shows of a text that goes through more than one box. */
    fun part(d: DocScene, shape: Int, dark: Boolean): BoxPart? = if (d.links.isEmpty()) null else chains.part(d, shape, dark) { at, i, width -> at.words?.let { w -> headBody(w, i.toUInt(), 0, width)?.let { cell(it, w, width, 0f, 0, dark) } } }

    /** The text of shape number [i] of [d] ([DocScene.texts]), laid out [width] points wide and at least [height] high. [dark]: what is behind it. */
    fun box(d: DocScene, i: Int, width: Float, height: Float, middle: Int, dark: Boolean): TableLay? {
        val words = d.words ?: return null
        boxes[Triple(d, i, null)]?.let { return it }
        return boxes.getOrPut(Triple(d, i, page)) {
            val body = headBody(words, i.toUInt(), 0, width) ?: return@getOrPut null
            if (body.counts) body.tell(page.first, page.second)
            cell(body, words, width, height, middle, dark).also { if (!body.counts) boxes[Triple(d, i, null)] = it }
        }
    }

    private fun cell(body: HeadBody, words: documents.core.DocKept, width: Float, height: Float, middle: Int, dark: Boolean): TableLay {
        body.para.table!!.vAlign[0] = middle
        val maker = inner.getOrPut(words to dark) { ParaMaker(m, words, if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()) }
        return TableLay(maker, TableGrid(body.para, words, width), height)
    }

    val body: Look = m.looks.byStyle[PStyle.BODY] ?: m.looks.body
    private val tabEvery = m.tabEvery()
    private val fits = FontFits(::face)

    /** A size that a letter can have: a damaged file can say any. */
    private fun size(pt: Float): Float = if (pt.isFinite()) pt.coerceIn(1f, 1638f) else 11f

    fun face(font: String?, bold: Boolean, italic: Boolean): Typeface {
        DocFonts.typeface(font, bold, italic)?.let { return it }
        val base = when (DocLooks.family(font)) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; else -> if (DocLooks.isLight(font) && !bold) Typeface.create("sans-serif-light", Typeface.NORMAL) else Typeface.SANS_SERIF }
        return Typeface.create(base, when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL })
    }

    /** Appends [runs] to [sb] with their own formats (bold, size, colour, font, ...); double-struck runs go into [strikes]
     *  ([size] is the paragraph's font size). */
    fun appendRuns(sb: android.text.SpannableStringBuilder, runs: List<Run>, bold: Boolean, italic: Boolean, strikes: MutableList<Strike>? = null, size: Float = body.sizePt, ink: Int = 0xFF000000.toInt(), font: String? = body.font, auto: Int = 0xFF000000.toInt(), lines: FontLines? = null) {
        for (r in runs) {
            if (r.hidden) continue   // hidden text does not print
            // All caps print in capitals; the document keeps the text as typed.
            val st = sb.length; sb.append(if (r.caps) r.text.uppercase() else r.text); val en = sb.length
            val isBold = r.b || bold && r.off and Run.NOT_BOLD == 0; val isItalic = r.i || italic && r.off and Run.NOT_ITALIC == 0
            // Normal letters in a bold style need a typeface of their own.
            if (bold && !isBold || italic && !isItalic) { if (r.font == null) sb.setSpan(android.text.style.TypefaceSpan(face(font, isBold, isItalic)), st, en, 0) }
            else if (r.b || r.i) sb.setSpan(android.text.style.StyleSpan(if (r.b && r.i) Typeface.BOLD_ITALIC else if (r.b) Typeface.BOLD else Typeface.ITALIC), st, en, 0)
            if (r.u) sb.setSpan(android.text.style.UnderlineSpan(), st, en, 0)
            if (r.strike && !r.doubleStrike) sb.setSpan(android.text.style.StrikethroughSpan(), st, en, 0)
            if (r.doubleStrike && en > st) strikes?.add(Strike(st, en, (if (r.size > 0f) r.size else size) * if (r.va != 0) 0.6f else 1f, if (r.color != 0) r.color else ink))
            if (r.size > 0f) sb.setSpan(SizeSpan(size(r.size)), st, en, 0)
            val fit = fits.of(r.font ?: font, isBold, isItalic)
            if (fit.wide != 1f && en > st) sb.setSpan(android.text.style.ScaleXSpan(fit.wide), st, en, 0)
            lines?.add(st, en, size(if (r.size > 0f) r.size else size) * if (r.va != 0) 0.6f else 1f, fit)
            if (r.color != 0) sb.setSpan(android.text.style.ForegroundColorSpan(r.color), st, en, 0)
            else if (r.link != null) sb.setSpan(android.text.style.ForegroundColorSpan(0xFF1155CC.toInt()), st, en, 0)
            else if (r.off and Run.NOT_COLOR != 0) sb.setSpan(android.text.style.ForegroundColorSpan(auto), st, en, 0)
            if (r.link != null && !r.u) sb.setSpan(android.text.style.UnderlineSpan(), st, en, 0)
            if (r.hl != 0) sb.setSpan(android.text.style.BackgroundColorSpan(r.hl), st, en, 0)
            if (r.va != 0) {
                sb.setSpan(if (r.va == 1) android.text.style.SuperscriptSpan() else android.text.style.SubscriptSpan(), st, en, 0)
                sb.setSpan(android.text.style.RelativeSizeSpan(0.6f), st, en, 0)
            }
            r.font?.let { f -> sb.setSpan(android.text.style.TypefaceSpan(face(f, isBold, isItalic)), st, en, 0) }
        }
    }

    /** Text with a look of Japanese or Chinese text, as one letter of the line. One that is wider than the line goes on in the next ones. */
    private fun asian(r: Run, look: documents.core.DocAsianLook, width: Float, p: TextPaint, sb: android.text.SpannableStringBuilder, lines: FontLines, put: (Run) -> Unit) {
        val span = AsianSpan(look); var rest = r.text
        if (r.va != 0) p.textSize *= 0.6f
        while (rest.isNotEmpty()) {
            var n = rest.length
            if (look is documents.core.DocAsianLook.TwoLines) while (n > 2 && span.wide(rest.substring(0, n), p) > width) n -= maxOf(1, n / 16)
            if (n < rest.length && Character.isLowSurrogate(rest[n])) n--
            val st = sb.length; put(r.copy(text = rest.substring(0, n))); rest = rest.substring(n)
            // Small letters over more than a line stay away: the text has to go on in the next line.
            if (sb.length == st || look is documents.core.DocAsianLook.Ruby && span.wide(r.text, p) > width) continue
            sb.setSpan(AsianSpan(look), st, sb.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (look is documents.core.DocAsianLook.Ruby) lines.add(st, sb.length, SmallLetters(look, p.textSize))
        }
    }

    /** The objects that stand in the lines of this paragraph as letters do, in order. */
    private fun Para.inLine(): List<DocScene> = if (isBlock) emptyList() else drawings.filter { it.standsInLine }.sortedBy { it.at }

    /** Lays [p] out in the look [look] for [width] points. */
    fun lay(p: Para, look: Look, label: String, before: Float, after: Float, width: Float): Laid {
        val place = p.place(kept)
        // Text without a colour of its own is white on a dark colour behind its paragraph, as in Word.
        val auto = if (place != null && `in`.visheshraghuvanshi.voffice.ui.isDark(place.shade)) 0xFFFFFFFF.toInt() else ink
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size(look.sizePt); typeface = face(look.font, look.bold, look.italic)
            color = if (look.color != 0) look.color else auto
        }
        // A list of the file says where its number and its text stand.
        val own = place?.mark?.takeIf { label.isNotEmpty() }
        val labelPaint = if (own == null) paint else TextPaint(paint).apply {
            typeface = face(own.font.ifEmpty { look.font }, own.bold ?: look.bold, own.italic ?: look.italic)
            if (own.size > 0f) textSize = own.size
            if (own.color != 0) color = own.color
        }
        val number = if (own != null) `in`.visheshraghuvanshi.voffice.ui.NumberAt(place, own, labelPaint.measureText(label), tabEvery, width) else null
        val hang = if (label.isNotEmpty() && number == null) 18f + 18f * p.level.coerceIn(0, DocLists.MAX) else 0f
        val strikes = ArrayList<Strike>(); val inLine = p.inLine()
        // The large first letters are no part of the lines.
        val drop = if (p.dropCap && p.mark == null) place?.drop ?: documents.core.docDrop() else null
        val big = if (drop == null) 0 else documents.core.docDropLen(drop, p.text).toInt()
        val (letters, runs) = if (big == 0) emptyList<Run>() to p.runs else p.runs.partAt(big)
        val kind = place?.lineKind?.toInt() ?: 0
        val lines = FontLines(kind, place?.line?.coerceIn(1f, 1584f) ?: 0f, if (kind != 0) 1f else (p.line ?: look.line).coerceIn(0.1f, 20f), place?.grid?.takeIf { it.isFinite() }?.coerceIn(0f, 500f) ?: 0f)
        val txt = android.text.SpannableStringBuilder().also { sb ->
            // A paragraph with nothing else has the height of its objects.
            if (inLine.isEmpty() && runs.all { it.hidden || it.text.isEmpty() }) { sb.append(" "); lines.add(0, 1, size(look.sizePt), fits.of(look.font, look.bold, look.italic)) }
            var from = big; var next = 0
            fun objects(until: Int) { while (next < inLine.size && inLine[next].at!! <= until) {
                val d = inLine[next++]; val k = minOf(1f, (width - (place?.right ?: 0f) - (place?.left ?: 0f)).coerceAtLeast(20f) / d.w); val st = sb.length
                sb.append('\uFFFC'); sb.setSpan(SceneSpan(d, k, this), st, st + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); lines.add(st, d.h * k)
            } }
            fun put(r: Run) = appendRuns(sb, listOf(r), look.bold, look.italic, strikes, look.sizePt, paint.color, look.font, auto, lines)
            for (r in runs.together()) {
                val look2 = r.asian?.look
                if (look2 != null && !r.hidden && r.text.isNotEmpty()) {
                    while (next < inLine.size && inLine[next].at!! < from + r.text.length) objects(inLine[next].at!!)
                    asian(r, look2, width - (place?.left ?: p.indent) - (place?.right ?: 0f), TextPaint(paint).apply { if (r.size > 0f) textSize = size(r.size); typeface = face(r.font ?: look.font, r.bold(look), r.italic(look)) }, sb, lines, ::put)
                    from += r.text.length; continue
                }
                // A part of the text ends at each object in it.
                var a = 0
                while (next < inLine.size && inLine[next].at!! < from + r.text.length) {
                    val cut = (inLine[next].at!! - from).coerceIn(a, r.text.length)
                    if (cut > a) put(r.copy(text = r.text.substring(a, cut)))
                    a = cut; objects(from + cut)
                }
                if (a == 0) put(r) else if (a < r.text.length) put(r.copy(text = r.text.substring(a)))
                from += r.text.length
            }
            objects(Int.MAX_VALUE)
        }
        val align = when (p.align) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
        // A mark (a small square before a label) sits on the first line, before the text.
        val mark = p.mark
        val markW = if (mark != null) (mark.frac * width).coerceIn(2f, width / 4) else 0f
        val markGap = if (mark != null) 2f else 0f
        val from = place?.start ?: p.indent
        if (place != null) {   // the indents of the first line and of the others, from where the text can start
            val first = Math.round((number?.text ?: (place.left + place.first)) - from).coerceAtLeast(0); val rest = Math.round(place.left - from).coerceAtLeast(0)
            if (first != 0 || rest != 0) txt.setSpan(android.text.style.LeadingMarginSpan.Standard(first, rest), 0, txt.length, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        }
        txt.setSpan(lines, 0, txt.length, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        if (txt.contains('\t')) tabGaps(txt, place ?: plainPlace(), number?.text ?: place?.let { it.left + it.first } ?: 0f, tabEvery, if (place != null) width else width - p.indent - hang - markW - markGap) { a, b -> Layout.getDesiredWidth(txt, a, b, paint) }
            .forEach { g -> txt.setSpan(TabSpan(g.width, g.lead), g.at, g.at + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        fun part(of: CharSequence, start: Int, end: Int, w: Int) = StaticLayout.Builder.obtain(of, start, end, paint, w.coerceAtLeast(20)).setAlignment(align)
            .setIncludePad(false)
            .setTextDirection(when (place?.rtl) { true -> android.text.TextDirectionHeuristics.RTL; false -> android.text.TextDirectionHeuristics.LTR; else -> android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR })
            .setJustificationMode(if (p.align == 3) android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD else android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE).build()
        val room = (width - from - (place?.right ?: 0f) - hang - markW - markGap).toInt()
        var layout = part(txt, 0, txt.length, room); val off = if (place?.rtl == true) place.right else from + hang + markW + markGap
        val heights = lines.heights(layout).toMutableList(); var cap: LaidCap? = null
        if (drop != null && letters.any { !it.hidden && it.text.isNotBlank() } && heights.isNotEmpty()) {
            // They go from the top of the capitals in the first line to what the last of their lines stands on.
            val n = drop.lines.toInt().coerceIn(1, 20); val k = minOf(n, layout.lineCount)
            val first = runs.firstOrNull { !it.hidden && it.text.isNotEmpty() }; val own = letters.first { !it.hidden && it.text.isNotEmpty() }
            fun bold(r: Run?) = r?.b == true || look.bold && (r == null || r.off and Run.NOT_BOLD == 0)
            fun italic(r: Run?) = r?.i == true || look.italic && (r == null || r.off and Run.NOT_ITALIC == 0)
            fun capital(r: Run?) = TextPaint(Paint.ANTI_ALIAS_FLAG).run { textSize = 1000f; typeface = face(r?.font ?: look.font, bold(r), italic(r)); val b = android.graphics.Rect(); getTextBounds("H", 0, 1, b); b.height().coerceAtLeast(300) / 1000f }
            val deep = heights.last() * (n - k)   // a paragraph with fewer lines than that
            val base = layout.getLineBaseline(k - 1) + deep
            val high = base - layout.getLineBaseline(0) + capital(first) * size(first?.size?.takeIf { it > 0f } ?: look.sizePt)
            val sb = android.text.SpannableStringBuilder(); val sz = (high / capital(own)).coerceIn(1f, 1638f)
            appendRuns(sb, letters.map { it.copy(size = sz, va = 0) }, look.bold, look.italic, null, sz, paint.color, look.font, auto)
            val w = Layout.getDesiredWidth(sb, paint); val l = StaticLayout.Builder.obtain(sb, 0, sb.length, paint, kotlin.math.ceil(w).toInt() + 1).setIncludePad(false).build()
            val gap = drop.gap.coerceIn(0f, 1000f); val rtl = place?.rtl == true
            val old = txt.getSpans(0, txt.length, android.text.style.LeadingMarginSpan::class.java).toList()
            val start = old.sumOf { it.getLeadingMargin(true) }; val rest = old.sumOf { it.getLeadingMargin(false) }
            val side = if (drop.margin) 0f else w + gap
            if (side < room - start - 20f) {
                if (side > 0f) {
                    old.forEach(txt::removeSpan)
                    txt.setSpan(CapMargin(n, start + Math.round(side), rest), 0, txt.length, android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                    layout = part(txt, 0, txt.length, room)
                    heights.clear(); heights.addAll(lines.heights(layout))
                }
                val more = heights.last() * (n - layout.lineCount).coerceAtLeast(0); heights[heights.lastIndex] += more
                val x = if (drop.margin) -w - gap else start.toFloat()
                cap = LaidCap(l, if (rtl) off + room - x - w else off + x, start + Math.round(side) - rest.toFloat(), n, layout.getLineBaseline(minOf(n, layout.lineCount) - 1) + more, heights.take(n).sum())
            }
        }
        return Laid(look, paint, layout, before, after, label, hang, mark, markW, off, strikes,
            heights, place, labelPaint,
            if (number == null) p.indent else if (place?.rtl == true) width - number.number - labelPaint.measureText(label) else number.number, ::part, lines::heights, cap)
    }
}
