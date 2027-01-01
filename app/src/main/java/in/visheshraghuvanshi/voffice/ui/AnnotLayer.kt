package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.withClip
import documents.core.DrawItemRec
import `in`.visheshraghuvanshi.voffice.core.AnnotGroup
import `in`.visheshraghuvanshi.voffice.core.PdfAnnotOps
import `in`.visheshraghuvanshi.voffice.core.annotGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The annotations of one page as the viewer draws them, with the pictures of picture stamps by annotation index. */
class PageAnnots(val items: List<DrawItemRec>, val pictures: Map<Int, ImageBitmap>)

/** Reads what to draw over [page] of the PDF at [path], with the pictures of its picture stamps (call off the main thread). */
fun readPageAnnots(path: String, page: Int): PageAnnots {
    val items = PdfAnnotOps.display(path, page)
    val pics = items.filter { it.hasPicture }.mapNotNull { d ->
        runCatching { PdfAnnotOps.picture(path, page, d.index.toInt()) }.getOrNull()?.let { d.index.toInt() to it.asImageBitmap() }
    }.toMap()
    return PageAnnots(items, pics)
}

/**
 * Reads the annotations to draw over each page of the PDF at [path] (a private copy of the shown file), page by page as they come on
 * screen, and keeps them. Only [pages] (those that have drawable annotations) are read; one page is read at a time, because each read
 * parses the whole file.
 */
class AnnotPages(private val path: String, val pages: Set<Int>) {
    private val cache = ConcurrentHashMap<Int, PageAnnots>()
    private val one = Mutex()
    fun cached(page: Int): PageAnnots? = cache[page]
    suspend fun load(page: Int): PageAnnots? {
        if (page !in pages) return null
        cache[page]?.let { return it }
        return one.withLock {
            cache[page] ?: withContext(Dispatchers.IO) { runCatching { readPageAnnots(path, page) }.getOrNull() }?.also { cache[page] = it }
        }
    }

    companion object {
        /** Reads which pages have annotations the viewer draws itself (not text markup, which is drawn from its own list). */
        suspend fun open(path: String): AnnotPages? = withContext(Dispatchers.IO) {
            runCatching {
                val pages = PdfAnnotOps.list(path).filter { annotGroup(it.kind).let { g -> g != AnnotGroup.MARKUP && g != AnnotGroup.OTHER } }.map { it.page.toInt() }.toSet()
                if (pages.isEmpty()) null else AnnotPages(path, pages)
            }.getOrNull()
        }
    }
}

private fun rgbColor(rgb: UInt) = Color(0xFF000000.toInt() or (rgb.toInt() and 0xFFFFFF))

/** "NotApproved" -> "NOT APPROVED": the words of a standard stamp name, as the core draws them. */
internal fun stampCaption(label: String): String {
    val t = label.trim().ifEmpty { "Draft" }
    val spaced = if (' ' in t) t else t.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
    return spaced.uppercase()
}

/**
 * Draws [items] over a page that fills this scope (Android's page renderer leaves annotations out). Points are fractions of the page,
 * widths and font sizes fractions of its width, as the core's display list gives them.
 */
fun DrawScope.drawAnnots(items: List<DrawItemRec>, pictures: Map<Int, ImageBitmap> = emptyMap()) {
    for (a in items) drawAnnot(a, pictures[a.index.toInt()])
}

private fun DrawScope.drawAnnot(a: DrawItemRec, pic: ImageBitmap?) {
    val w = size.width; val h = size.height
    val col = rgbColor(a.rgb)
    // Geometry from a PDF can be huge or infinite: bound it to a small range round the page.
    fun frac(v: Float) = if (v.isFinite()) v.coerceIn(-2f, 3f) else 0f
    val swRaw = if (a.strokeWidth.isFinite()) a.strokeWidth.coerceIn(0f, 0.25f) else 0f
    val sw = (swRaw * w).coerceAtLeast(if (swRaw > 0f) 0.8f else 0f)
    val alpha = if (a.opacity.isFinite()) a.opacity.coerceIn(0f, 1f) else 1f
    if (alpha <= 0.001f) return
    // Transparent marks are drawn opaque into a layer that is then laid on at the mark's opacity, so crossing strokes do not darken.
    val layer = alpha < 0.999f
    if (layer) drawContext.canvas.saveLayer(Rect(0f, 0f, w, h), Paint().apply { this.alpha = alpha })
    fun pt(k: Int) = Offset(frac(a.points[k * 2]) * w, frac(a.points[k * 2 + 1]) * h)
    val n = a.points.size / 2
    val box = if (a.rect.size >= 4) Rect(frac(a.rect[0]) * w, frac(a.rect[1]) * h, frac(a.rect[2]) * w, frac(a.rect[3]) * h) else Rect.Zero
    val fill = if (a.fill >= 0) rgbColor(a.fill.toUInt()) else null
    when (a.kind) {
        "ink" -> {
            val lens = if (a.strokeLens.isEmpty()) listOf(n) else a.strokeLens.map { it.toInt() }
            var start = 0
            for (len in lens) {
                val end = (start + len).coerceAtMost(n)
                if (end - start == 1) {
                    val r = ((a.widths.getOrNull(start)?.let { if (it.isFinite()) it.coerceIn(0f, 0.25f) else 0f }?.times(w)) ?: sw).coerceAtLeast(0.8f) / 2f
                    drawCircle(col, r, pt(start))
                } else if (a.widths.size >= end) {
                    // Pen pressure: each piece of the line has the mean width of its two ends.
                    for (k in start + 1 until end) {
                        val ww = (((if (a.widths[k - 1].isFinite()) a.widths[k - 1].coerceIn(0f, 0.25f) else 0f) + (if (a.widths[k].isFinite()) a.widths[k].coerceIn(0f, 0.25f) else 0f)) / 2f * w).coerceAtLeast(0.8f)
                        drawLine(col, pt(k - 1), pt(k), ww, StrokeCap.Round)
                    }
                } else if (end - start > 1) {
                    val p = Path().apply { moveTo(pt(start).x, pt(start).y); for (k in start + 1 until end) lineTo(pt(k).x, pt(k).y) }
                    drawPath(p, col, style = Stroke(sw.coerceAtLeast(0.8f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                start = end
            }
        }
        "line", "polygon" -> if (n >= 2) {
            val p = Path().apply { moveTo(pt(0).x, pt(0).y); for (k in 1 until n) lineTo(pt(k).x, pt(k).y); if (a.kind == "polygon") close() }
            if (a.kind == "polygon" && fill != null) drawPath(p, fill)
            if (sw > 0f) drawPath(p, col, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (a.kind == "line") {
                if (a.arrowEnd) arrowHead(pt(n - 1), pt(n - 2), sw, col)
                if (a.arrowStart) arrowHead(pt(0), pt(1), sw, col)
            }
        }
        "rect", "ellipse" -> if (box.width > 0f && box.height > 0f) {
            val inner = box.deflate(sw / 2f).takeIf { it.width > 0f && it.height > 0f } ?: box
            if (a.kind == "rect") {
                fill?.let { drawRect(it, box.topLeft, box.size) }
                if (sw > 0f) drawRect(col, inner.topLeft, inner.size, style = Stroke(sw))
            } else {
                fill?.let { drawOval(it, box.topLeft, box.size) }
                if (sw > 0f) drawOval(col, inner.topLeft, inner.size, style = Stroke(sw))
            }
        }
        "text", "callout" -> {
            if (a.kind == "callout" && n >= 2) {
                val lw = sw.coerceAtLeast(0.8f)
                val p = Path().apply { moveTo(pt(0).x, pt(0).y); for (k in 1 until n) lineTo(pt(k).x, pt(k).y) }
                drawPath(p, col, style = Stroke(lw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (a.arrowStart) arrowHead(pt(0), pt(1), lw, col)
            }
            if (box.width > 0f && box.height > 0f) {
                fill?.let { drawRect(it, box.topLeft, box.size) }
                if (sw > 0f) drawRect(col, box.topLeft + Offset(sw / 2f, sw / 2f), Size(box.width - sw, box.height - sw), style = Stroke(sw))
                val fs = (if (a.fontSize > 0f && a.fontSize.isFinite()) a.fontSize.coerceAtMost(0.25f) else 12f / 595f) * w
                drawTextIn(a.text, box, fs, sw + fs * 0.17f, col, bold = false, centre = false)
            }
        }
        "stamp" -> if (box.width > 0f && box.height > 0f) {
            if (pic != null) drawImage(pic, IntOffset.Zero, IntSize(pic.width, pic.height), IntOffset(box.left.toInt(), box.top.toInt()),
                IntSize(box.width.toInt().coerceAtLeast(1), box.height.toInt().coerceAtLeast(1)))
            else {
                val bw = if (sw > 0f) sw.coerceAtMost(box.height / 4f) else (box.height * 0.06f).coerceAtLeast(1f)
                val r = (box.height * 0.2f).coerceAtMost(box.width / 2f)
                val inner = box.deflate(bw / 2f)
                fill?.let { drawRoundRect(it, inner.topLeft, inner.size, CornerRadius(r)) }
                drawRoundRect(col, inner.topLeft, inner.size, CornerRadius(r), style = Stroke(bw))
                drawStampText(stampCaption(a.text), box, bw, col)
            }
        }
        "note" -> {
            // A sticky note: a small coloured square with lines, at the note's place (its text is in the comments list).
            val s = minOf(maxOf(box.width, w * 0.03f), w * 0.05f)
            val tl = box.topLeft
            drawRoundRect(col, tl, Size(s, s), CornerRadius(s * 0.15f))
            drawRoundRect(Color(0x99000000), tl, Size(s, s), CornerRadius(s * 0.15f), style = Stroke((s * 0.05f).coerceAtLeast(0.8f)))
            for (k in 1..3) drawLine(Color(0x99000000), tl + Offset(s * 0.2f, s * 0.22f * k + s * 0.05f), tl + Offset(s * 0.8f, s * 0.22f * k + s * 0.05f), (s * 0.06f).coerceAtLeast(0.8f))
        }
    }
    if (layer) drawContext.canvas.restore()
}

/** An open arrow head at [tip], pointing away from [from]. */
private fun DrawScope.arrowHead(tip: Offset, from: Offset, sw: Float, col: Color) {
    val ang = atan2(tip.y - from.y, tip.x - from.x)
    val len = (sw * 3f + size.width * 0.007f).coerceAtMost(size.width * 0.1f)
    for (d in floatArrayOf(0.5f, -0.5f)) {
        val e = Offset(tip.x - len * cos(ang + d), tip.y - len * sin(ang + d))
        drawLine(col, tip, e, sw.coerceAtLeast(0.8f), StrokeCap.Round)
    }
}

private fun DrawScope.drawTextIn(text: String, box: Rect, fontPx: Float, pad: Float, col: Color, bold: Boolean, centre: Boolean) {
    if (text.isBlank() || fontPx <= 0.5f) return
    val tp = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(255, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt())
        textSize = fontPx; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.SANS_SERIF
    }
    val width = (box.width - pad * 2).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width).setAlignment(if (centre) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false).build()
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        nc.withClip(box.left, box.top, box.right, box.bottom) {
            nc.translate(box.left + pad, box.top + pad)
            layout.draw(nc)
        }
    }
}

private fun DrawScope.drawStampText(text: String, box: Rect, bw: Float, col: Color) {
    val tp = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(255, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt())
        typeface = Typeface.DEFAULT_BOLD; textSize = 100f
    }
    val tw = (tp.measureText(text) / 100f).coerceAtLeast(0.1f)
    val size = minOf((box.height - 2f * bw) * 0.62f, (box.width - 3f * bw - box.height * 0.25f) / tw).coerceAtLeast(1f)
    tp.textSize = size
    drawIntoCanvas { c ->
        val x = box.center.x - tp.measureText(text) / 2f
        val y = box.center.y + size * 0.36f
        c.nativeCanvas.drawText(text, x, y, tp)
    }
}
