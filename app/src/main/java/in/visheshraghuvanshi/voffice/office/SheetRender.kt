package `in`.visheshraghuvanshi.voffice.office

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.graphics.withClip
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import java.io.OutputStream

/**
 * A sheet as PDF pages (A4 landscape): the used range as a grid with the shown values (number formats applied, including
 * currency / time / fraction / scientific / custom), bold / italic, alignment and vertical alignment, wrap and
 * shrink-to-fit, rotated text, fills, per-side borders, conditional data bars / colour scales / icons / top-bottom
 * highlights, sparklines and comment markers, and over them the pictures, charts and shapes of the sheet. Row heights come from the sheet (points); hidden and filtered-out rows
 * and hidden columns are left out, and gridlines follow the sheet's toggle. Columns are as wide as their content
 * (within limits, or their stored width); rows and columns that do not fit go on further pages, rows first. A page with nothing
 * on it is left out: one value in the last row and column of a sheet would else make 20 million pages.
 */
object SheetRender {
    private const val PW = 842f; private const val PH = 595f; private const val M = 28f
    private const val ROW = 16f; private const val HEAD_W = 30f; private const val FONT = 8.5f

    private const val MAX_ROWS = 1_048_576; private const val MAX_COLS = 16_384
    /** EMU to a point, and the largest distance that a picture can have. */
    private const val EMU = 12700.0; private const val FAR = 100_000_000L

    /** Something over the cells, and its box when all pages are one. */
    private class Placed(val what: SheetOver, val left: Double, val top: Double, val right: Double, val bottom: Double)

    /** The width that the file gives a column, in points; null: as wide as its text. */
    private fun fileWidth(s: Sheet, c: Int) = (s.colWidths[c] ?: s.usualCol)?.let { (it * 7f + 10f).coerceIn(36f, 220f) }
    private fun heightOf(s: Sheet, r: Int) = (s.rowHeights[r] ?: s.usualRow?.coerceAtLeast(ROW) ?: ROW).coerceIn(8f, 240f)

    /** The last row or column under something that starts [d] in number [from] and is [long] (EMU). */
    private fun lastOf(from: Int, d: Long, long: Long, count: Int, size: (Int) -> Float): Int {
        var k = from; var rest = (d.coerceIn(0, FAR) + long.coerceIn(0, FAR)) / EMU - size(from)
        while (rest > 0.0 && k < count - 1 && k - from < 5000) { k++; rest -= size(k) }
        return k
    }

    fun exportPdf(s: Sheet, out: OutputStream) {
        val pdf = PdfDocument(); var page: PdfDocument.Page? = null
        layoutPages(s, begin = { n -> page = pdf.startPage(PdfDocument.PageInfo.Builder(PW.toInt(), PH.toInt(), n).create()); page!!.canvas }, end = { page?.let { pdf.finishPage(it) } })
        pdf.writeTo(out); pdf.close()
    }

    /** Page size in points (A4 landscape). */
    val pageSize get() = PW to PH

    /** Lays the sheet out on pages: [begin] gives the canvas of page n (in points), [end] finishes it. Returns the page count. */
    fun layoutPages(s: Sheet, begin: (Int) -> android.graphics.Canvas, end: () -> Unit): Int {
        val over = s.overCells().filter { !it.screenOnly && (it.kind != SheetOver.PICTURE || s.pictures.getOrNull(it.index)?.let { p -> p.row in 0 until MAX_ROWS && p.col in 0 until MAX_COLS } == true) }
        // The cells in use, and those under the pictures, charts and shapes. A picture has a size and no last cell.
        val pics = over.filter { it.kind == SheetOver.PICTURE }.map { s.pictures[it.index] }; val others = over.filter { it.kind != SheetOver.PICTURE }
        val allRows = maxOf(1, s.rows, others.maxOfOrNull { it.row2 + if (it.y2 > 0f) 1 else 0 } ?: 0, pics.maxOfOrNull { p -> lastOf(p.row, p.dy, p.cy, MAX_ROWS) { r -> if (s.rowVisible(r)) heightOf(s, r) else 0f } + 1 } ?: 0).coerceAtMost(MAX_ROWS)
        val allCols = maxOf(1, s.cols, others.maxOfOrNull { it.col2 + if (it.x2 > 0f) 1 else 0 } ?: 0, pics.maxOfOrNull { p -> lastOf(p.col, p.dx, p.cx, MAX_COLS) { c -> if (s.colVisible(c)) fileWidth(s, c) ?: 36f else 0f } + 1 } ?: 0).coerceAtMost(MAX_COLS)
        val rows = (0 until allRows).filter { s.rowVisible(it) }.ifEmpty { listOf(0) }
        val cols = (0 until allCols).filter { s.colVisible(it) }.ifEmpty { listOf(0) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT }
        fun shownText(r: Int, c: Int): String = s.shown(r, c)   // every number format, custom included, via the core
        // Only the cells with a value are measured: a sheet has up to 16,384 columns of 1,048,576 rows.
        val filled = s.cells.keys.groupBy({ (it and 0xFFFFF).toInt() }, { (it shr 20).toInt() })
        val shownRows = if (rows.size == allRows) null else rows.toHashSet()
        val widths = cols.associateWith { c ->
            fileWidth(s, c)
                ?: ((filled[c].orEmpty().filter { shownRows == null || it in shownRows }.maxOfOrNull { r -> paint.measureText(shownText(r, c)) } ?: 0f) + 10f).coerceIn(36f, 220f)
        }
        fun rowH(r: Int) = heightOf(s, r)
        // Column chunks that fit the page width, row chunks that fit its height.
        val colChunks = ArrayList<List<Int>>(); var chunk = ArrayList<Int>(); var w = HEAD_W
        for (c in cols) { if (w + widths[c]!! > PW - 2 * M && chunk.isNotEmpty()) { colChunks += chunk; chunk = ArrayList(); w = HEAD_W }; chunk += c; w += widths[c]!! }
        colChunks += chunk
        val rowChunks = ArrayList<List<Int>>(); var rChunk = ArrayList<Int>(); var h = ROW
        for (r in rows) { if (h + rowH(r) > PH - 2 * M && rChunk.isNotEmpty()) { rowChunks += rChunk; rChunk = ArrayList(); h = ROW }; rChunk += r; h += rowH(r) }
        rowChunks += rChunk
        var n = 1
        var pageX = emptyList<Double>(); var pageY = emptyList<Double>(); var endX = emptyList<Double>(); var endY = emptyList<Double>()
        val pictures = HashMap<Int, android.graphics.Bitmap?>(); val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        val grid = Paint().apply { color = 0xFFBDBDBD.toInt(); strokeWidth = 0.5f }
        val headFill = Paint().apply { color = 0xFFF0F0F0.toInt() }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT; color = 0xFF202020.toInt() }
        val headInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT - 0.5f; color = 0xFF606060.toInt(); textAlign = Paint.Align.CENTER }
        // What shows: values, cells with a look of their own inside the sheet in use, and sparklines.
        val marks = s.cells.keys + s.fmts.filter { (k, f) -> f.fill != 0 && (k shr 20) < allRows && (k and 0xFFFFF) < allCols }.keys + s.sparklines.map { cellKey(it.r, it.c) }
        val seen = marks.filter { k -> (shownRows == null || (k shr 20).toInt() in shownRows) && s.colVisible((k and 0xFFFFF).toInt()) }
        // Where each row and column starts when all pages are one, and the box of each thing over the cells there.
        val placed = if (over.isEmpty()) emptyList() else {
            val ys = DoubleArray(allRows + 1); for (r in 0 until allRows) ys[r + 1] = ys[r] + if (s.rowVisible(r)) rowH(r).toDouble() else 0.0
            val xs = DoubleArray(allCols + 1); for (c in 0 until allCols) xs[c + 1] = xs[c] + (widths[c] ?: 0f).toDouble()
            fun at(a: DoubleArray, i: Int, share: Float): Double = a[i.coerceIn(0, a.size - 1)].let { it + (a[(i + 1).coerceIn(0, a.size - 1)] - it) * share }
            over.map { o ->
                val p = if (o.kind == SheetOver.PICTURE) s.pictures[o.index] else null
                val l = if (p != null) xs[p.col] + p.dx.coerceIn(0, FAR) / EMU else at(xs, o.col, o.x); val t = if (p != null) ys[p.row] + p.dy.coerceIn(0, FAR) / EMU else at(ys, o.row, o.y)
                Placed(o, l, t, if (p != null) l + p.cx.coerceIn(0, FAR) / EMU else at(xs, o.col2, o.x2), if (p != null) t + p.cy.coerceIn(0, FAR) / EMU else at(ys, o.row2, o.y2))
            }.also { pageX = colChunks.map { xs[it.first()] }; pageY = rowChunks.map { ys[it.first()] }; endX = colChunks.map { xs[it.last() + 1] }; endY = rowChunks.map { ys[it.last() + 1] } }
        }
        fun on(o: Placed, rp: Int, cp: Int) = o.left < endX[cp] && o.right > pageX[cp] && o.top < endY[rp] && o.bottom > pageY[rp]
        val under = placed.flatMap { o -> rowChunks.indices.filter { o.top < endY[it] && o.bottom > pageY[it] }.flatMap { rp -> colChunks.indices.filter { cp -> on(o, rp, cp) }.map { cp -> cellKey(rowChunks[rp].first(), colChunks[cp].first()) } } }
        for ((rp, cp) in documents.core.sheetPagesInUse(rowChunks.map { it.first() }, colChunks.map { it.first() }, seen + under)) {
            val rs = rowChunks[rp]; val cc = colChunks[cp]
            val cv = begin(n++)
            val pageW = HEAD_W + cc.sumOf { widths[it]!!.toDouble() }.toFloat()
            // Header row (column letters) and header column (row numbers)
            var x = M + HEAD_W
            cv.drawRect(M, M, M + pageW, M + ROW, headFill)
            for (c in cc) { cv.drawText(colName(c), x + widths[c]!! / 2, M + ROW - 4.5f, headInk); x += widths[c]!! }
            var y = M + ROW
            for (r in rs) {
                val rh = rowH(r)
                cv.drawRect(M, y, M + HEAD_W, y + rh, headFill)
                cv.drawText("${r + 1}", M + HEAD_W / 2, y + rh / 2 + 3f, headInk)
                x = M + HEAD_W
                for (c in cc) {
                    val wC = widths[c]!!
                    val rule = s.condLook(r, c); val f = s.lookOf(r, c)
                    val v = s.value(r, c); val numV = v as? Double
                    val fill = f.fill; val icon = rule?.icon?.takeIf { it in 0..2 } ?: -1
                    if (fill != 0) cv.drawRect(x, y, x + wC, y + rh, Paint().apply { color = fill })
                    if (rule != null && rule.barColor != 0u && rule.barTo > rule.barFrom)
                        cv.drawRect(x + wC * rule.barFrom, y + rh * 0.16f, x + wC * rule.barTo, y + rh * 0.84f,
                            Paint().apply { color = rule.barColor.toInt(); alpha = 140 })
                    // Sparkline in the cell, behind any text.
                    s.sparklines.firstOrNull { it.r == r && it.c == c }?.let { sp ->
                        val vals = ArrayList<Double>()
                        sparkLoop@ for (rr in sp.r1..sp.r2) for (cc2 in sp.c1..sp.c2) {
                            if (vals.size >= 500) break@sparkLoop
                            vals += (s.value(rr, cc2) as? Double) ?: Double.NaN
                        }
                        val finite = vals.filter { it.isFinite() }
                        if (finite.isNotEmpty()) {
                            val lo = finite.min(); val hi = finite.max()
                            fun fx(i: Int) = x + 3f + (wC - 6f) * if (vals.size <= 1) 0.5f else i.toFloat() / (vals.size - 1)
                            fun fy(vv: Double) = y + rh - 3f - (rh - 6f) * (if (hi <= lo) 0.5f else ((vv - lo) / (hi - lo)).toFloat())
                            val spPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = if (sp.color != 0) sp.color else 0xFF3F51B5.toInt(); strokeWidth = 1.2f; style = Paint.Style.STROKE }
                            if (sp.kind == 0) {
                                val path = Path(); var pen = false
                                vals.forEachIndexed { i, vv -> if (vv.isFinite()) { if (pen) path.lineTo(fx(i), fy(vv)) else path.moveTo(fx(i), fy(vv)); pen = true } else pen = false }
                                cv.drawPath(path, spPaint)
                                if (sp.markers) { spPaint.style = Paint.Style.FILL
                                    vals.forEachIndexed { i, vv -> if (vv.isFinite()) cv.drawCircle(fx(i), fy(vv), 1.4f, spPaint) } }
                            } else {
                                spPaint.style = Paint.Style.FILL
                                val bw = (wC - 6f) / vals.size.coerceAtLeast(1) * 0.7f
                                val zeroY = fy(0.0.coerceIn(lo, hi))
                                vals.forEachIndexed { i, vv -> if (vv.isFinite()) {
                                    spPaint.color = if (vv < 0) 0xFFC00000.toInt() else if (sp.color != 0) sp.color else 0xFF3F51B5.toInt()
                                    if (sp.kind == 2) cv.drawRect(fx(i) - bw / 2, y + rh * if (vv >= 0) 0.15f else 0.55f, fx(i) + bw / 2, y + rh * if (vv >= 0) 0.45f else 0.85f, spPaint)
                                    else cv.drawRect(fx(i) - bw / 2, minOf(fy(vv), zeroY), fx(i) + bw / 2, maxOf(fy(vv), zeroY), spPaint)
                                } }
                            }
                        }
                    }
                    val text = if (rule?.alone == true) "" else shownText(r, c)
                    if (icon >= 0) {
                        ink.typeface = Typeface.SANS_SERIF; ink.textSize = FONT; ink.textAlign = Paint.Align.LEFT
                        ink.color = listOf(0xFFC00000, 0xFFBF8F00, 0xFF2E7D32)[icon].toInt()
                        cv.drawText(if (rule?.iconSet?.toInt() == 1) "●" else if (rule?.iconSet?.toInt() == 2) "⚑" else listOf("▼", "●", "▲")[icon], x + 2f, y + rh / 2 + 3f, ink)
                    }
                    if (text.isNotEmpty()) {
                        ink.typeface = Typeface.create(Typeface.SANS_SERIF, when { f.bold && f.italic -> Typeface.BOLD_ITALIC; f.bold -> Typeface.BOLD; f.italic -> Typeface.ITALIC; else -> Typeface.NORMAL })
                        ink.color = when {
                            f.num == 15 && numV != null && numV < 0 -> 0xFFC00000.toInt()
                            f.color != 0 -> f.color
                            else -> 0xFF202020.toInt()
                        }
                        ink.textSize = FONT
                        val avail = wC - 8f - if (icon >= 0) 10f else 0f
                        if (f.shrink && ink.measureText(text) > avail) ink.textSize = (FONT * avail / ink.measureText(text)).coerceAtLeast(4f)
                        val align = when (f.align) { 1 -> 0; 2 -> 1; 3 -> 2; else -> if (v is Double) 2 else 0 }
                        ink.textAlign = when (align) { 1 -> Paint.Align.CENTER; 2 -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
                        val tx = when (align) { 1 -> x + wC / 2; 2 -> x + wC - 4f; else -> x + 4f + if (icon >= 0) 10f else 0f }
                        // Wrap into lines that fit; otherwise one line, clipped.
                        val lines = if (!f.wrap) listOf(text) else {
                            val out = ArrayList<String>(); var rest = text
                            while (rest.isNotEmpty()) {
                                val nChars = ink.breakText(rest, true, avail, null).coerceAtLeast(1)
                                out += rest.take(nChars); rest = rest.drop(nChars).trimStart()
                                if (out.size > 40) break
                            }
                            out.ifEmpty { listOf("") }
                        }
                        val lineH = ink.textSize * 1.25f
                        val blockH = lineH * lines.size
                        val top = when (f.valign) { 1 -> y + 2f; 3 -> y + rh - blockH - 2f; else -> y + (rh - blockH) / 2 }
                        cv.withClip(x, y, x + wC, y + rh) {
                        if (f.rotation != 0) cv.rotate(if (f.rotation == 255) -90f else -f.rotation.toFloat(), x + wC / 2, y + rh / 2)
                        if (f.underline) ink.flags = ink.flags or Paint.UNDERLINE_TEXT_FLAG else ink.flags = ink.flags and Paint.UNDERLINE_TEXT_FLAG.inv()
                        lines.forEachIndexed { i, ln -> cv.drawText(ln, tx, top + lineH * (i + 1) - lineH * 0.25f, ink) }
                        }
                    }
                    // Per-side borders over the fill.
                    fun side(b: BorderFmt, x1: Float, y1: Float, x2: Float, y2: Float) {
                        if (b.style == 0) return
                        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (b.color != 0) b.color else 0xFF404040.toInt()
                            strokeWidth = when (b.style) { 2 -> 1.6f; 3 -> 2.6f; else -> 0.8f }
                            if (b.style == 5) pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
                            if (b.style == 6) pathEffect = DashPathEffect(floatArrayOf(1f, 2.5f), 0f)
                        }
                        cv.drawLine(x1, y1, x2, y2, bp)
                        if (b.style == 4) {
                            val d = 1.8f
                            if (y1 == y2) cv.drawLine(x1, y1 + if (y1 == y) d else -d, x2, y2 + if (y1 == y) d else -d, bp)
                            else cv.drawLine(x1 + if (x1 == x) d else -d, y1, x2 + if (x1 == x) d else -d, y2, bp)
                        }
                    }
                    side(f.borderLeft, x, y, x, y + rh); side(f.borderRight, x + wC, y, x + wC, y + rh)
                    side(f.borderTop, x, y, x + wC, y); side(f.borderBottom, x, y + rh, x + wC, y + rh)
                    if (s.commentAt(r, c).isNotEmpty()) {
                        val tri = Path().apply { moveTo(x + wC - 7f, y); lineTo(x + wC, y); lineTo(x + wC, y + 7f); close() }
                        cv.drawPath(tri, Paint().apply { color = 0xFFC00000.toInt() })
                    }
                    x += wC
                }
                y += rh
            }
            // Grid lines, when the sheet shows them.
            if (s.showGridlines) {
                val right = M + pageW; val bottom = y
                var gy = M; cv.drawLine(M, gy, right, gy, grid); gy += ROW; cv.drawLine(M, gy, right, gy, grid)
                for (r in rs) { gy += rowH(r); cv.drawLine(M, gy, right, gy, grid) }
                x = M; cv.drawLine(x, M, x, bottom, grid); x += HEAD_W; cv.drawLine(x, M, x, bottom, grid)
                for (c in cc) { x += widths[c]!!; cv.drawLine(x, M, x, bottom, grid) }
            }
            // A thing over the end of a page goes on on the next one.
            for (o in placed) if (on(o, rp, cp)) cv.withClip(M + HEAD_W, M + ROW, M + pageW, y) {
                val dx = M + HEAD_W - pageX[cp]; val dy = M + ROW - pageY[rp]
                val box = RectF((o.left + dx).toFloat(), (o.top + dy).toFloat(), (o.right + dx).toFloat(), (o.bottom + dy).toFloat())
                if (o.what.kind != SheetOver.PICTURE) SheetOverDraw.draw(cv, o.what, box, 1f)
                else pictures.getOrPut(o.what.index) { ImageProc.decodeBytes(s.pictures[o.what.index].bytes, 2400) }?.let { cv.drawBitmap(it, null, box, smooth) }
            }
            end()
        }
        return n - 1
    }
}
