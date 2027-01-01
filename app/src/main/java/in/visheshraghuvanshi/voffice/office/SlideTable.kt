package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import kotlin.math.abs

/**
 * A table of a slide, drawn as its file says it: the widths of the columns, the fill, the lines and the text of each cell. A cell
 * is laid out as a text box of its own ([cell]), so its words are in the same place when it opens for typing.
 */
object SlideTable {
    /** The heights of the rows in points for one size of the slide. Measured once for a table: a slide is drawn many times. */
    private class Sized(val k: Float, val heights: List<Float>)
    private val known = java.util.WeakHashMap<SGrid, Sized>()

    private fun colorOf(f: documents.core.SlideFill?): Int? = SlideLook.colorOf(f)

    /** How high the cell [at] must be for its text, in points, with [k] pixels for a point. */
    fun need(g: SGrid, at: SCellAt, k: Float): Float {
        val c = g.cells[at.row][at.col]
        // Text on its side takes its height from the width, and a covered cell has no text.
        if (c.cols == 0 || abs(c.textTurn % 180f) > 1f) return 0f
        val w = (at.col until (at.col + c.cols).coerceAtMost(g.cols.size)).sumOf { g.cols[it].toDouble() }.toFloat()
        val laid = SlideText.lay(box(c, 0f, 0f, w, 1f, 1f, 1f), w * k, k, k, false, forEdit = true) ?: return 0f
        return laid.layout.height / k + c.insets[1] + c.insets[3]
    }

    fun needs(g: SGrid, k: Float): List<List<Float>> = g.cells.indices.map { r -> g.cells[r].indices.map { c -> need(g, SCellAt(r, c), k) } }

    fun heights(g: SGrid, needs: List<List<Float>>): List<Float> = documents.core.slideTableHeights(g.rows, g.cells.map { r -> r.map { it.rows } }, needs)

    /** The heights of the rows in points, with [k] pixels for a point. */
    fun heights(g: SGrid, k: Float): List<Float> = g.held ?: synchronized(known) { known[g]?.takeIf { it.k == k } }?.heights
        ?: heights(g, needs(g, k)).also { synchronized(known) { known[g] = Sized(k, it) } }

    /** The box of a cell in the table, in points: left, top, width, height. */
    private fun place(g: SGrid, heights: List<Float>, at: SCellAt): FloatArray {
        val c = g.cells[at.row][at.col]
        fun sum(l: List<Float>, from: Int, n: Int): Float { var s = 0f; for (i in from until (from + n).coerceAtMost(l.size)) s += l[i]; return s }
        val x = sum(g.cols, 0, at.col); val w = sum(g.cols, at.col, c.cols.coerceAtLeast(1))
        return floatArrayOf(if (g.rtl) sum(g.cols, 0, g.cols.size) - x - w else x, sum(heights, 0, at.row), w, sum(heights, at.row, c.rows.coerceAtLeast(1)))
    }

    private fun box(c: SCell, x: Float, y: Float, w: Float, h: Float, wPt: Float, hPt: Float, back: Int? = null) =
        SShape(x, y, w / wPt, h / hPt, c.lines, fill = colorOf(c.fill) ?: back, anchor = c.anchor).also { it.insets = c.insets; it.textTurn = c.textTurn; it.textFit = 0 }

    /** A cell of the table [sh] as a text box of the slide, which is [wPt] x [hPt] points; null: there is no such cell. */
    fun cell(sh: SShape, at: SCellAt, heights: List<Float>, wPt: Float, hPt: Float): SShape? {
        val g = sh.grid ?: return null; val c = g.cells.getOrNull(at.row)?.getOrNull(at.col) ?: return null
        val p = place(g, heights, at)
        return box(c, sh.x + p[0] / wPt, sh.y + p[1] / hPt, p[2], p[3], wPt, hPt, colorOf(g.back)).also { it.key = sh.key }
    }

    /** The table without the words of one cell, which a text field shows; its rows keep the [heights]. */
    fun without(g: SGrid, at: SCellAt, heights: List<Float>): SGrid = SGrid(g.cols, g.rows, g.cells.mapIndexed { r, row -> if (r != at.row) row else row.mapIndexed { c, x ->
        if (c != at.col) x else SCell(emptyList(), x.fill, x.image, x.edges, x.insets, x.anchor, x.textTurn, x.cols, x.rows) } }, g.rtl, g.back).also { it.held = heights }

    /** Draws the table [g] with its corner at [l], [t], on a slide whose background is [bg]. */
    fun draw(canvas: Canvas, g: SGrid, l: Float, t: Float, k: Float, bg: Int?, picture: (Canvas, Picture, Float, Float, Float, Float) -> Unit) {
        val heights = heights(g, k); val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = g.cols.sum() * k; val h = heights.sum() * k
        if (g.back != null && fillPaint(fill, g.back, null, l, t, w, h)) canvas.drawRect(l, t, l + w, t + h, fill)
        class At(val c: SCell, val x: Float, val y: Float, val w: Float, val h: Float)
        val cells = ArrayList<At>()
        g.cells.forEachIndexed { r, row -> row.forEachIndexed { i, c -> if (c.cols > 0) place(g, heights, SCellAt(r, i)).let { cells += At(c, l + it[0] * k, t + it[1] * k, it[2] * k, it[3] * k) } } }
        // No soft edges between two cells of the same colour.
        fill.isAntiAlias = false
        for (b in cells) {
            if (b.c.fill != null && fillPaint(fill, b.c.fill, null, b.x, b.y, b.w, b.h)) canvas.drawRect(b.x, b.y, b.x + b.w, b.y + b.h, fill)
            b.c.image?.let { picture(canvas, it, b.x, b.y, b.w, b.h) }
        }
        for (b in cells) {
            if (b.c.lines.isEmpty()) continue
            val sh = box(b.c, 0f, 0f, 1f, 1f, 1f, 1f, colorOf(g.back))
            SlideText.lay(sh, b.w, b.h, k, textOnDark(sh, bg))?.let { SlideText.draw(canvas, it, b.x, b.y, b.w, b.h) }
        }
        // The lines are over the fills of both cells beside them.
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (b in cells) b.c.edges.forEachIndexed { side, e ->
            line.color = e?.color?.takeIf { Color.alpha(it) > 0 } ?: return@forEachIndexed
            line.strokeWidth = (e.widthPt * k).coerceAtLeast(1f)
            val dash = documents.core.slideDashPattern(e.dash)
            line.pathEffect = if (dash.isEmpty()) null else DashPathEffect(dash.map { it * line.strokeWidth }.toFloatArray(), 0f)
            val r = b.x + b.w; val bottom = b.y + b.h
            when (side) { 0 -> canvas.drawLine(b.x, b.y, b.x, bottom, line); 1 -> canvas.drawLine(r, b.y, r, bottom, line)
                2 -> canvas.drawLine(b.x, b.y, r, b.y, line); else -> canvas.drawLine(b.x, bottom, r, bottom, line) }
        }
    }
}
