package `in`.visheshraghuvanshi.voffice.office

import `in`.visheshraghuvanshi.voffice.core.quietly
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

// Android drawing of slides (the slide model, readers and writers are in the shared module).

private fun luminance(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0

/**
 * Draws a preset shape as a small icon (the Shape menu): the same outline a slide shows, filled in [color]; lines, connectors and
 * the stroke-only parts of a shape (an arc, a bracket) are drawn as lines.
 */
fun Pptx.drawShape(c: Canvas, geom: String, l: Float, t: Float, w: Float, h: Float, p: Paint) {
    val o = Outlines.get(geom, w, h, emptyList()) ?: return drawGeom(c, geom, l, t, w, h, p)
    val fillP = Paint(p).apply { style = Paint.Style.FILL }
    val lineP = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(1.5f, minOf(w, h) / 12f); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    c.save(); c.translate(l, t)
    for (part in o.parts) {
        if (part.fill && !o.open) c.drawPath(part.path, fillP)
        if (part.stroke && (o.open || !part.fill)) c.drawPath(part.path, lineP)
    }
    c.restore()
}

/**
 * Preset outlines from the Rust geometry engine (rust/core/src/slides/geom.rs) as Android paths, cached by preset, size and adjust
 * values: a slide is drawn again and again at the same size, so each outline is built once. When the native library cannot be
 * used, [get] returns null and the hand-written [drawGeom] is drawn instead.
 */
internal object Outlines {
    class Part(val path: Path, val fill: Boolean, val stroke: Boolean, val shade: Int)
    /** [ends]: the start tip and the point it comes from, then the end tip and its point (for arrow heads); null when not a line. */
    class Shape(val parts: List<Part>, val open: Boolean, val ends: FloatArray?)
    @Volatile private var broken = false
    private val cache = object : LinkedHashMap<String, Shape>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Shape>?) = size > 600
    }

    fun get(name: String, w: Float, h: Float, adj: List<Float>): Shape? {
        if (broken) return null
        val key = buildString { append(name).append('|').append((w * 10).toInt()).append('|').append((h * 10).toInt()); adj.forEach { append('|').append(it) } }
        synchronized(cache) { cache[key]?.let { return it } }
        val o = try { documents.core.slideShapeOutline(name, w, h, adj) } catch (e: Throwable) { broken = true; return null }
        val shape = Shape(o.paths.map { Part(pathOf(it.cmds), it.fill, it.stroke, it.shade.toInt()) }, o.open, if (o.open) ends(o.paths) else null)
        synchronized(cache) { cache[key] = shape }
        return shape
    }

    fun pathOf(cmds: List<documents.core.SlidePathCmd>): Path {
        val path = Path()
        for (cmd in cmds) { val q = cmd.p
            when (cmd.op.toInt()) {
                0 -> path.moveTo(q[0], q[1]); 1 -> path.lineTo(q[0], q[1]); 2 -> path.cubicTo(q[0], q[1], q[2], q[3], q[4], q[5])
                3 -> path.quadTo(q[0], q[1], q[2], q[3]); 4 -> path.close()
            }
        }
        return path
    }

    /** The two ends of the first stroked part, each with the point its line comes from (a curve's control point). */
    private fun ends(paths: List<documents.core.SlideSubPath>): FloatArray? {
        val cmds = paths.firstOrNull { it.stroke }?.cmds?.filter { it.op.toInt() != 4 } ?: return null
        if (cmds.size < 2) return null
        fun end(c: documents.core.SlidePathCmd) = c.p.takeLast(2)
        val s = end(cmds[0]); val s2 = cmds[1].p.take(2)
        val e = end(cmds.last()); val last = cmds.last().p; val e2 = if (last.size >= 4) last.subList(last.size - 4, last.size - 2) else end(cmds[cmds.size - 2])
        return floatArrayOf(s[0], s[1], s2[0], s2[1], e[0], e[1], e2[0], e2[1])
    }
}

/** DrawingML's darker and lighter fills (a cube's side, a can's top). */
private fun shaded(c: Int, shade: Int): Int = when {
    shade < 0 -> Color.argb(Color.alpha(c), (Color.red(c) * 0.6f).toInt(), (Color.green(c) * 0.6f).toInt(), (Color.blue(c) * 0.6f).toInt())
    shade > 0 -> Color.argb(Color.alpha(c), Color.red(c) + ((255 - Color.red(c)) * 0.4f).toInt(), Color.green(c) + ((255 - Color.green(c)) * 0.4f).toInt(), Color.blue(c) + ((255 - Color.blue(c)) * 0.4f).toInt())
    else -> c
}

/**
 * The geometry of [sh] in its box: the parts of its preset outline filled with [fill] and stroked with [line] (each null: not
 * drawn), mirrored by its flips, with arrow heads on a line's ends. Falls back to [drawGeom] without the native library.
 */
private fun drawOutline(c: Canvas, sh: SShape, l: Float, t: Float, w: Float, h: Float, fill: Paint?, line: Paint?) {
    val o = Outlines.get(sh.geom, w, h, sh.adj)
    if (o == null) { fill?.let { drawGeom(c, sh.geom, l, t, w, h, it) }; line?.let { drawGeom(c, sh.geom, l, t, w, h, it) }; return }
    c.save(); c.translate(l, t)
    if (sh.flipH || sh.flipV) c.scale(if (sh.flipH) -1f else 1f, if (sh.flipV) -1f else 1f, w / 2, h / 2)
    // a gradient is laid out on the slide (see fillPaint); the canvas is now in the box's own units
    val grad = fill?.shader
    grad?.setLocalMatrix(Matrix().apply { setTranslate(-l, -t) })
    val base = fill?.color
    for (part in o.parts) {
        if (fill != null && base != null && part.fill && !o.open) { fill.color = shaded(base, part.shade); c.drawPath(part.path, fill) }
        if (line != null && part.stroke) c.drawPath(part.path, line)
    }
    if (fill != null && base != null) fill.color = base
    val e = o.ends
    if (line != null && e != null && (sh.head > 0 || sh.tail > 0)) quietly {
        val headP = Paint(line).apply { style = Paint.Style.FILL }
        for ((kind, at) in listOf(sh.head to 0, sh.tail to 4)) if (kind > 0) {
            val a = documents.core.slideArrowHead(kind.toUByte(), e[at + 2], e[at + 3], e[at], e[at + 1], line.strokeWidth)
            val p = Outlines.pathOf(a.cmds)
            if (a.fill) c.drawPath(p, headP)
            if (a.stroke) c.drawPath(p, line)
        }
    }
    grad?.setLocalMatrix(null)
    c.restore()
}

private fun drawGeom(c: Canvas, geom: String, l: Float, t: Float, w: Float, h: Float, p: Paint) {
        val r = l + w; val b = t + h
        fun poly(vararg pts: Float) { val path = Path(); path.moveTo(pts[0], pts[1]); var i = 2; while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }; path.close(); c.drawPath(path, p) }
        when (geom) {
            "line" -> if (p.style != Paint.Style.FILL) c.drawLine(l, t, r, b, p)
            "lineInv" -> if (p.style != Paint.Style.FILL) c.drawLine(l, b, r, t, p)
            "ellipse" -> c.drawOval(RectF(l, t, r, b), p)
            "roundRect" -> { val rad = minOf(w, h) * 0.16f; c.drawRoundRect(RectF(l, t, r, b), rad, rad, p) }
            "triangle" -> poly(l + w / 2, t, r, b, l, b)
            "rightArrow" -> poly(l, t + h * 0.3f, l + w * 0.6f, t + h * 0.3f, l + w * 0.6f, t, r, t + h / 2, l + w * 0.6f, b, l + w * 0.6f, t + h * 0.7f, l, t + h * 0.7f)
            "star5" -> {
                val pts = FloatArray(20); val cx = l + w / 2; val cy = t + h / 2
                for (k in 0 until 10) { val ang = Math.toRadians(-90.0 + k * 36.0); val f = if (k % 2 == 0) 1f else 0.4f
                    pts[k * 2] = cx + (w / 2) * f * Math.cos(ang).toFloat(); pts[k * 2 + 1] = cy + (h / 2) * f * Math.sin(ang).toFloat() }
                poly(*pts)
            }
            "diamond" -> poly(l + w / 2, t, r, t + h / 2, l + w / 2, b, l, t + h / 2)
            "pentagon" -> poly(l + w / 2, t, r, t + h * 0.38f, l + w * 0.81f, b, l + w * 0.19f, b, l, t + h * 0.38f)
            "hexagon" -> poly(l + w * 0.25f, t, l + w * 0.75f, t, r, t + h / 2, l + w * 0.75f, b, l + w * 0.25f, b, l, t + h / 2)
            "octagon" -> { val a = 0.29f; poly(l + w * a, t, r - w * a, t, r, t + h * a, r, b - h * a, r - w * a, b, l + w * a, b, l, b - h * a, l, t + h * a) }
            "parallelogram" -> poly(l + w * 0.25f, t, r, t, r - w * 0.25f, b, l, b)
            "leftArrow" -> poly(r, t + h * 0.3f, l + w * 0.4f, t + h * 0.3f, l + w * 0.4f, t, l, t + h / 2, l + w * 0.4f, b, l + w * 0.4f, t + h * 0.7f, r, t + h * 0.7f)
            "upArrow" -> poly(l + w * 0.3f, b, l + w * 0.3f, t + h * 0.4f, l, t + h * 0.4f, l + w / 2, t, r, t + h * 0.4f, l + w * 0.7f, t + h * 0.4f, l + w * 0.7f, b)
            "downArrow" -> poly(l + w * 0.3f, t, l + w * 0.3f, t + h * 0.6f, l, t + h * 0.6f, l + w / 2, b, r, t + h * 0.6f, l + w * 0.7f, t + h * 0.6f, l + w * 0.7f, t)
            "chevron" -> poly(l, t, r - w * 0.3f, t, r, t + h / 2, r - w * 0.3f, b, l, b, l + w * 0.3f, t + h / 2)
            "plus" -> { val a = 0.3f; poly(l + w * a, t, r - w * a, t, r - w * a, t + h * a, r, t + h * a, r, b - h * a, r - w * a, b - h * a, r - w * a, b, l + w * a, b, l + w * a, b - h * a, l, b - h * a, l, t + h * a, l + w * a, t + h * a) }
            "wedgeRectCallout" -> poly(l, t, r, t, r, t + h * 0.78f, l + w * 0.42f, t + h * 0.78f, l + w * 0.2f, b, l + w * 0.25f, t + h * 0.78f, l, t + h * 0.78f)
            "heart" -> {
                val path = Path(); path.moveTo(l + w / 2, t + h * 0.28f)
                path.cubicTo(l + w * 0.5f, t - h * 0.05f, l - w * 0.05f, t, l + w * 0.02f, t + h * 0.38f)
                path.cubicTo(l + w * 0.08f, t + h * 0.65f, l + w * 0.4f, t + h * 0.8f, l + w / 2, b)
                path.cubicTo(l + w * 0.6f, t + h * 0.8f, l + w * 0.92f, t + h * 0.65f, r - w * 0.02f, t + h * 0.38f)
                path.cubicTo(r + w * 0.05f, t, l + w * 0.5f, t - h * 0.05f, l + w / 2, t + h * 0.28f)
                path.close(); c.drawPath(path, p)
            }
            else -> c.drawRect(l, t, r, b, p)
        }
    }

/** What a layer of the slide show draws of its shapes: all but the paragraphs [skip], or nothing but the paragraph [only] ([SLine.at]). */
class ShapePart(val skip: Set<Int> = emptySet(), val only: Int? = null)

/** Where the paragraph [at] of [sh] stands, in fractions of the slide (null: it has no words). */
fun Pptx.paragraphBox(sh: SShape, at: Int, w: Float, h: Float, wPt: Float): RectF? {
    val l = sh.x * w; val bw = sh.w * w
    var box: RectF? = null
    for (p in textPlaces(sh, l, sh.y * h, bw, sh.h * h, w / wPt, false)) if (sh.lines[p.line].at == at) {
        val r = RectF(minOf(l, p.x), p.y, maxOf(l + bw, p.x + p.layout.width), p.y + p.layout.height)
        box?.union(r) ?: run { box = r }
    }
    return box?.let { RectF(it.left / w, it.top / h, it.right / w, it.bottom / h) }
}

/** [frames]: pictures to draw in place of some of the slide's pictures (the frame on show of an animated GIF). [part]: what to draw of the shapes. */
fun Pptx.draw(c: Canvas, s: SlideM, w: Float, h: Float, wPt: Float, frames: Map<Picture, android.graphics.Bitmap>? = null, part: ShapePart = ShapePart()) {
        val bg = s.bg ?: Color.WHITE
        if (!s.layer) c.drawColor(bg)   // a layer is drawn over its slide: only the shapes, text coloured for the slide's background
        val dark = luminance(bg) < 0.4
        val k = w / wPt
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
        val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (1.2f * k).coerceAtLeast(1f) }
        for (sh in s.shapes) {
            val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
            c.save()
            if (sh.rotation != 0f) c.rotate(sh.rotation, l + bw / 2, t + bh / 2)
            val darkText = sh.fill?.let { luminance(it) < 0.4 } ?: dark
            if (part.only != null) { drawText(c, sh, l, t, bw, bh, k, darkText, part); c.restore(); continue }
            sh.look?.shadow?.let { drawShadow(c, sh, it, l, t, bw, bh, k) }
            val hasFill = fillPaint(fillP, sh, l, t, bw, bh)
            val hasLine = sh.table == null && linePaint(lineP, sh, k)
            val img = sh.image
            if (img == null) { if (hasFill || hasLine) drawOutline(c, sh, l, t, bw, bh, if (hasFill) fillP else null, if (hasLine) lineP else null) }
            else {   // a picture sits between its shape's fill and its outline
                if (hasFill) drawOutline(c, sh, l, t, bw, bh, fillP, null)
                if (sh.opacity > 0f) drawPicture(c, sh, img, l, t, bw, bh, frames)
                if (hasLine) drawOutline(c, sh, l, t, bw, bh, null, lineP)
            }
            sh.table?.let { drawTable(c, it, l, t, bw, bh, k, sh.line ?: 0xFF333333.toInt(), dark, sh.tableFill) }
            sh.chart?.let { drawChart(c, it, l, t, bw, bh, k, dark) }
            if (sh.lines.isNotEmpty()) drawText(c, sh, l, t, bw, bh, k, darkText, part)
            c.restore()
        }
    }

/**
 * A picture in its box: cropped as the file says (a negative crop leaves a gap), cut to the shape's outline (a circle, a rounded
 * box, the shape's own outline), mirrored, and as opaque as the file says.
 */
private fun drawPicture(c: Canvas, sh: SShape, img: Picture, l: Float, t: Float, bw: Float, bh: Float, frames: Map<Picture, Bitmap>?) {
    val cr = sh.crop
    // The part of the picture that fills the box, in fractions of the picture.
    val fx0 = cr?.left ?: 0f; val fx1 = 1f - (cr?.right ?: 0f); val fy0 = cr?.top ?: 0f; val fy1 = 1f - (cr?.bottom ?: 0f)
    if (fx1 - fx0 <= 0.001f || fy1 - fy0 <= 0.001f || bw <= 0f || bh <= 0f) return
    val px = maxOf(bw / (fx1 - fx0), bh / (fy1 - fy0)).toInt()
    val bmp = frames?.get(img) ?: AndroidPictures.bitmap(img, px) ?: return
    val u0 = fx0.coerceAtLeast(0f); val u1 = fx1.coerceAtMost(1f); val v0 = fy0.coerceAtLeast(0f); val v1 = fy1.coerceAtMost(1f)
    if (u1 <= u0 || v1 <= v0) return
    val src = Rect((u0 * bmp.width).toInt(), (v0 * bmp.height).toInt(), (u1 * bmp.width).toInt().coerceAtLeast((u0 * bmp.width).toInt() + 1),
        (v1 * bmp.height).toInt().coerceAtLeast((v0 * bmp.height).toInt() + 1))
    val sx = bw / (fx1 - fx0); val sy = bh / (fy1 - fy0)
    val dst = RectF(l + (u0 - fx0) * sx, t + (v0 - fy0) * sy, l + (u1 - fx0) * sx, t + (v1 - fy0) * sy)
    c.save()
    if (sh.flipH || sh.flipV) c.scale(if (sh.flipH) -1f else 1f, if (sh.flipV) -1f else 1f, l + bw / 2, t + bh / 2)
    if (sh.geom != "rect") Outlines.get(sh.geom, bw, bh, sh.adj)?.let { o ->
        val clip = Path(); o.parts.filter { it.fill }.forEach { clip.addPath(it.path) }
        if (!clip.isEmpty && !o.open) { clip.offset(l, t); c.clipPath(clip) }
    }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { alpha = (sh.opacity.coerceIn(0f, 1f) * 255).toInt() }
    c.drawBitmap(bmp, src, dst, paint)
    c.restore()
}

/** The Android family closest to a font named in a file: serif and monospace faces map to those, the rest to sans. */
private fun familyOf(font: String?): Typeface {
    val f = font?.lowercase() ?: return Typeface.SANS_SERIF
    return when {
        listOf("times", "georgia", "garamond", "cambria", "serif", "book antiqua", "palatino", "baskerville").any { it in f } && "sans" !in f -> Typeface.SERIF
        listOf("courier", "mono", "consolas", "menlo").any { it in f } -> Typeface.MONOSPACE
        else -> Typeface.SANS_SERIF
    }
}

/** A paragraph laid out in its shape: the number of its line in [SShape.lines], and its top left corner. */
private class TextPlace(val line: Int, val layout: StaticLayout, val x: Float, val y: Float)

private fun textPlaces(sh: SShape, l: Float, t: Float, bw: Float, bh: Float, k: Float, dark: Boolean): List<TextPlace> {
        // The file's insets (PowerPoint's defaults when it gives none).
        val ins = sh.insets.takeIf { it.size == 4 }
        val insL = (ins?.get(0) ?: 7.2f) * k; val insT = (ins?.get(1) ?: 3.6f) * k; val insR = (ins?.get(2) ?: 7.2f) * k; val insB = (ins?.get(3) ?: 3.6f) * k
        val insetX = insL; val insetY = insT
        val innerW = bw - insL - insR
        // PowerPoint shrinks text only when the file asks for it ("shrink text on overflow"); text with no autofit, or in a box that
        // grows, keeps its size and runs over the box. Files that do not say (-1) are shrunk to fit, as before.
        val shrink = sh.textFit == -1 || sh.textFit == 1
        var scale = 1f
        var layouts: List<Triple<StaticLayout, Float, Float>> = emptyList()   // layout, gap after, x indent
        var total = 0f
        for (attempt in 0 until 10) {   // shrink to fit, like PowerPoint's "shrink text on overflow"
            layouts = sh.lines.map { ln ->
                val size = (ln.sizePt * k * scale).coerceAtLeast(2f)
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    color = ln.color ?: if (dark) Color.WHITE else 0xFF111111.toInt()
                    typeface = Typeface.create(familyOf(ln.font), when { ln.bold && ln.italic -> Typeface.BOLD_ITALIC; ln.bold -> Typeface.BOLD; ln.italic -> Typeface.ITALIC; else -> Typeface.NORMAL })
                    isUnderlineText = ln.underline
                }
                val indent = ln.level * 27f * k * scale + if (ln.bullet) size * 1.1f else 0f
                val align = when (if (ln.align >= 0) ln.align else if (sh.center) 1 else 0) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
                val inner = (innerW - indent).toInt().coerceAtLeast(8)
                // wrap="none": each paragraph on one line, as wide as it needs; it stays placed by its alignment in the box.
                val width = if (sh.wrap) inner else maxOf(inner, ln.text.split('\n').maxOf { kotlin.math.ceil(Layout.getDesiredWidth(it, tp)).toInt() } + 1)
                val lay = StaticLayout.Builder.obtain(ln.text, 0, ln.text.length, tp, width).setAlignment(align).setLineSpacing(0f, 0.95f * ln.spacing).setIncludePad(false).build()
                val shift = if (width <= inner) 0f else when (align) { Layout.Alignment.ALIGN_CENTER -> -(width - inner) / 2f; Layout.Alignment.ALIGN_OPPOSITE -> -(width - inner).toFloat(); else -> 0f }
                // The gap after a paragraph: the file's space after it and before the next (a fixed gap when it does not say).
                val next = sh.lines.getOrNull(sh.lines.indexOf(ln) + 1)
                val gap = if (ln.spaceAfter < 0f && (next == null || next.spaceBefore < 0f)) size * 0.3f
                    else (ln.spaceAfter.coerceAtLeast(0f) + (next?.spaceBefore ?: 0f).coerceAtLeast(0f)) * k * scale
                // Line spacing also sets the height of a paragraph's last line (StaticLayout leaves it out).
                val last = lay.lineCount - 1
                val lastH = (lay.getLineBottom(last) - lay.getLineTop(last)).toFloat()
                Triple(lay, gap + (0.95f * ln.spacing - 1f) * lastH, indent + shift)
            }
            total = layouts.sumOf { (it.first.height + it.second).toDouble() }.toFloat() - (layouts.lastOrNull()?.second ?: 0f)
            if (!shrink || total <= bh - insT - insB) break
            scale *= 0.9f
        }
        val anchor = if (sh.anchor >= 0) sh.anchor else if (sh.center) 1 else 0
        var y = when (anchor) { 1 -> t + insT + (bh - insT - insB - total) / 2f; 2 -> t + bh - insB - total; else -> t + insT }
        return layouts.mapIndexed { i, (lay, gap, indent) -> TextPlace(i, lay, l + insetX + indent, y).also { y += lay.height + gap } }
}

/**
 * One paragraph that comes in, or goes, by word or by letter: each run of its text that is on its way is drawn on its own, moved, grown
 * and faded about its own middle. Laid out once for a layer of [w] x [h] pixels.
 */
class PieceText private constructor(private val sh: SShape, private val place: TextPlace, private val l: Float, private val t: Float, private val w: Float, private val h: Float) {
    private val paths = HashMap<Long, Path>()
    /** The text with the lines that a run is not on left clear: high letters of the next line reach into the box of a line. */
    private val text = android.text.SpannableString(sh.lines[place.line].text)
    private val clear = List(2) { android.text.style.ForegroundColorSpan(Color.TRANSPARENT) }
    private val lay = place.layout.let { StaticLayout.Builder.obtain(text, 0, text.length, it.paint, it.width).setAlignment(it.alignment).setLineSpacing(it.spacingAdd, it.spacingMultiplier).setIncludePad(false).build() }
    private fun onlyLinesOf(from: Int, to: Int) {
        text.setSpan(clear[0], 0, lay.getLineStart(lay.getLineForOffset(from)), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(clear[1], lay.getLineEnd(lay.getLineForOffset((to - 1).coerceAtLeast(from))), text.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    private fun path(from: Int, to: Int): Path = paths.getOrPut(from.toLong() shl 32 or to.toLong()) { Path().also { lay.getSelectionPath(from, to, it) } }

    fun draw(c: Canvas, runs: List<documents.core.SlideRun>) {
        c.save()
        if (sh.rotation != 0f) c.rotate(sh.rotation, l + sh.w * w / 2, t + sh.h * h / 2)
        for ((i, r) in runs.withIndex()) {
            val s = r.state
            if (!s.visible || s.opacity <= 0f) continue
            val from = r.from.toInt().coerceIn(0, text.length); val to = r.to.toInt().coerceIn(from, text.length)
            // The spaces after a word are not in its box.
            val end = (from + text.substring(from, to).trimEnd().length).coerceAtLeast(minOf(from + 1, to))
            val moves = s.dx != 0f || s.dy != 0f || s.scale != 1f || s.rotationDeg != 0f || s.opacity < 1f || s.wedge < 1f || s.clipL > 0f || s.clipT > 0f || s.clipR < 1f || s.clipB < 1f
            onlyLinesOf(from, to)
            c.save(); c.translate(place.x, place.y)
            if (!moves) {
                if (i == 0) drawBullet(c, sh.lines[place.line], lay, 0f, 0f)
                if (to - from < text.length) c.clipPath(path(from, to))
                lay.draw(c)
            } else {
                val shape = path(from, end)
                val b = RectF().also { shape.computeBounds(it, true) }
                c.translate(s.dx * w, s.dy * h)
                c.rotate(s.rotationDeg, b.centerX(), b.centerY()); c.scale(s.scale, s.scale, b.centerX(), b.centerY())
                if (s.wedge < 1f) {
                    val r2 = maxOf(b.width(), b.height())
                    c.clipPath(Path().apply { moveTo(b.centerX(), b.centerY()); arcTo(RectF(b.centerX() - r2, b.centerY() - r2, b.centerX() + r2, b.centerY() + r2), -90f, 360f * s.wedge.coerceIn(0.001f, 0.999f)); close() })
                }
                if (s.clipL > 0f || s.clipT > 0f || s.clipR < 1f || s.clipB < 1f)
                    c.clipRect(b.left + s.clipL * b.width(), b.top + s.clipT * b.height(), b.left + s.clipR * b.width(), b.top + s.clipB * b.height())
                val room = lay.paint.textSize * 2
                if (s.opacity < 1f) c.saveLayerAlpha(b.left - room, b.top - room, b.right + room, b.bottom + room, (s.opacity * 255).toInt())
                if (i == 0) drawBullet(c, sh.lines[place.line], lay, 0f, 0f)
                c.clipPath(shape)
                lay.draw(c)
                if (s.opacity < 1f) c.restore()
            }
            c.restore()
        }
        c.restore()
    }

    companion object {
        /** The paragraph [at] of the layer [s] (null: it has no words). */
        fun of(s: SlideM, at: Int, w: Float, h: Float, wPt: Float): PieceText? {
            val dark = luminance(s.bg ?: Color.WHITE) < 0.4
            for (sh in s.shapes) {
                val l = sh.x * w; val t = sh.y * h
                val place = textPlaces(sh, l, t, sh.w * w, sh.h * h, w / wPt, sh.fill?.let { luminance(it) < 0.4 } ?: dark).firstOrNull { sh.lines[it.line].at == at } ?: continue
                return PieceText(sh, place, l, t, w, h)
            }
            return null
        }
    }
}

/** The bullet of a paragraph laid out at ([x], [y]), before its first line. */
private fun drawBullet(c: Canvas, ln: SLine, lay: StaticLayout, x: Float, y: Float) {
    if (!ln.bullet) return
    val bp = TextPaint(lay.paint).apply { isUnderlineText = false }
    c.drawText(ln.bulletChar, x - lay.paint.textSize * 1.1f + lay.getLineLeft(0), y - lay.paint.ascent(), bp)
}

private fun drawText(c: Canvas, sh: SShape, l: Float, t: Float, bw: Float, bh: Float, k: Float, dark: Boolean, part: ShapePart) {
        for (p in textPlaces(sh, l, t, bw, bh, k, dark)) {
            val lay = p.layout; val ln = sh.lines[p.line]
            if (if (part.only != null) ln.at != part.only else ln.at in part.skip) continue
            drawBullet(c, ln, lay, p.x, p.y)
            c.save(); c.translate(p.x, p.y); lay.draw(c); c.restore()
        }
    }

private fun drawTable(c: Canvas, rows: List<List<String>>, l: Float, t: Float, bw: Float, bh: Float, k: Float, line: Int, dark: Boolean, fills: List<List<Int?>>? = null) {
        val nCols = rows.maxOf { it.size }.coerceAtLeast(1)
        val cw = bw / nCols; val rh = bh / rows.size
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = k.coerceAtLeast(1f); color = line }
        val cellP = Paint()
        if (fills == null) { cellP.color = if (dark) 0x33FFFFFF else 0x14000000; c.drawRect(l, t, l + bw, t + rh, cellP) }
        val size = (rh * 0.45f).coerceAtMost(18f * k)
        rows.forEachIndexed { r, cells ->
            cells.forEachIndexed { ci, txt ->
                val f = fills?.getOrNull(r)?.getOrNull(ci)
                if (f != null) { cellP.color = f; c.drawRect(l + ci * cw, t + r * rh, l + (ci + 1) * cw, t + (r + 1) * rh, cellP) }
                val onDark = f?.let { luminance(it) < 0.55 } ?: dark
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = if (onDark) Color.WHITE else 0xFF111111.toInt(); typeface = if (r == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
                val shown = android.text.TextUtils.ellipsize(txt.replace('\n', ' '), tp, cw - 8 * k, android.text.TextUtils.TruncateAt.END).toString()
                c.drawText(shown, l + ci * cw + 5 * k, t + r * rh + rh / 2 - (tp.ascent() + tp.descent()) / 2, tp)
            }
        }
        for (r in 0..rows.size) c.drawLine(l, t + r * rh, l + bw, t + r * rh, grid)
        for (ci in 0..nCols) c.drawLine(l + ci * cw, t, l + ci * cw, t + bh, grid)
    }

    private val chartColors = intArrayOf(0xFF4472C4.toInt(), 0xFFED7D31.toInt(), 0xFFA5A5A5.toInt(), 0xFFFFC000.toInt(), 0xFF5B9BD5.toInt(), 0xFF70AD47.toInt())

private fun drawChart(c: Canvas, ch: SChart, l: Float, t: Float, bw: Float, bh: Float, k: Float, dark: Boolean) {
        val ink = if (dark) Color.WHITE else 0xFF333333.toInt()
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (bh * 0.05f).coerceIn(6f * k, 14f * k); color = ink }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var top = t + bh * 0.06f
        if (ch.title.isNotBlank()) { tp.textAlign = Paint.Align.CENTER; c.drawText(ch.title, l + bw / 2, top + tp.textSize, tp); tp.textAlign = Paint.Align.LEFT; top += tp.textSize * 1.6f }
        val n = ch.categories.size.coerceAtLeast(ch.series.maxOfOrNull { it.second.size } ?: 0)
        if (n == 0) return
        if (ch.kind == 3) {   // pie of the first series
            val vals = ch.series.first().second; val sum = vals.sumOf { maxOf(it, 0.0) }.takeIf { it > 0 } ?: return
            val d = minOf(bw, bh - (top - t)) * 0.8f; val cx = l + bw / 2; val cy = top + (bh - (top - t)) / 2
            var a = -90f
            vals.forEachIndexed { i, v -> val sw = (maxOf(v, 0.0) / sum * 360).toFloat(); p.color = chartColors[i % chartColors.size]; c.drawArc(RectF(cx - d / 2, cy - d / 2, cx + d / 2, cy + d / 2), a, sw, true, p); a += sw }
            return
        }
        val axisL = l + bw * 0.1f; val axisB = t + bh * 0.86f; val axisR = l + bw * 0.97f
        val all = ch.series.flatMap { it.second }; val max = (all.maxOrNull() ?: 1.0).coerceAtLeast(0.0); val min = (all.minOrNull() ?: 0.0).coerceAtMost(0.0)
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        fun yOf(v: Double) = axisB - ((v - min) / range * (axisB - top)).toFloat()
        p.color = ink; p.strokeWidth = k.coerceAtLeast(1f)
        c.drawLine(axisL, axisB, axisR, axisB, p); c.drawLine(axisL, top, axisL, axisB, p)
        tp.textAlign = Paint.Align.RIGHT; c.drawText(fmtAxis(max), axisL - 3 * k, top + tp.textSize / 2, tp); c.drawText(fmtAxis(min), axisL - 3 * k, axisB, tp)
        val slot = (axisR - axisL) / n
        tp.textAlign = Paint.Align.CENTER
        ch.categories.forEachIndexed { i, cat -> c.drawText(android.text.TextUtils.ellipsize(cat, tp, slot * 0.95f, android.text.TextUtils.TruncateAt.END).toString(), axisL + slot * (i + 0.5f), axisB + tp.textSize * 1.3f, tp) }
        tp.textAlign = Paint.Align.LEFT
        if (ch.kind == 2) {
            ch.series.forEachIndexed { si, (_, vals) ->
                p.color = chartColors[si % chartColors.size]; p.strokeWidth = 2.5f * k; p.style = Paint.Style.STROKE
                val path = Path(); vals.forEachIndexed { i, v -> val x = axisL + slot * (i + 0.5f); if (i == 0) path.moveTo(x, yOf(v)) else path.lineTo(x, yOf(v)) }
                c.drawPath(path, p); p.style = Paint.Style.FILL
            }
        } else {
            val bars = ch.series.size; val bwid = slot * 0.7f / bars
            ch.series.forEachIndexed { si, (_, vals) ->
                p.color = chartColors[si % chartColors.size]
                vals.forEachIndexed { i, v -> val x = axisL + slot * i + slot * 0.15f + si * bwid; c.drawRect(x, minOf(yOf(v), yOf(0.0)), x + bwid * 0.92f, maxOf(yOf(v), yOf(0.0)), p) }
            }
        }
    }

private fun fmtAxis(v: Double) = if (v == Math.floor(v) && Math.abs(v) < 1e9) v.toLong().toString() else "%.1f".format(v)

/**
 * How a deck is exported as a PDF. [pages]: slide indexes to include (null: every slide, hidden ones too).
 * [perPage]: 1 = one slide per page at slide size; 2, 3, 4 or 6 = handouts on A4 portrait (3 puts ruled
 * notes lines beside each slide when [notesLines]); [notesPages]: one A4 page per slide, the slide over
 * its speaker notes. [grayscale] prints in black and white.
 */
class SlidePdfOptions(
    val pages: List<Int>? = null,
    val perPage: Int = 1,
    val grayscale: Boolean = false,
    val notesLines: Boolean = true,
    val notesPages: Boolean = false,
)

fun Pptx.exportPdf(deck: Deck, out: OutputStream) = exportPdf(deck, out, SlidePdfOptions())

fun Pptx.exportPdf(deck: Deck, out: OutputStream, opt: SlidePdfOptions) {
        val pages = (opt.pages ?: deck.slides.indices.toList()).filter { it in deck.slides.indices }
            .ifEmpty { deck.slides.indices.toList() }
        val pdf = PdfDocument()
        try {
            when {
                opt.notesPages -> pages.forEachIndexed { n, i -> notesPage(pdf, deck, i, n + 1, opt.grayscale) }
                opt.perPage > 1 -> handoutPages(pdf, deck, pages, opt)
                else -> pages.forEachIndexed { n, i ->
                    val s = deck.slides[i]
                    val pg = pdf.startPage(PdfDocument.PageInfo.Builder(
                        deck.wPt.toInt().coerceAtLeast(1), deck.hPt.toInt().coerceAtLeast(1), n + 1).create())
                    if (opt.grayscale) drawSlideBitmap(pg.canvas, deck, s, RectF(0f, 0f, deck.wPt, deck.hPt), grayscale = true)
                    else draw(pg.canvas, s, deck.wPt, deck.hPt, deck.wPt)
                    pdf.finishPage(pg)
                }
            }
            pdf.writeTo(out)
        } finally { pdf.close() }
    }

private val grayPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
    colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
}
private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

/** Draws [s] as a picture into [dst] (for handouts, notes pages and grayscale, where the slide is scaled). */
private fun Pptx.drawSlideBitmap(c: Canvas, deck: Deck, s: SlideM, dst: RectF, grayscale: Boolean) {
    val longEdge = 1440
    val scale = longEdge / maxOf(deck.wPt, deck.hPt)
    val w = maxOf(1, (deck.wPt * scale).toInt()); val h = maxOf(1, (deck.hPt * scale).toInt())
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    draw(Canvas(b), s, w.toFloat(), h.toFloat(), deck.wPt)
    c.drawBitmap(b, null, dst, if (grayscale) grayPaint else bitmapPaint)
    b.recycle()
}

/** The slide fitted into [box] keeping its shape, centred: where it lands. */
private fun fitRect(box: RectF, aspect: Float): RectF {
    val w = minOf(box.width(), box.height() * aspect); val h = w / aspect
    val l = box.left + (box.width() - w) / 2; val t = box.top + (box.height() - h) / 2
    return RectF(l, t, l + w, t + h)
}

/** Handouts: [opt.perPage] slides on each A4 portrait page, numbered; 3 per page adds notes lines beside each. */
private fun Pptx.handoutPages(pdf: PdfDocument, deck: Deck, pages: List<Int>, opt: SlidePdfOptions) {
    val pageW = 595; val pageH = 842; val margin = 36f; val gap = 18f
    val (cols, rows) = when (opt.perPage) { 2 -> 1 to 2; 3 -> 1 to 3; 4 -> 2 to 2; else -> 2 to 3 }
    val cellW = (pageW - 2 * margin - (cols - 1) * gap) / cols
    val cellH = (pageH - 2 * margin - (rows - 1) * gap) / rows
    val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = 0xFF666666.toInt() }
    val linePaint = Paint().apply { color = 0xFFBBBBBB.toInt(); strokeWidth = 0.7f }
    val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFCCCCCC.toInt(); strokeWidth = 0.7f }
    pages.chunked(cols * rows).forEachIndexed { n, chunk ->
        val pg = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, n + 1).create())
        val c = pg.canvas
        c.drawColor(Color.WHITE)
        chunk.forEachIndexed { k, i ->
            val col = k % cols; val row = k / cols
            val cell = RectF(margin + col * (cellW + gap), margin + row * (cellH + gap),
                margin + col * (cellW + gap) + cellW, margin + row * (cellH + gap) + cellH - 14f)
            // Three to a page: the slide on the left, ruled lines for handwritten notes on the right.
            val slideBox = if (opt.perPage == 3 && opt.notesLines)
                RectF(cell.left, cell.top, cell.left + cell.width() * 0.58f, cell.bottom) else cell
            val dst = fitRect(slideBox, deck.wPt / deck.hPt)
            drawSlideBitmap(c, deck, deck.slides[i], dst, opt.grayscale)
            c.drawRect(dst, framePaint)
            c.drawText("${i + 1}", dst.left, cell.bottom + 11f, numPaint)
            if (opt.perPage == 3 && opt.notesLines) {
                val lx = cell.left + cell.width() * 0.62f
                var y = cell.top + 16f
                while (y <= cell.bottom) { c.drawLine(lx, y, cell.right, y, linePaint); y += 22f }
            }
        }
        pdf.finishPage(pg)
    }
}

/** A notes page: the slide at the top of an A4 portrait page, its speaker notes under it. */
private fun Pptx.notesPage(pdf: PdfDocument, deck: Deck, i: Int, pageNo: Int, grayscale: Boolean) {
    val pageW = 595; val pageH = 842; val margin = 42f
    val s = deck.slides[i]
    val pg = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
    val c = pg.canvas
    c.drawColor(Color.WHITE)
    val dst = fitRect(RectF(margin, margin, pageW - margin, margin + (pageH - 2 * margin) * 0.52f), deck.wPt / deck.hPt)
    drawSlideBitmap(c, deck, s, dst, grayscale)
    c.drawRect(dst, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFCCCCCC.toInt(); strokeWidth = 0.7f })
    val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; color = 0xFF666666.toInt() }
    c.drawText("${i + 1}", margin, dst.bottom + 16f, numPaint)
    val notes = s.notes.trim()
    if (notes.isNotEmpty()) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 13f; color = 0xFF111111.toInt() }
        val width = (pageW - 2 * margin).toInt()
        val lay = StaticLayout.Builder.obtain(notes, 0, notes.length, tp, width)
            .setLineSpacing(4f, 1f).setIncludePad(false).build()
        c.save(); c.translate(margin, dst.bottom + 30f)
        c.clipRect(0f, 0f, width.toFloat(), pageH - margin - (dst.bottom + 30f))
        lay.draw(c); c.restore()
    }
    pdf.finishPage(pg)
}

    // ---------------------------------------------------------------- writing

// ---------------------------------------------------------------- shape look: fills, outlines, line ends and shadows ([SShape.look])

/** Sets [p] up for the shape's fill (a colour with its transparency, or a linear or radial gradient); false when it has none. */
private fun fillPaint(p: Paint, sh: SShape, l: Float, t: Float, bw: Float, bh: Float): Boolean {
    p.shader = null; p.maskFilter = null
    val f = sh.look?.fill ?: return sh.fill?.also { p.color = it } != null
    val stops = f.stops.sortedBy { it.pos }
    when (f.kind.toInt()) {
        SlideLook.SOLID -> p.color = f.color
        SlideLook.LINEAR, SlideLook.RADIAL -> {
            if (stops.size < 2) { p.color = stops.firstOrNull()?.color ?: f.color; return true }
            val colors = stops.map { it.color }.toIntArray(); val pos = stops.map { it.pos.coerceIn(0f, 1f) }.toFloatArray()
            p.color = Color.BLACK
            p.shader = if (f.kind.toInt() == SlideLook.LINEAR) {
                val g = documents.core.slideGradientLine(f.angleDeg, bw, bh)
                LinearGradient(l + g[0], t + g[1], l + g[2], t + g[3], colors, pos, Shader.TileMode.CLAMP)
            } else RadialGradient(l + bw / 2, t + bh / 2, documents.core.slideRadialRadius(bw, bh), colors, pos, Shader.TileMode.CLAMP)
        }
        else -> return false   // no fill (or a picture fill, drawn as a picture)
    }
    return true
}

/** Sets [p] up for the shape's outline: colour, width in points, dash; false when it has none. */
private fun linePaint(p: Paint, sh: SShape, k: Float): Boolean {
    p.pathEffect = null; p.strokeWidth = (1.2f * k).coerceAtLeast(1f)
    if (sh.lineW > 0f) p.strokeWidth = (sh.lineW * k).coerceAtLeast(1f)
    val ln = sh.look?.line ?: return sh.line?.also { p.color = it } != null
    p.color = ln.color ?: return false
    if (ln.widthPt > 0f) p.strokeWidth = (ln.widthPt * k).coerceAtLeast(1f)
    val dash = documents.core.slideDashPattern(ln.dash)
    if (dash.isNotEmpty()) p.pathEffect = DashPathEffect(dash.map { it * p.strokeWidth }.toFloatArray(), 0f)
    return true
}

/** An Android path from Rust drawing steps (0 move, 1 line, 2 cubic, 3 quadratic, 4 close). */
private fun pathOf(cmds: List<documents.core.SlidePathCmd>): Path = Path().apply {
    for (cmd in cmds) { val q = cmd.p
        when (cmd.op.toInt()) { 0 -> moveTo(q[0], q[1]); 1 -> lineTo(q[0], q[1]); 2 -> cubicTo(q[0], q[1], q[2], q[3], q[4], q[5]); 3 -> quadTo(q[0], q[1], q[2], q[3]); 4 -> close() } }
}

/** The outer shadow: the shape's outline filled (or stroked, for a shape without fill) in the shadow colour, moved and blurred. */
private fun drawShadow(c: Canvas, sh: SShape, s: documents.core.SlideShadow, l: Float, t: Float, bw: Float, bh: Float, k: Float) {
    val filled = sh.look?.fill?.let { it.kind.toInt() != SlideLook.NONE } ?: (sh.fill != null)
    if (!filled && sh.image == null && sh.look?.line?.color == null && sh.line == null) return
    val off = documents.core.slideShadowOffset(s)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = s.color
        if (s.blurPt > 0f) maskFilter = BlurMaskFilter((s.blurPt * k).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        if (!filled && sh.image == null) { style = Paint.Style.STROKE; strokeWidth = ((sh.look?.line?.widthPt ?: 1.2f) * k).coerceAtLeast(1f) }
    }
    c.save(); c.translate(off[0] * k, off[1] * k)
    if (sh.image != null) c.drawRect(l, t, l + bw, t + bh, p) else if (p.style == Paint.Style.STROKE) drawOutline(c, sh, l, t, bw, bh, null, p) else drawOutline(c, sh, l, t, bw, bh, p, null)
    c.restore()
}
