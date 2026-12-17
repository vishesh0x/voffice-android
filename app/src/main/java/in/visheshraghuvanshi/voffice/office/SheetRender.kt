package `in`.visheshraghuvanshi.voffice.office

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/**
 * A sheet as PDF pages (A4 landscape): the used range as a grid with the shown values (number formats applied, including
 * currency / time / fraction / scientific / custom), bold / italic, alignment and vertical alignment, wrap and
 * shrink-to-fit, rotated text, fills, per-side borders, conditional data bars / colour scales / icons / top-bottom
 * highlights, sparklines and comment markers. Row heights come from the sheet (points); hidden and filtered-out rows
 * and hidden columns are left out, and gridlines follow the sheet's toggle. Columns are as wide as their content
 * (within limits, or their stored width); rows and columns that do not fit go on further pages, rows first.
 */
object SheetRender {
    private const val PW = 842f; private const val PH = 595f; private const val M = 28f
    private const val ROW = 16f; private const val HEAD_W = 30f; private const val FONT = 8.5f

    fun exportPdf(s: Sheet, out: OutputStream) {
        val pdf = PdfDocument(); var page: PdfDocument.Page? = null
        layoutPages(s, begin = { n -> page = pdf.startPage(PdfDocument.PageInfo.Builder(PW.toInt(), PH.toInt(), n).create()); page!!.canvas }, end = { page?.let { pdf.finishPage(it) } })
        pdf.writeTo(out); pdf.close()
    }

    /** Page size in points (A4 landscape). */
    val pageSize get() = PW to PH

    private fun lerp(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(a shr 16 and 0xFF, b shr 16 and 0xFF) shl 16) or
            (ch(a shr 8 and 0xFF, b shr 8 and 0xFF) shl 8) or ch(a and 0xFF, b and 0xFF)
    }

    /** Lays the sheet out on pages: [begin] gives the canvas of page n (in points), [end] finishes it. Returns the page count. */
    fun layoutPages(s: Sheet, begin: (Int) -> android.graphics.Canvas, end: () -> Unit): Int {
        val allRows = maxOf(1, s.rows); val allCols = maxOf(1, s.cols)
        val rows = (0 until allRows).filter { s.rowVisible(it) }.ifEmpty { listOf(0) }
        val cols = (0 until allCols).filter { s.colVisible(it) }.ifEmpty { listOf(0) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT }
        fun shownText(r: Int, c: Int): String = s.shown(r, c)   // every number format, custom included, via the core
        val widths = cols.associateWith { c ->
            s.colWidths[c]?.let { (it * 7f + 10f).coerceIn(36f, 220f) }
                ?: ((rows.maxOfOrNull { r -> paint.measureText(shownText(r, c)) } ?: 0f) + 10f).coerceIn(36f, 220f)
        }
        fun rowH(r: Int) = (s.rowHeights[r] ?: ROW).coerceIn(8f, 240f)
        // Column chunks that fit the page width, row chunks that fit its height.
        val colChunks = ArrayList<List<Int>>(); var chunk = ArrayList<Int>(); var w = HEAD_W
        for (c in cols) { if (w + widths[c]!! > PW - 2 * M && chunk.isNotEmpty()) { colChunks += chunk; chunk = ArrayList(); w = HEAD_W }; chunk += c; w += widths[c]!! }
        colChunks += chunk
        val rowChunks = ArrayList<List<Int>>(); var rChunk = ArrayList<Int>(); var h = ROW
        for (r in rows) { if (h + rowH(r) > PH - 2 * M && rChunk.isNotEmpty()) { rowChunks += rChunk; rChunk = ArrayList(); h = ROW }; rChunk += r; h += rowH(r) }
        rowChunks += rChunk
        // Conditional-format extents, once per rule.
        val stats = s.cond.filter { it.kind != 0 }.associateWith { rule ->
            val vals = ArrayList<Double>()
            for (r in rule.r1..rule.r2) for (c in rule.c1..rule.c2) (s.value(r, c) as? Double)?.let { if (it.isFinite()) vals += it }
            vals.sort(); vals
        }
        var n = 1
        val grid = Paint().apply { color = 0xFFBDBDBD.toInt(); strokeWidth = 0.5f }
        val headFill = Paint().apply { color = 0xFFF0F0F0.toInt() }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT; color = 0xFF202020.toInt() }
        val headInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = FONT - 0.5f; color = 0xFF606060.toInt(); textAlign = Paint.Align.CENTER }
        for (rs in rowChunks) for (cc in colChunks) {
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
                    val hl = s.condFor(r, c)
                    val f = if (hl != null && hl.kind != 0) s.fmtOf(r, c) else s.lookOf(r, c)
                    val v = s.value(r, c); val numV = v as? Double
                    val kindRules = s.cond.filter { it.covers(r, c) && it.kind != 0 }
                    var fill = f.fill
                    var barFrom = 0f; var barTo = 0f; var barColor = 0
                    var icon = -1; var iconCircles = false; var iconFlags = false
                    for (rule in kindRules) {
                        val vals = stats[rule].orEmpty(); if (vals.isEmpty() || numV == null) continue
                        val lo = if (rule.kind == 1) rule.v1.toDoubleOrNull() ?: vals.first() else vals.first()
                        val hi = if (rule.kind == 1) rule.v2.toDoubleOrNull() ?: vals.last() else vals.last()
                        val frac = if (hi <= lo) 0.5f else ((numV - lo) / (hi - lo)).coerceIn(0.0, 1.0).toFloat()
                        when (rule.kind) {
                            1 -> { barColor = rule.fill; val zero = if (lo < 0 && hi > 0) ((0.0 - lo) / (hi - lo)).toFloat() else 0f
                                barFrom = minOf(zero, frac); barTo = maxOf(zero, frac) }
                            2 -> fill = if (rule.color2 == 0) lerp(rule.fill, rule.color3, frac) else {
                                val pc = rule.v1.toDoubleOrNull()?.takeIf { it > 0 && it < 100 } ?: 50.0
                                val mv = vals[((pc / 100.0) * (vals.size - 1)).toInt().coerceIn(vals.indices)]
                                if (mv <= lo || mv >= hi || numV <= mv) lerp(rule.fill, rule.color2,
                                    if (mv > lo) ((numV - lo) / (mv - lo)).coerceIn(0.0, 1.0).toFloat() else frac)
                                else lerp(rule.color2, rule.color3, ((numV - mv) / (hi - mv)).coerceIn(0.0, 1.0).toFloat())
                            }
                            3 -> {
                                val thresholds = rule.v1.split(',').mapNotNull { it.trim().toDoubleOrNull() }
                                icon = if (thresholds.isEmpty()) (frac * 3).toInt().coerceIn(0, 2)
                                    else thresholds.count { frac * 100 >= it }.coerceIn(0, 2)
                                iconCircles = rule.op == 1; iconFlags = rule.op == 2
                            }
                            4 -> {
                                val hit = when (rule.op) {
                                    2 -> numV > vals.average()
                                    3 -> numV < vals.average()
                                    else -> {
                                        val count = rule.v1.trim().removeSuffix("%").toDoubleOrNull() ?: 10.0
                                        val k = kotlin.math.ceil(if (rule.v2 == "%") count / 100 * vals.size else count)
                                            .toInt().coerceIn(1, vals.size)
                                        if (rule.op == 1) numV <= vals[k - 1] else numV >= vals[vals.size - k]
                                    }
                                }
                                if (hit) fill = rule.fill
                            }
                        }
                    }
                    if (fill != 0) cv.drawRect(x, y, x + wC, y + rh, Paint().apply { color = fill })
                    if (barColor != 0 && barTo > barFrom)
                        cv.drawRect(x + wC * barFrom, y + rh * 0.16f, x + wC * barTo, y + rh * 0.84f,
                            Paint().apply { color = barColor; alpha = 140 })
                    // Sparkline in the cell, behind any text.
                    s.sparklines.firstOrNull { it.r == r && it.c == c }?.let { sp ->
                        val vals = ArrayList<Double>()
                        for (rr in sp.r1..sp.r2) for (cc2 in sp.c1..sp.c2) if (vals.size < 500) vals += (s.value(rr, cc2) as? Double) ?: Double.NaN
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
                    val text = shownText(r, c)
                    if (icon >= 0) {
                        ink.typeface = Typeface.SANS_SERIF; ink.textSize = FONT; ink.textAlign = Paint.Align.LEFT
                        ink.color = listOf(0xFFC00000, 0xFFBF8F00, 0xFF2E7D32)[icon].toInt()
                        cv.drawText(if (iconCircles) "●" else if (iconFlags) "⚑" else listOf("▼", "●", "▲")[icon], x + 2f, y + rh / 2 + 3f, ink)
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
                        cv.save(); cv.clipRect(x, y, x + wC, y + rh)
                        if (f.rotation != 0) cv.rotate(if (f.rotation == 255) -90f else -f.rotation.toFloat(), x + wC / 2, y + rh / 2)
                        if (f.underline) ink.flags = ink.flags or Paint.UNDERLINE_TEXT_FLAG else ink.flags = ink.flags and Paint.UNDERLINE_TEXT_FLAG.inv()
                        lines.forEachIndexed { i, ln -> cv.drawText(ln, tx, top + lineH * (i + 1) - lineH * 0.25f, ink) }
                        cv.restore()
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
            end()
        }
        return n - 1
    }
}
