package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import androidx.core.graphics.withSave
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The text of a shape, laid out. The slide and the text editor on the slide use the same spans and the same measures, so the
 * words do not move when a text opens for typing.
 */
class LaidText(
    val layout: StaticLayout, val paint: TextPaint,
    /** Where the text stands in the box (already turned with the text, see [boxW]). */
    val left: Float, val top: Float, val width: Int,
    /** The box of the text: that of the shape, on its side for text that is turned by a quarter. */
    val boxW: Float, val boxH: Float, val turn: Float,
    /** Pixels for a point of text, after the shrinking of a text that does not fit. */
    val k: Float,
    val justify: Boolean = false,
)

object SlideText {
    /** A measure from a file as whole pixels: NaN and huge values read as 0 or the cap, never throw. */
    private fun Float.finiteInt(): Int = if (isFinite()) coerceIn(-100000f, 100000f).roundToInt() else 0

    /** Text as high as this share of a line; the rest is over it. */
    private const val EVEN_LINE = 1.2f
    /** A file with no measures: single spacing is a little tighter than the font says. */
    private const val SINGLE = 0.95f

    /** The Android family closest to a font named in a file: serif and monospace faces map to those, the rest to sans. */
    internal fun familyOf(font: String?): Typeface {
        val f = font?.lowercase() ?: return Typeface.SANS_SERIF
        return when {
            listOf("times", "georgia", "garamond", "cambria", "serif", "book antiqua", "palatino", "baskerville").any { it in f } && "sans" !in f -> Typeface.SERIF
            listOf("courier", "mono", "consolas", "menlo").any { it in f } -> Typeface.MONOSPACE
            else -> Typeface.SANS_SERIF
        }
    }

    internal fun face(font: String?, bold: Boolean, italic: Boolean): Typeface = DocFonts.typeface(font, bold, italic)
        ?: Typeface.create(familyOf(font), when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL })

    /** How wide the letters stand: as with the font of the file, also where the device shows another one in its place. */
    internal val fits = FontFits(::face)

    /** The look of a part of a line. Marks the spans of this app: the editor takes away only these. */
    internal interface Mine

    internal class Look(private val size: Float, private val face: Typeface, private val color: Int, private val underline: Boolean, private val strike: Boolean,
                        private val letter: Float, private val rise: Float, private val back: Int?, private val wide: Float) : MetricAffectingSpan(), Mine {
        private fun put(p: TextPaint) {
            p.typeface = face; p.letterSpacing = letter / wide; p.textScaleX = wide
            // A raised or lowered part is smaller, as in PowerPoint.
            p.textSize = if (rise != 0f) size * 2f / 3f else size
            if (rise != 0f) p.baselineShift -= (size * rise).let { if (it.isFinite()) it.coerceIn(-10000f, 10000f).roundToInt() else 0 }
        }
        override fun updateMeasureState(p: TextPaint) = put(p)
        override fun updateDrawState(p: TextPaint) {
            put(p); p.color = color; p.isStrikeThruText = strike; back?.let { p.bgColor = it }
            if (underline) p.isUnderlineText = true
        }
    }

    /** The height of the lines from [from] to [to], one text line of the file; the gaps are over its first and under its last row. */
    internal class Height(private val from: Int, private val to: Int, private val before: Int, private val after: Int, private val fixed: Float, private val even: Boolean,
                          private val times: Float, private val sizes: List<Pair<Int, Float>>,
                          /** How much of a line is over its baseline, from the font. Android's own measures of a row are not always the same for a slide and a text field. */
                          private val rise: Float) : LineHeightSpan, Mine {
        override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
            val own = (fm.descent - fm.ascent).coerceAtLeast(1)
            // The largest letters of this row say how high it is.
            var size = 0f; var at = from
            for ((e, s) in sizes) { if (at < end && e > start) size = maxOf(size, s); at = e }
            if (size == 0f) size = sizes.lastOrNull()?.second ?: 0f
            val want = when { fixed > 0f -> fixed; even -> size * EVEN_LINE * times; else -> own * SINGLE * times }
            val up = if (fixed > 0f || even) want * rise else want * -fm.ascent / own
            fm.ascent = -(if (up.isFinite()) up.coerceIn(0f, 100000f).roundToInt() else 0); fm.descent = (if (want.isFinite()) want.coerceIn(0f, 100000f).roundToInt() else 0) + fm.ascent
            if (start <= from) fm.ascent -= before
            if (end >= to) fm.descent += after
            fm.top = fm.ascent; fm.bottom = fm.descent
        }
    }

    /** The space before a line, and its bullet or number. [first]: where the words of the first row start, [mark]: where the mark does. */
    internal class Margin(private val first: Int, private val rest: Int, private val mark: Int, private val sign: String?, private val paint: TextPaint?) : LeadingMarginSpan, Mine {
        override fun getLeadingMargin(first: Boolean) = if (first) this.first else rest
        override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout) {
            if (!first || sign == null || paint == null) return
            val row = layout.getLineForOffset(start)
            // The mark keeps its distance to the words, also when these are in the middle.
            val gap = (this.first - mark).toFloat()
            val words = layout.getPrimaryHorizontal(layout.getLineStart(row))
            val at = if (dir >= 0) words - gap else words + gap - paint.measureText(sign)
            c.drawText(sign, at, baseline.toFloat(), paint)
        }
    }

    internal class Side(a: Layout.Alignment) : AlignmentSpan.Standard(a), Mine

    /** The words as they are drawn: capitals and small capitals are made here, because Android has no look for them. */
    private fun shown(words: String, runs: List<SRun>): String {
        if (runs.none { it.caps != 0 }) return words
        val b = StringBuilder(words); var from = 0
        for (r in runs) {
            val e = r.end.coerceIn(from, words.length)
            if (r.caps != 0) { val up = words.substring(from, e).uppercase(java.util.Locale.ROOT); if (up.length == e - from) b.replace(from, e, up) }
            from = e
        }
        return b.toString()
    }

    /** The words of a shape as one text; [forEdit]: exactly as they are in the file. */
    fun words(lines: List<SLine>, forEdit: Boolean): String = lines.joinToString("\n") { if (forEdit) it.words else shown(it.words, it.runs) }

    /**
     * Gives [t], which holds the [words] of [lines], the look of these lines. [k] is pixels for a point. Looks that this gave
     * before are taken off, and everything else in [t] (the marks of the keyboard, the selection) stays. The lines of [hide]
     * keep their room but are not seen (paragraphs that come in later in a show).
     */
    fun look(t: Spannable, sh: SShape, lines: List<SLine>, k: Float, dark: Boolean, pale: Boolean = false, hide: (SLine) -> Boolean = { false }) {
        t.getSpans(0, t.length, Mine::class.java).forEach { t.removeSpan(it) }
        fun inkOf(c: Int?): Int { val full = c ?: if (dark) Color.WHITE else 0xFF111111.toInt(); return if (pale) Color.argb(0x99, Color.red(full), Color.green(full), Color.blue(full)) else full }
        var at = 0
        lines.forEachIndexed { i, ln ->
            val hidden = hide(ln); fun ink(c: Int?) = if (hidden) Color.TRANSPARENT else inkOf(c)
            val words = ln.words; val end = (at + words.length).coerceAtMost(t.length)
            val stop = (end + 1).coerceAtMost(t.length)   // with the line end: it has the height of its line too
            val runs = ln.runs.ifEmpty { listOf(SRun(words.length, ln.sizePt, ln.bold, ln.italic, ln.underline, ln.color, ln.font)) }
            val sizes = ArrayList<Pair<Int, Float>>()
            var from = at
            runs.forEachIndexed { ri, r ->
                val last = ri == runs.lastIndex
                val e = if (last) stop else (at + r.end).coerceIn(from, end)
                val size = (r.sizePt * k).coerceAtLeast(2f)
                fun put(a: Int, b: Int, s: Float) { if (a < b) t.setSpan(Look(s, face(r.font, r.bold, r.italic), ink(r.color), r.underline, r.strike,
                    if (r.sizePt > 0f) r.letterPt / r.sizePt else 0f, r.rise / 100f, r.back.takeIf { !hidden }, fits.of(r.font, r.bold, r.italic).wide), a, b, Spanned.SPAN_EXCLUSIVE_INCLUSIVE) }
                if (r.caps == 1 && t.length >= e && !sameCase(t, words, from, at)) {
                    // Small capitals: the letters that were small are capitals of 80 %.
                    var a = from
                    while (a < e) { val small = words.getOrNull(a - at)?.isLowerCase() == true; var b = a + 1; while (b < e && (words.getOrNull(b - at)?.isLowerCase() == true) == small) b++
                        put(a, b, if (small) size * 0.8f else size); a = b }
                } else put(from, e, size)
                sizes += e to size
                from = e
            }
            val para = ln.para
            val size = (runs.first().sizePt * k).coerceAtLeast(2f)
            // The gap under a line: its own space after, and the space before of the next one. A file with no measures has a fixed gap.
            val next = lines.getOrNull(i + 1)
            val after = when {
                next == null -> 0f
                ln.spaceAfter < 0f && next.spaceBefore < 0f && para == null -> size * 0.3f
                else -> (ln.spaceAfter.coerceAtLeast(0f) + next.spaceBefore.coerceAtLeast(0f)) * k
            }
            // The bullet or number, and where the words start.
            val sign = if (ln.numbered) ln.prefix.trim() else if (ln.bullet) ln.bulletChar else null
            val markPaint = sign?.let {
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    val s = para?.markSize ?: 0f
                    textSize = when { s > 0f -> size * s; s < 0f -> -s * k; else -> size }
                    typeface = face(runs.first().font, runs.first().bold, runs.first().italic); color = ink(para?.markColor ?: runs.first().color)
                }
            }
            val mark = if (para != null) ((para.margin + para.indent) * k).coerceAtLeast(0f) else ln.level * 27f * k
            val rest = if (para != null) para.margin * k else mark + if (sign != null) size * 1.1f else 0f
            val first = if (sign == null) mark else maxOf(if (rest > mark) rest else 0f, mark + markPaint!!.measureText(sign) + size * 0.2f)
            val fonts = TextPaint().apply { textSize = 100f; typeface = face(runs.first().font, runs.first().bold, runs.first().italic) }.fontMetrics
            val rise = -fonts.ascent / (fonts.descent - fonts.ascent).coerceAtLeast(1f)
            // Android starts a paragraph at each line end, also at a line break inside a line of the file.
            var a = at
            while (true) {
                val nl = t.indexOf('\n', a).let { if (it < 0 || it > end) t.length else it }
                val b = (minOf(nl, end) + 1).coerceAtMost(t.length)
                val begins = a == at; val ends = nl >= end
                if (a < b || (a == b && a == t.length)) {
                    val flags = if (a == b) Spanned.SPAN_INCLUSIVE_INCLUSIVE else Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    t.setSpan(Height(a, b, 0, if (ends && after.isFinite()) after.coerceIn(-10000f, 10000f).roundToInt() else 0, (para?.linePt ?: 0f) * k, para?.even == true, ln.spacing, sizes, rise), a, b, flags)
                    val f = if (begins) first else rest
                    if (f > 0f || rest > 0f || sign != null) t.setSpan(Margin(f.finiteInt(), rest.finiteInt(), mark.finiteInt(), sign.takeIf { begins }, markPaint), a, b, flags)
                    // Left and right are those of the paper; Android counts from the side where the words of a paragraph start.
                    val rtl = TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(t, a, minOf(nl, end) - a)
                    val side = when (if (ln.align >= 0) ln.align else if (sh.center) 1 else if (para?.rtl == true || rtl) 2 else 0) {
                        1 -> Layout.Alignment.ALIGN_CENTER
                        2 -> if (rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                        else -> if (rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    }
                    t.setSpan(Side(side), a, b, flags)
                }
                if (ends || b <= a) break
                a = b
            }
            at = stop
        }
    }

    /** The text holds the words as they are in the file, so no letter was made a capital. */
    private fun sameCase(t: CharSequence, words: String, from: Int, at: Int): Boolean = (from - at until words.length).all { t.getOrNull(at + it) == words[it] }

    /**
     * Lays out the text of [sh] in a box of [bw] x [bh] pixels, [k] pixels for a point. Text that the file wants to shrink
     * shrinks until it fits, as in PowerPoint; other text keeps its size and runs over the box.
     */
    fun lay(sh: SShape, bw: Float, bh: Float, k: Float, dark: Boolean, lines: List<SLine> = sh.lines, forEdit: Boolean = false, pale: Boolean = false, hide: (SLine) -> Boolean = { false }): LaidText? {
        if (lines.isEmpty() || bw <= 0f || bh <= 0f) return null
        val turn = ((sh.textTurn % 360f) + 360f) % 360f
        val side = abs(turn - 90f) < 45f || abs(turn - 270f) < 45f
        val w = if (side) bh else bw; val h = if (side) bw else bh
        val (insL, insT, insR, insB) = space(sh, w, h, k)
        val inner = (w - insL - insR).toInt().coerceAtLeast(8)
        val shrink = sh.textFit == -1 || sh.textFit == 1
        val text = SpannableStringBuilder(words(lines, forEdit))
        val justify = lines.all { it.para?.justify == true }
        var scale = 1f
        lateinit var layout: StaticLayout; lateinit var paint: TextPaint; var width = inner
        for (attempt in 0 until 10) {
            val kk = k * scale
            look(text, sh, lines, kk, dark, pale, hide)
            // An empty last line has no letter that could give it a height: the paint does.
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (lines.last().sizePt * kk).coerceAtLeast(2f); typeface = face(lines.last().font, lines.last().bold, lines.last().italic) }
            // wrap="none": each line of the file on one row, as wide as it needs; it stays placed by its alignment in the box.
            width = if (sh.wrap) inner else maxOf(inner, ceil(Layout.getDesiredWidth(text, paint)).toInt() + 1)
            layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setIncludePad(false).setLineSpacing(0f, 1f)
                .setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE).setUseLineSpacingFromFallbacks(true)
                .setJustificationMode(if (justify) LineBreaker.JUSTIFICATION_MODE_INTER_WORD else LineBreaker.JUSTIFICATION_MODE_NONE).build()
            if (!shrink || layout.height <= h - insT - insB) break
            scale *= 0.9f
        }
        val total = layout.height.toFloat()
        var left = insL
        val first = lines.first(); val align = if (first.align >= 0) first.align else if (sh.center) 1 else 0
        if (width > inner) left -= when (align) { 1 -> (width - inner) / 2f; 2 -> (width - inner).toFloat(); else -> 0f }
        else if (sh.blockCenter && align == 0) left += (inner - (0 until layout.lineCount).maxOf { layout.getLineMax(it) }).coerceAtLeast(0f) / 2f
        val anchor = if (sh.anchor >= 0) sh.anchor else if (sh.center) 1 else 0
        return LaidText(layout, paint, left, topOf(anchor, total, h, insT, insB), width, w, h, turn, k * scale, justify)
    }

    /**
     * The space around the text in its box of [w] x [h] pixels (already turned with the text): left, top, right, bottom. Some
     * shapes hold their text in a smaller place, as the inside of a circle, and the file's insets go around it (PowerPoint's
     * defaults when it gives none).
     */
    private fun space(sh: SShape, w: Float, h: Float, k: Float): FloatArray {
        val turn = ((sh.textTurn % 360f) + 360f) % 360f
        val down = abs(turn - 90f) < 45f; val up = abs(turn - 270f) < 45f
        val sw = if (down || up) h else w; val shh = if (down || up) w else h
        val ins = sh.insets.takeIf { it.size == 4 } ?: listOf(7.2f, 3.6f, 7.2f, 3.6f)
        val own = sh.textBox.takeIf { it.size == 4 }?.let { RectF(it[0] * sw, it[1] * shh, (it[0] + it[2]) * sw, (it[1] + it[3]) * shh) }
            ?: if (sh.geom == "rect") null else Outlines.get(sh.geom, sw, shh, sh.adj)?.text
        val r = own ?: RectF(0f, 0f, sw, shh)
        val l = r.left + ins[0] * k; val t = r.top + ins[1] * k; val e = sw - r.right + ins[2] * k; val b = shh - r.bottom + ins[3] * k
        // The insets belong to the sides of the shape: the top of text that runs down is at the right.
        return if (down) floatArrayOf(t, e, b, l) else if (up) floatArrayOf(b, l, t, e) else floatArrayOf(l, t, e, b)
    }

    /** How far the text of [sh] is turned in its shape: 0, 90 or 270 degrees, or as the shape says. */
    fun turn(sh: SShape): Float = ((sh.textTurn % 360f) + 360f) % 360f
    /** The place for the text of [sh] in a box of [bw] x [bh] pixels, from the middle of the box, already turned with the text. */
    fun room(sh: SShape, bw: Float, bh: Float, k: Float): RectF {
        val side = turn(sh).let { abs(it - 90f) < 45f || abs(it - 270f) < 45f }
        val w = if (side) bh else bw; val h = if (side) bw else bh; val ins = space(sh, w, h, k)
        return RectF(-w / 2 + ins[0], -h / 2 + ins[1], w / 2 - ins[2], h / 2 - ins[3])
    }

    /** Where a text of this height starts in its box. */
    private fun topOf(anchor: Int, total: Float, h: Float, insT: Float, insB: Float) = when (anchor) { 1 -> insT + (h - insT - insB - total) / 2f; 2 -> h - insB - total; else -> insT }

    /** [topOf] for the editor, which knows how high its text is now. */
    fun top(sh: SShape, total: Float, w: Float, h: Float, k: Float): Float {
        val ins = space(sh, w, h, k)
        return topOf(if (sh.anchor >= 0) sh.anchor else if (sh.center) 1 else 0, total, h, ins[1], ins[3])
    }

    /** The letters of the paragraph [at] in the text of [lines]: from the first one to the place after the last one. */
    fun rangeOf(lines: List<SLine>, at: Int): IntRange? {
        var from = 0; var first = -1; var end = 0
        for (ln in lines) { if (ln.at == at) { if (first < 0) first = from; end = from + ln.words.length }; from += ln.words.length + 1 }
        return if (first < 0) null else first..end
    }

    /** Where the lines of the paragraph [at] ([SLine.at]) stand, for a text in the box at [l], [t]; null: there is none. */
    fun boxOf(laid: LaidText, lines: List<SLine>, at: Int, l: Float, t: Float, bw: Float, bh: Float): RectF? {
        var from = 0; var box: RectF? = null; val lay = laid.layout
        for (ln in lines) {
            val end = from + ln.words.length
            if (ln.at == at) for (row in lay.getLineForOffset(from)..lay.getLineForOffset(end)) {
                val r = RectF(lay.getLineLeft(row), lay.getLineTop(row).toFloat(), lay.getLineRight(row), lay.getLineBottom(row).toFloat())
                box?.union(r) ?: run { box = r }
            }
            from = end + 1
        }
        return box?.apply {
            offset(-laid.boxW / 2 + laid.left, -laid.boxH / 2 + laid.top)
            Matrix().also { it.setRotate(laid.turn) }.mapRect(this)
            offset(l + bw / 2, t + bh / 2)
        }
    }

    /** Draws a text in the box at [l], [t]. */
    fun draw(c: Canvas, laid: LaidText, l: Float, t: Float, bw: Float, bh: Float) {
        c.withSave {
            place(c, laid, l, t, bw, bh)
            laid.layout.draw(c)
        }
    }

    /** The letters [from] to [to] of the text of [sh] (as [words] counts them), as they stand on a slide of [w] x [h] pixels, [k] pixels for a point. */
    fun placeOf(sh: SShape, from: Int, to: Int, w: Float, h: Float, k: Float): Path? {
        val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
        val laid = lay(sh, bw, bh, k, false) ?: return null
        val n = laid.layout.text.length; if (from >= to || to > n) return null
        val p = Path(); laid.layout.getSelectionPath(from, to, p)
        val m = Matrix()
        if (sh.rotation != 0f) m.preRotate(sh.rotation, l + bw / 2, t + bh / 2)
        m.preTranslate(l + bw / 2, t + bh / 2); if (laid.turn != 0f) m.preRotate(laid.turn); m.preTranslate(-laid.boxW / 2 + laid.left, -laid.boxH / 2 + laid.top)
        p.transform(m)
        return p
    }

    /** The link of the words of [sh] at ([x], [y]) on a slide of [w] x [h] pixels, [k] pixels for a point; null: there is none. */
    fun linkAt(sh: SShape, x: Float, y: Float, w: Float, h: Float, k: Float): String? {
        if (sh.lines.none { l -> l.runs.any { it.link != null } }) return null
        val lines = sh.lines; var from = 0
        val spot = Path().apply { addRect(x - 1f, y - 1f, x + 1f, y + 1f, Path.Direction.CW) }
        for (ln in lines) {
            var at = from
            for (r in ln.runs) {
                val end = from + r.end.coerceIn(0, ln.words.length)
                if (r.link != null && at < end) placeOf(sh, at, end, w, h, k)?.let { p -> if (Path().apply { op(p, spot, Path.Op.INTERSECT) }.isEmpty.not()) return r.link }
                at = maxOf(at, end)
            }
            from += ln.words.length + 1
        }
        return null
    }

    /** Moves the paper to where the layout of a text in the box at [l], [t] starts. */
    internal fun place(c: Canvas, laid: LaidText, l: Float, t: Float, bw: Float, bh: Float) {
        c.translate(l + bw / 2, t + bh / 2)
        if (laid.turn != 0f) c.rotate(laid.turn)
        c.translate(-laid.boxW / 2 + laid.left, -laid.boxH / 2 + laid.top)
    }
}
