package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation

/** Draws the charts and shapes that are over the cells of a sheet. */
object SheetOverDraw {
    private const val FRAME = 0xFFC9C3B6.toInt(); private const val INK = 0xFF595959.toInt()

    /** [o] in the box [r], with [k] pixels to a point. [kept]: what a chart says that stays in the file as it is, because Voffice does not draw its kind. */
    fun draw(c: Canvas, o: SheetOver, r: RectF, k: Float, kept: String = "") {
        if (!(r.width() >= 1f && r.height() >= 1f && k > 0f)) return
        val chart = o.chart
        when {
            chart != null -> ChartDraw.draw(c, chart, r.left, r.top, r.width(), r.height(), k, INK)
            o.kind == SheetOver.CHART -> words(c, listOf(o.words, kept).filter { it.isNotEmpty() }.joinToString("\n"), r, k, 0xFFFFFFFF.toInt())
            o.shapes.isNotEmpty() -> c.withTranslation(r.left, r.top) { Pptx.draw(c, SlideM(o.shapes, layer = true), r.width(), r.height(), r.width() / k) }
            else -> words(c, o.words, r, k, 0xFFF3F1EC.toInt())
        }
    }

    /** A box with words in the middle: a button, or a chart that is not drawn. */
    private fun words(c: Canvas, t: String, r: RectF, k: Float, back: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = back; c.drawRect(r, p)
        p.color = FRAME; p.style = Paint.Style.STROKE; p.strokeWidth = 0.75f * k; c.drawRect(r, p)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 10f * k; typeface = MetaDraw.face("Calibri", false, false) }
        val lay = StaticLayout.Builder.obtain(t, 0, t.length, tp, (r.width() - 8f * k).toInt().coerceAtLeast(1)).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        c.save(); c.clipRect(r); c.translate(r.left + 4f * k, r.top + ((r.height() - lay.height) / 2).coerceAtLeast(k)); lay.draw(c); c.restore()
    }
}
