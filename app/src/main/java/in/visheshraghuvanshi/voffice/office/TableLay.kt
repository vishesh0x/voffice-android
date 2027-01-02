package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation

// A table laid out for the print and the PDF export, row by row. Lengths are in points.

/** A part of a cell: a paragraph, a table, a picture or an object in the text. [y]: from the first one; [h]: its height. */
private sealed class Part(val y: Float, val h: Float)
private class Words(y: Float, h: Float, val laid: Laid, val above: Boolean, val below: Boolean) : Part(y, h)
private class Inner(y: Float, h: Float, val lay: TableLay) : Part(y, h)
private class Pic(y: Float, h: Float, val image: ImageBlock, val x: Float, val w: Float) : Part(y, h)
private class Art(y: Float, h: Float, val scene: DocScene, val x: Float, val k: Float) : Part(y, h)

/** An object that the text of the cell does not see: [y] is from the first line, or from the top of the cell ([ofCell]). */
private class Loose(val scene: DocScene, val x: Float, val y: Float, val ofCell: Boolean, val behind: Boolean)

private class CellLay(val r: Int, val c: Int, val rows: Int, val x: Float, val w: Float, val room: FloatArray, val parts: List<Part>, val loose: List<Loose>, val content: Float, val middle: Int, val fill: Int?)

internal class TableLay(private val maker: ParaMaker, val grid: TableGrid, /** The least height of the first row. */ least: Float = 0f) {
    /** For a header or a footer: the corner of the sheet, where its objects have their places from. */
    var sheet: Pair<Float, Float>? = null
    private val t = grid.table
    val rows = grid.rows
    private val cells = ArrayList<CellLay>()
    /** The height of each row. */
    val heights: FloatArray

    init {
        val plain = maker.body.copy(before = 0f, after = 0f, line = 1f)
        for (r in 0 until rows) for (c in 0 until grid.cols) {
            if (grid.isCovered(r, c)) continue
            val key = TableData.richKey(r, c)
            val (rs, cs) = grid.span(r, c)
            val rich = t.richAt(r, c)?.takeIf { it.isNotEmpty() }
            val ps = rich ?: listOf(Para(PStyle.BODY, listOf(Run(t.cells[r].getOrElse(c) { "" }))))
            val room = grid.room(r, c); val w = grid.wide(c, cs)
            cells += lay(ps, rich != null, r, c, rs, grid.left(c, cs), w, room, t.vAlign[key] ?: 0, t.shading[key], plain)
        }
        heights = FloatArray(rows) { r ->
            val need = cells.filter { it.r == r && it.rows == 1 }.maxOfOrNull { it.content + it.room[0] + it.room[2] } ?: 0f
            val set = grid.height(r)
            (if (set == null) need else if (set.second) set.first else maxOf(need, set.first)).coerceAtLeast(1f)
        }
        if (rows > 0) heights[0] = maxOf(heights[0], least)
        for (k in cells) if (k.rows > 1) {
            val last = k.r + k.rows - 1
            heights[last] += (k.content + k.room[0] + k.room[2] - (k.r..last).sumOf { heights[it].toDouble() }.toFloat()).coerceAtLeast(0f)
        }
    }

    private fun lay(own: List<Para>, rich: Boolean, r: Int, c: Int, rows: Int, x: Float, w: Float, room: FloatArray, middle: Int, fill: Int?, plain: Look): CellLay {
        val m = maker.m; val placed = grid.place != null && rich; val wide = (w - room[1] - room[3]).coerceAtLeast(8f)
        val labels = HashMap<Para, String>().also { l -> labelsInCell(own, m.looks, maker.kept).forEachIndexed { i, s -> l[own[i]] = s } }
        val ps = shownInCell(own, maker.kept); val wholes = WholeObjects(ps)
        val parts = ArrayList<Part>(); val loose = ArrayList<Loose>(); var y = 0f
        for ((i, p) in ps.withIndex()) {
            val drawings = wholes.drawings(p)
            for (d in drawings) {
                d.place?.let { loose += Loose(d, it.x, if (it.ofSheet) it.y else y + it.y, it.ofSheet, it.behind) }
                if (d.place != null || d.standsInLine && !wholes.hides(p)) continue
                val k = minOf(1f, wide / d.w)
                parts += Art(y, d.h * k, d, if (d.x != null && k == 1f) d.x!! else when (d.align) { 1 -> (wide - d.w * k) / 2; 2 -> wide - d.w * k; else -> 0f }, k); y += d.h * k
            }
            if (wholes.hides(p) || p.drawnAlone && p.text.isEmpty() && p.drawings.none { it.standsInLine }) continue
            val inner = p.table; val im = p.image
            if (inner != null) {
                val lay = TableLay(maker, TableGrid(p, maker.kept, wide)); val h = lay.heights.sum(); val over = lay.grid.place?.over?.coerceIn(0f, 500f) ?: 0f
                parts += Inner(y + over, h, lay); y += over + h + (lay.grid.place?.under?.coerceIn(0f, 500f) ?: 0f)
                continue
            }
            if (im != null) {
                val iw = (im.frac * m.looks.page.sane().textWidth).coerceIn(1f, wide); val h = iw * im.hPx.coerceAtLeast(1) / im.wPx.coerceAtLeast(1)
                parts += Pic(y, h, im, when (p.align) { 1 -> (wide - iw) / 2; 2 -> wide - iw; else -> 0f }, iw); y += h
                continue
            }
            val look = if (placed || rich && p.styleId != null) m.looks.of(p) else plain
            // The paragraphs of a file's table have the space that their styles say.
            val before = if (placed) space(ps, m.looks, m.rules, i, top = true) else 0f
            val after = if (placed) space(ps, m.looks, m.rules, i, top = false) else 0f
            val l = maker.lay(p, if (grid.place == null) look.copy(line = p.line ?: 1f) else look, labels[p].orEmpty(), before, after, wide)
            val h = l.around(0) + l.heights.sum() + l.around(2); val f = l.place?.takeIf { it.framed }
            y += before
            parts += Words(y, h, l, above = f != null && i > 0 && f.joins(ps[i - 1].place(maker.kept)), below = f != null && i < ps.lastIndex && f.joins(ps[i + 1].place(maker.kept)))
            y += h + after
        }
        return CellLay(r, c, rows, x, w, room, parts, loose, y, middle, fill)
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
        k.parts.flatMap { p ->
            when (p) {
                is Words -> { var at = top + p.y + p.laid.around(0); p.laid.heights.map { h -> val a = at; at += h; a to at } }
                // A table in a cell goes on over pages line by line too.
                is Inner -> { var at = top + p.y; (0 until p.lay.rows).flatMap { n -> val y = at; at += p.lay.heights[n]; p.lay.lines(n).map { y + it.first to y + it.second }.ifEmpty { listOf(y to at) } } }
                else -> listOf(top + p.y to top + p.y + p.h)
            }
        }
    }
    /** Where the last line of text in row [r] ends. */
    fun textEnd(r: Int): Float = lines(r).maxOfOrNull { it.second } ?: 0f
    /** The least of row [r] that has to fit on a page: the first line of each cell. */
    fun least(r: Int): Float = if (!grid.splits(r)) heights[r] else of(r).filter { it.rows == 1 }.maxOfOrNull { k -> textTop(k) + (when (val p = k.parts.firstOrNull()) { is Words -> p.laid.heights.firstOrNull() ?: 0f; is Inner -> p.lay.least(0); null -> 0f; else -> p.h }) + k.room[2] } ?: heights[r]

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

    /** For a table of one cell: the part and the letter that the first line from [y] starts with (null: no line is left). */
    fun mark(y: Float): Pair<Int, Int>? {
        val k = cells.firstOrNull() ?: return null; val top = textTop(k)
        k.parts.forEachIndexed { i, p ->
            if (p !is Words) { if (top + p.y >= y - 0.05f) return i to 0 }
            else { var at = top + p.y + p.laid.around(0); p.laid.heights.forEachIndexed { n, h -> if (at >= y - 0.05f) return i to p.laid.layout.getLineStart(n.coerceAtMost(p.laid.layout.lineCount - 1)); at += h } }
        }
        return null
    }

    /** Where the line with this [mark] is, which another layout of the same text gave. */
    fun at(mark: Pair<Int, Int>): Float {
        val k = cells.firstOrNull() ?: return 0f; val p = k.parts.getOrNull(mark.first) ?: return 0f
        if (mark == 0 to 0) return 0f
        val words = p as? Words ?: return textTop(k) + p.y
        val n = words.laid.layout.getLineForOffset(mark.second.coerceIn(0, words.laid.layout.text.length))
        return textTop(k) + p.y + words.laid.around(0) + words.laid.heights.take(n).sum()
    }

    /** Draws the part of row [r] from [from] until [to] with its top left corner at ([x], [y]). [goesOn]: the rest is on the next page. */
    fun draw(c: Canvas, x: Float, y: Float, r: Int, from: Float, to: Float, goesOn: Boolean) {
        val h = pieceHeight(r, from, to); val lead = if (from > 0f) over(r) else 0f
        val here = cells.filter { r in it.r until it.r + it.rows }
        for (k in here) k.fill?.let { f -> c.drawRect(x + k.x, y, x + k.x + k.w, y + h, Paint().apply { color = f }) }
        for (k in here) {
            val cell = y + lead - from - (k.r until r).sumOf { heights[it].toDouble() }.toFloat(); val first = cell + textTop(k)
            val left = x + k.x + if (grid.mirrored) k.room[3] else k.room[1]
            // Objects that the text does not see can stand over the edge of the cell.
            fun loose(behind: Boolean) { if (k.r == r && from <= 0f) for (o in k.loose) if (o.behind == behind) c.withTranslation((sheet?.first ?: left) + o.x, (if (o.ofCell) sheet?.second ?: cell else first) + o.y) { o.scene.draw(this, 1f, paper(k), maker) } }
            loose(true)
            c.withClip(x + k.x, y, x + k.x + k.w, y + h) {
                if (k.rows == 1 && (from > 0f || goesOn)) clipRect(x + k.x, y + lead - 0.5f, x + k.x + k.w, y + lead + to - from + 0.5f)
                for (p in k.parts) when (p) {
                    is Words -> paragraph(this, k, p, left, first + p.y)
                    is Inner -> { var at = first + p.y; for (n in 0 until p.lay.rows) { p.lay.draw(this, left + p.lay.grid.x, at, n, 0f, p.lay.heights[n], false); at += p.lay.heights[n] } }
                    is Pic -> `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(p.image.bytes, 1200)?.let { bm -> drawBitmap(bm, null, RectF(left + p.x, first + p.y, left + p.x + p.w, first + p.y + p.h), Paint(Paint.FILTER_BITMAP_FLAG)); bm.recycle() }
                    is Art -> withTranslation(left + p.x, first + p.y) { p.scene.draw(this, p.k, paper(k), maker) }
                }
            }
            loose(false)
        }
        edges(c, x, y, r, h, here, from, goesOn)
    }

    /** The colour under the objects of a cell, for text without a colour. */
    private fun paper(k: CellLay): Int = k.fill?.takeIf { it ushr 24 == 255 } ?: maker.m.looks.page.color.takeIf { it != 0 } ?: 0xFFFFFFFF.toInt()

    private fun paragraph(c: Canvas, k: CellLay, p: Words, x: Float, y: Float) {
        val l = p.laid; val f = l.place?.takeIf { it.framed }; val w = k.w - k.room[1] - k.room[3]
        val text = y + l.around(0); val end = text + l.heights.sum()
        if (f != null) {
            val x0 = x + (if (f.rtl == true) f.right else f.start) - f.rules[1].room; val x1 = x + w - (if (f.rtl == true) f.start else f.right) + f.rules[3].room
            drawParaBox(c, f, RectF(x0, if (p.above) y - l.before else y, x1, if (p.below) end + l.around(2) + l.after else end + l.around(2)), topLine = !p.above, bottomLine = !p.below)
        }
        if (l.label.isNotEmpty() && l.layout.lineCount > 0) c.drawText(l.label, x + l.labelX, text + l.layout.getLineBaseline(0), l.labelPaint)
        l.cap?.draw(c, x, text)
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
