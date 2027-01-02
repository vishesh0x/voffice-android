package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.TextPaint
import documents.core.docFontFacts
import documents.core.docFontSample

// The lines of a paragraph in print are as high and as wide as with the font that the file names, also on a device without it.
// Lengths are in points.

/** The height of a font over and under the line of the text, as parts of its size, and how much wider than its letters they stand. */
internal class FontFit(val ascent: Float, val descent: Float, val wide: Float)

/** What the core knows of the fonts of a document, for the typefaces that the device has in their place. */
internal class FontFits(private val face: (String?, Boolean, Boolean) -> Typeface) {
    private val fits = java.util.concurrent.ConcurrentHashMap<List<Any?>, FontFit>()

    fun of(font: String?, bold: Boolean, italic: Boolean): FontFit = fits.getOrPut(listOf(font, bold, italic, font != null && DocFonts.has(font))) {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 1000f; typeface = face(font, bold, italic) }
        // A font that the file carries is the font itself.
        val f = font?.takeIf { !DocFonts.has(it) }?.let(::docFontFacts)
        if (f == null) return@getOrPut p.fontMetrics.let { FontFit(-it.ascent / 1000f, it.descent / 1000f, 1f) }
        val own = p.measureText(SAMPLE) / 1000f / SAMPLE.length
        FontFit(f.ascent, f.descent, (f.widths[(if (bold) 1 else 0) + if (italic) 2 else 0] / own).coerceIn(0.7f, 1.3f))
    }

    private companion object { val SAMPLE = docFontSample() }
}

/** An object in a line of text: a picture, a chart or a shape that stands on the line as a letter does. */
internal class SceneSpan(private val d: DocScene, private val k: Float, private val maker: ParaMaker) : android.text.style.ReplacementSpan() {
    override fun getSize(p: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = Math.round(d.w * k)
    override fun draw(c: android.graphics.Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
        val paper = maker.m.looks.page.color
        c.save(); c.translate(x, y - d.h * k); d.draw(c, k, if (paper != 0) paper else 0xFFFFFFFF.toInt(), maker); c.restore()
    }
}

/** The size of a part of the text, which need not be a whole number. */
internal class SizeSpan(private val size: Float) : android.text.style.MetricAffectingSpan() {
    override fun updateMeasureState(p: TextPaint) { p.textSize = size }
    override fun updateDrawState(p: TextPaint) { p.textSize = size }
}

/**
 * The height of each line of a paragraph: that of the highest font in it, [times] as high. [line] points high ([kind] 1: exactly, 2: at
 * least), where the paragraph says so. With a [grid] a line is as high as one or more lines of it, and its letters stand in the middle. Android counts in whole points, so each line ends at the whole point that is nearest to its end.
 */
internal class FontLines(private val kind: Int, private val line: Float, private val times: Float, private val grid: Float = 0f) : android.text.style.LineHeightSpan {
    private class Piece(val start: Int, val end: Int, val up: Float, val down: Float)
    private val pieces = ArrayList<Piece>()
    private var sum = 0f

    /** An object in the line, which stands on it. */
    fun add(at: Int, high: Float) { pieces += Piece(at, at + 1, high, 0f) }
    /** Small letters over or under the text, which the line has room for. */
    fun add(start: Int, end: Int, k: SmallLetters) { pieces += Piece(start, end, k.up, k.down) }
    fun add(start: Int, end: Int, size: Float, fit: FontFit) { pieces += Piece(start, end, fit.ascent * size, fit.descent * size) }

    /** How far the line from [start] to [end] goes up and down. [fm]: what Android found, which counts for letters of other fonts. */
    private fun room(text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Pair<Float, Float> {
        var up = 0f; var down = 0f
        for (p in pieces) if (p.start < end && p.end > start) { up = maxOf(up, p.up); down = maxOf(down, p.down) }
        if (up == 0f || (start until end).any { text[it].code.let { c -> c >= 0x0590 && c !in 0x1E00..0x27BF && c != 0xFEFF && c != 0xFFFC } }) if (fm != null) { up = maxOf(up, -fm.ascent.toFloat()); down = maxOf(down, fm.descent.toFloat()) }
        if (grid > 0f && kind != 1 && up + down > 0f) {
            val cells = kotlin.math.ceil((up + down) / grid - 0.01f).coerceAtLeast(1f) * grid
            val whole = if (kind == 2) maxOf(cells, line) else cells
            up += (whole - up - down) / 2
            return up to whole * times.coerceAtLeast(1f) - up
        }
        val h = (up + down) * times
        return when {
            kind == 0 || kind == 2 && h >= line -> up to h - up
            // A line that is too low for its letters cuts them at the top, and keeps most of the part under the line.
            else -> minOf(down, line * 0.3f).let { line - it to it }
        }
    }

    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, v: Int, fm: Paint.FontMetricsInt) {
        if (v <= 0) sum = 0f
        val (up, down) = room(text, start, end, fm)
        seen[start to end] = up + down
        sum += up + down
        fm.ascent = -Math.round(up); fm.descent = (Math.round(sum) - v + fm.ascent).coerceAtLeast(0)
        fm.top = fm.ascent; fm.bottom = fm.descent
    }

    private val seen = HashMap<Pair<Int, Int>, Float>()
    /** The heights of the lines of [l], which has this span. */
    fun heights(l: Layout): List<Float> = List(l.lineCount) { k -> seen[l.getLineStart(k) to l.getLineEnd(k)] ?: (l.getLineBottom(k) - l.getLineTop(k)).toFloat() }
}
