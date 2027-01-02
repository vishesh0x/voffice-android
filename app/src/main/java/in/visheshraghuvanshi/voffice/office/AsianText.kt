package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.MetricAffectingSpan
import documents.core.DocAsianAlign
import documents.core.DocAsianLook

// Looks of Japanese and Chinese text: small letters over it that say how it is read, two lines in one, letters in two lines, a sign
// around a letter, and text that fits a width. The core says what the file has; here it is drawn.

/** The small letters over a text whose letters are [base] high: their size, and how far over the line of the text they stand. */
internal class SmallLetters(look: DocAsianLook.Ruby, base: Float) {
    val size = if (look.size > 0f) look.size else base / 2
    val below = look.below
    val raise = if (below) -(base * 0.12f + size * 0.9f) else if (look.raise > 0f) look.raise else base * 0.88f + size * 0.12f
    /** What the line needs over and under the line of the text. */
    val up = if (below) 0f else raise + size * 0.88f
    val down = if (below) size * 0.12f - raise else 0f
}

/** Draws [text] from [x] over [width], with the room that is left between its letters, and half of it at the ends ([ends]). */
internal fun spread(c: Canvas, text: String, x: Float, y: Float, width: Float, p: Paint, ends: Boolean) {
    val n = text.codePointCount(0, text.length); if (n == 0) return
    val gap = (width - p.measureText(text)) / (if (ends) n else maxOf(1, n - 1))
    var at = x + if (ends || n == 1) gap / 2 else 0f; var i = 0
    while (i < text.length) {
        val e = i + Character.charCount(text.codePointAt(i)); val part = text.substring(i, e)
        c.drawText(part, at, y, p); at += p.measureText(part) + gap; i = e
    }
}

/** [text] in [width] from [x], as the small letters and the text under them stand. */
internal fun place(c: Canvas, text: String, x: Float, y: Float, width: Float, p: Paint, align: DocAsianAlign) {
    val free = width - p.measureText(text)
    when (align) {
        DocAsianAlign.SPREAD -> if (free > 0f) spread(c, text, x, y, width, p, ends = true) else c.drawText(text, x + free / 2, y, p)
        DocAsianAlign.CENTER -> c.drawText(text, x + free / 2, y, p)
        DocAsianAlign.LEFT -> c.drawText(text, x, y, p)
        DocAsianAlign.RIGHT -> c.drawText(text, x + free, y, p)
    }
}

/** A text with such a look, which stands in its line as one letter. */
internal class AsianSpan(private val look: DocAsianLook) : android.text.style.ReplacementSpan() {
    private fun small(p: Paint) = TextPaint(p).apply { textSize = p.textSize / 2 }
    /** The two lines of a text in two lines: as wide as each other, the first one not shorter. */
    private fun halves(t: String, p: Paint): Pair<String, String> {
        if (look is DocAsianLook.Stacked) return t.offsetByCodePoints(0, minOf(look.first.toInt(), t.codePointCount(0, t.length))).let { t.substring(0, it) to t.substring(it) }
        var k = 0
        while (k < t.length && p.measureText(t, 0, k) < p.measureText(t, k, t.length)) k += Character.charCount(t.codePointAt(k))
        return t.substring(0, k).trim() to t.substring(k).trim()
    }
    fun wide(t: String, p: Paint): Float = when (look) {
        is DocAsianLook.Ruby -> maxOf(p.measureText(t), TextPaint(p).apply { textSize = SmallLetters(look, p.textSize).size }.measureText(look.text))
        is DocAsianLook.TwoLines, is DocAsianLook.Stacked -> { val s = small(p); val (a, b) = halves(t, s); maxOf(s.measureText(a), s.measureText(b)) + if (look is DocAsianLook.TwoLines) p.measureText(look.open) + p.measureText(look.close) else 0f }
        is DocAsianLook.Around -> p.measureText(t.substring(0, t.offsetByCodePoints(0, minOf(look.sign.toInt(), t.codePointCount(0, t.length)))))
        is DocAsianLook.Fit -> look.width
    }

    override fun getSize(p: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        if (fm != null) { p.getFontMetricsInt(fm); if (look is DocAsianLook.Ruby) SmallLetters(look, p.textSize).let { fm.ascent = minOf(fm.ascent, -Math.ceil(it.up.toDouble()).toInt()); fm.descent = maxOf(fm.descent, Math.ceil(it.down.toDouble()).toInt()); fm.top = minOf(fm.top, fm.ascent); fm.bottom = maxOf(fm.bottom, fm.descent) } }
        return Math.round(wide(text.substring(start, end), p))
    }

    override fun draw(c: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        // Android gives the size and the font of the text here, but not its colour and its lines.
        val p = TextPaint(paint); (text as? Spanned)?.getSpans(start, end, CharacterStyle::class.java)?.forEach { if (it !is MetricAffectingSpan) it.updateDrawState(p) }
        val t = text.substring(start, end); val w = wide(t, p); val base = y.toFloat(); val s = p.textSize
        if (p.bgColor != 0) c.drawRect(x, top.toFloat(), x + w, bottom.toFloat(), Paint().apply { color = p.bgColor })
        when (look) {
            is DocAsianLook.Ruby -> {
                val k = SmallLetters(look, s); val over = TextPaint(p).apply { textSize = k.size; isUnderlineText = false; isStrikeThruText = false }
                place(c, t, x, base, w, p, look.align); place(c, look.text, x, base - k.raise, w, over, look.align)
            }
            is DocAsianLook.TwoLines, is DocAsianLook.Stacked -> {
                val h = small(p); val (a, b) = halves(t, h); var from = x; var room = w
                if (look is DocAsianLook.TwoLines) {
                    c.drawText(look.open, x, base, p); c.drawText(look.close, x + w - p.measureText(look.close), base, p)
                    from += p.measureText(look.open); room -= p.measureText(look.open) + p.measureText(look.close)
                }
                val align = if (look is DocAsianLook.Stacked) DocAsianAlign.CENTER else DocAsianAlign.LEFT
                place(c, a, from, base - s * 0.44f, room, h, align); place(c, b, from, base + s * 0.06f, room, h, align)
            }
            is DocAsianLook.Around -> {
                val cut = t.offsetByCodePoints(0, minOf(look.sign.toInt(), t.codePointCount(0, t.length))); c.drawText(t, 0, cut, x, base, p)
                val inner = t.substring(cut); val q = TextPaint(p).apply { textSize = s * 0.6f }
                q.measureText(inner).let { if (it > w * 0.62f) q.textScaleX *= w * 0.62f / it }
                c.drawText(inner, x + (w - q.measureText(inner)) / 2, base - s * 0.38f + q.textSize * 0.36f, q)
            }
            is DocAsianLook.Fit -> { val free = w - p.measureText(t); if (free < 0f) { p.textScaleX *= w / (w - free); c.drawText(t, x, base, p) } else spread(c, t, x, base, w, p, ends = false) }
        }
    }
}

/** The runs with those of one look as one run: they stand in the line together, with the format of the first one. */
internal fun List<Run>.together(): List<Run> = if (none { it.asian != null }) this else ArrayList<Run>(size).also { out ->
    for (r in this) { if (r.hidden) { out += r; continue }; val last = out.lastOrNull(); if (r.asian != null && last?.asian == r.asian) out[out.size - 1] = last!!.copy(text = last.text + r.text) else out += r }
}
