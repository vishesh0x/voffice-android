package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation

// A table laid out for the print and the PDF export, row by row. Lengths are in points.

/** A cell with its paragraphs, each with its distance from the first one. */
private class CellLay(val r: Int, val c: Int, val rows: Int, val x: Float, val w: Float, val room: FloatArray, val paras: List<Pair<Laid, Float>>, val content: Float, val middle: Int, val fill: Int?)

internal class TableLay(maker: ParaMaker, val grid: TableGrid) {
    private val t = grid.table
    val rows = grid.rows
    private val cells = ArrayList<CellLay>()
    /** The height of each row. */
    val heights: FloatArray

    init {
        val m = maker.m
        val plain = maker.body.copy(before = 0f, after = 0f, line = 1f)
        for (r in 0 until rows) for (c in 0 until grid.cols) {
            if (grid.isCovered(r, c)) continue
            val key = TableData.richKey(r, c)
            val (rs, cs) = grid.span(r, c)
            val rich = t.richAt(r, c)?.takeIf { it.isNotEmpty() }
            val ps = rich ?: listOf(Para(PStyle.BODY, listOf(Run(t.cells[r].getOrElse(c) { "" }))))
            val labels = DocLists.labels(ps, m.looks, null)
            val room = grid.room(r, c); val w = grid.wide(c, cs)
            var y = 0f
            val paras = ps.mapIndexed { i, p ->
                val own = rich != null && p.styleId != null || rich != null && grid.place != null
                val look = if (own) m.looks.of(p) else plain
                // The paragraphs of a file's table have the space that their styles say.
                val before = if (grid.place != null && rich != null) space(ps, m.looks, m.rules, i, top = true) else 0f
                val after = if (grid.place != null && rich != null) space(ps, m.looks, m.rules, i, top = false) else 0f
                val l = maker.lay(p, if (grid.place == null) look.copy(line = p.line ?: 1f) else look, p.labelInCell(m.kept) ?: labels[i], before, after, (w - room[1] - room[3]).coerceAtLeast(8f))
                y += before
                (l to y).also { y += l.around(0) + l.heights.sum() + l.around(2) + after }
            }
            cells += CellLay(r, c, rs, grid.left(c, cs), w, room, paras, y, t.vAlign[key] ?: 0, t.shading[key])
        }
        heights = FloatArray(rows) { r ->
            val need = cells.filter { it.r == r && it.rows == 1 }.maxOfOrNull { it.content + it.room[0] + it.room[2] } ?: 0f
            val set = grid.height(r)
            (if (set == null) need else if (set.second) set.first else maxOf(need, set.first)).coerceAtLeast(1f)
        }
        for (k in cells) if (k.rows > 1) {
            val last = k.r + k.rows - 1
            heights[last] += (k.content + k.room[0] + k.room[2] - (k.r..last).sumOf { heights[it].toDouble() }.toFloat()).coerceAtLeast(0f)
        }
    }

    /** The room that the line of the box of a paragraph needs over it (0) or under it (2). */
    private fun Laid.around(side: Int): Float = place?.takeIf { it.framed }?.rules?.getOrNull(side)?.room ?: 0f
    private fun of(r: Int) = cells.filter { it.r == r }
    private fun over(r: Int) = of(r).maxOfOrNull { it.room[0] } ?: 0f
    private fun under(r: Int) = of(r).maxOfOrNull { it.room[2] } ?: 0f
    private fun high(k: CellLay) = (k.r until k.r + k.rows).sumOf { heights[it].toDouble() }.toFloat()
    /** From the top of its first row to the text of a cell. */
    private fun textTop(k: CellLay) = k.room[0] + (high(k) - k.content - k.room[0] - k.room[2]).coerceAtLeast(0f) * when (k.middle) { 1 -> 0.5f; 2 -> 1f; else -> 0f }
    /** The top and the bottom of each line of text in row [r], from the top of the row. */
    private fun lines(r: Int): List<Pair<Float, Float>> = of(r).filter { it.rows == 1 }.flatMap { k ->
        val top = textTop(k)
        k.paras.flatMap { (l, y) -> (0 until l.layout.lineCount).map { n -> val a = top + y + l.around(0); a + l.layout.getLineTop(n) to a + l.layout.getLineBottom(n) } }
    }
    /** Where the last line of text in row [r] ends. */
    fun textEnd(r: Int): Float = lines(r).maxOfOrNull { it.second } ?: 0f
    /** The least of row [r] that has to fit on a page: the first line of each cell. */
    fun least(r: Int): Float = if (!grid.splits(r)) heights[r] else of(r).filter { it.rows == 1 }.maxOfOrNull { k -> textTop(k) + (k.paras.firstOrNull()?.first?.heights?.firstOrNull() ?: 0f) + k.room[2] } ?: heights[r]

    /** How high the part of row [r] from [from] until [to] is on its page: each part keeps the room over and under its text. */
    fun pieceHeight(r: Int, from: Float, to: Float): Float = to - from + (if (from > 0f) over(r) else 0f) + if (to < heights[r]) under(r) else 0f

    /** Where row [r] is cut when the part from [from] has [room]: under the last line that fits, so that no line of any cell is cut. */
    fun cut(r: Int, from: Float, room: Float): Float {
        val limit = from + room - (if (from > 0f) over(r) else 0f) - under(r)
        val all = lines(r)
        fun clear(at: Float) = all.none { it.first < at - 0.01f && it.second > at + 0.01f }
        val at = all.map { it.second }.filter { it <= limit && it > from && clear(it) }.maxOrNull() ?: from
        return if (at <= from && clear(limit)) maxOf(limit, from) else at
    }

    /** Draws the part of row [r] from [from] until [to] with its top left corner at ([x], [y]). [goesOn]: the rest is on the next page. */
    fun draw(c: Canvas, x: Float, y: Float, r: Int, from: Float, to: Float, goesOn: Boolean) {
        val h = pieceHeight(r, from, to); val lead = if (from > 0f) over(r) else 0f
        val here = cells.filter { r in it.r until it.r + it.rows }
        for (k in here) k.fill?.let { f -> c.drawRect(x + k.x, y, x + k.x + k.w, y + h, Paint().apply { color = f }) }
        for (k in here) c.withClip(x + k.x, y, x + k.x + k.w, y + h) {
            val before = (k.r until r).sumOf { heights[it].toDouble() }.toFloat()
            if (k.rows == 1 && (from > 0f || goesOn)) clipRect(x + k.x, y + lead - 0.5f, x + k.x + k.w, y + lead + to - from + 0.5f)
            val left = x + k.x + if (grid.mirrored) k.room[3] else k.room[1]
            for ((i, e) in k.paras.withIndex()) paragraph(this, k, i, left, y + lead - from - before + textTop(k) + e.second)
        }
        edges(c, x, y, r, h, here, from, goesOn)
    }

    private fun paragraph(c: Canvas, k: CellLay, i: Int, x: Float, y: Float) {
        val l = k.paras[i].first; val f = l.place?.takeIf { it.framed }; val w = k.w - k.room[1] - k.room[3]
        val text = y + l.around(0); val end = text + l.heights.sum()
        if (f != null) {
            val above = i > 0 && f.joins(k.paras[i - 1].first.place); val below = i < k.paras.lastIndex && f.joins(k.paras[i + 1].first.place)
            val x0 = x + (if (f.rtl == true) f.right else f.start) - f.rules[1].room; val x1 = x + w - (if (f.rtl == true) f.start else f.right) + f.rules[3].room
            drawParaBox(c, f, RectF(x0, if (above) y - l.before else y, x1, if (below) end + l.around(2) + l.after else end + l.around(2)), topLine = !above, bottomLine = !below)
        }
        if (l.label.isNotEmpty() && l.layout.lineCount > 0) c.drawText(l.label, x + l.labelX, text + l.layout.getLineBaseline(0), l.labelPaint)
        c.withTranslation(x + l.xOff, text) { l.layout.draw(this); drawStrikes(this, l.layout, l.strikes) }
    }

    private fun edges(c: Canvas, x: Float, y: Float, r: Int, h: Float, here: List<CellLay>, from: Float, goesOn: Boolean) {
        fun ink(e: TableEdge) = Paint().apply { color = if (e.color != 0) e.color else 0xFF000000.toInt() }
        if (!grid.fileLines) {
            val box = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 0.5f; color = 0xFF000000.toInt() }
            for (k in here) {
                val x0 = x + k.x; val x1 = x0 + k.w; val cs = grid.span(k.r, k.c).second
                val e = t.cellEdges(k.r, k.c, k.rows, cs)
                if (e != null) {
                    if (e[0].width > 0f && (k.r == r || from > 0f)) c.drawRect(x0, y, x1, y + e[0].width, ink(e[0]))
                    if (e[1].width > 0f) c.drawRect(x0, y, x0 + e[1].width, y + h, ink(e[1]))
                    if (e[2].width > 0f && k.r + k.rows == r + 1) c.drawRect(x0, y + h - e[2].width, x1, y + h, ink(e[2]))
                    if (e[3].width > 0f) c.drawRect(x1 - e[3].width, y, x1, y + h, ink(e[3]))
                } else if (t.borders) {
                    c.drawLine(x0, y, x0, y + h, box); c.drawLine(x1, y, x1, y + h, box)
                    if (k.r == r || from > 0f) c.drawLine(x0, y, x1, y, box)
                    if (k.r + k.rows == r + 1 || goesOn) c.drawLine(x0, y + h, x1, y + h, box)
                }
            }
            return
        }
        val inside = t.lines.getOrNull(4)?.takeIf { t.borders && it.width > 0f }
        for (k in here) {
            val cs = grid.span(k.r, k.c).second
            if (goesOn && inside != null) c.drawRect(x + k.x, y + h - inside.width, x + k.x + k.w, y + h, ink(inside))
            // Each column of a cell can have another cell over it.
            if (k.r == r || from > 0f) for (at in k.c until k.c + cs) grid.side(k.r, k.c, 0, at)?.let { e -> val x0 = x + grid.left(at); c.drawRect(x0, y, x0 + grid.wide(at), y + e.width, ink(e)) }
            if (k.r + k.rows == r + 1 && !goesOn) grid.side(k.r, k.c, 2)?.let { e -> c.drawRect(x + k.x, y + h - e.width, x + k.x + k.w, y + h, ink(e)) }
            // The lines between columns stand in the middle of the edge. The start of a cell is at the right in a table from right to left.
            val (a, b) = if (grid.mirrored) x + k.x + k.w to x + k.x else x + k.x to x + k.x + k.w
            grid.side(k.r, k.c, 1)?.let { e -> c.drawRect(a - e.width / 2, y, a + e.width / 2, y + h, ink(e)) }
            grid.side(k.r, k.c, 3)?.let { e -> c.drawRect(b - e.width / 2, y, b + e.width / 2, y + h, ink(e)) }
        }
    }
}
