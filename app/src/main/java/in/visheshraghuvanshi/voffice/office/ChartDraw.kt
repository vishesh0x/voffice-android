package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Paint
import documents.core.ChartFont

/** Draws the charts of slides and documents. The core says where each line, area and word stands; the letters are those of Android. */
object ChartDraw : documents.core.ChartLetters {
    private fun paint(f: ChartFont) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textSize = f.size; typeface = MetaDraw.face(f.name, f.bold, f.italic) }

    override fun widths(texts: List<String>, font: ChartFont): List<Float> = paint(font).let { p -> texts.map { p.measureText(it) } }

    override fun height(font: ChartFont): Float = paint(font).let { it.descent() - it.ascent() }

    /** The chart in a box of [w] x [h] pixels at ([l], [t]), with [k] pixels to a point. [ink]: the colour of text and lines without their own. */
    fun draw(c: Canvas, chart: SChart, l: Float, t: Float, w: Float, h: Float, k: Float, ink: Int) {
        if (!(k > 0f)) return
        val size = w / k to h / k
        val art = chart.drawn?.takeIf { it.first == size && it.second == ink }?.third ?: chart.art.play(size.first, size.second, ink, this).also { chart.drawn = Triple(size, ink, it) }
        c.save(); c.translate(l, t); c.scale(k, k); MetaDraw.draw(c, art); c.restore()
    }
}
