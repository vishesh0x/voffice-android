package `in`.visheshraghuvanshi.voffice.office

import `in`.visheshraghuvanshi.voffice.core.quietly
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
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
    c.withTranslation(l, t) { for (part in o.parts) {
        if (part.fill && !o.open) c.drawPath(part.path, fillP)
        if (part.stroke && (o.open || !part.fill)) c.drawPath(part.path, lineP)
    } }
}

/**
 * Preset outlines from the Rust geometry engine (rust/core/src/slides/geom.rs) as Android paths, cached by preset, size and adjust
 * values: a slide is drawn again and again at the same size, so each outline is built once. When the native library cannot be
 * used, [get] returns null and the hand-written [drawGeom] is drawn instead.
 */
internal object Outlines {
    class Part(val path: Path, val fill: Boolean, val stroke: Boolean, val shade: Int)
    /** [ends]: the start tip and the point it comes from, then the end tip and its point (for arrow heads); null when not a line. */
    /** [text]: the place of the text in the outline; null when it is the whole box. */
    class Shape(val parts: List<Part>, val open: Boolean, val ends: FloatArray?, val text: RectF?)
    @Volatile private var broken = false
    private val cache = object : LinkedHashMap<String, Shape>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Shape>?) = size > 600
    }

    fun get(name: String, w: Float, h: Float, adj: List<Float>): Shape? {
        if (broken) return null
        val key = buildString { append(name).append('|').append((w * 10).toInt()).append('|').append((h * 10).toInt()); adj.forEach { append('|').append(it) } }
        synchronized(cache) { cache[key]?.let { return it } }
        val o = try { documents.core.slideShapeOutline(name, w, h, adj) } catch (e: Throwable) { broken = true; return null }
        val shape = Shape(o.paths.map { Part(pathOf(it.cmds), it.fill, it.stroke, it.shade.toInt()) }, o.open, if (o.open) ends(o.paths) else null,
            RectF(o.textL, o.textT, o.textR, o.textB).takeIf { !o.open && it.width() > 0f && it.height() > 0f })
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
    c.withTranslation(l, t) {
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
    }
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

/** What a layer of the slide show draws of its shapes: all but the paragraphs [skip], or nothing but the paragraph [only] ([SLine.at]).
 * [words]: draws the text of a shape in the box at left, top, width, height, on a dark colour or not, where it says that it did. */
class ShapePart(val skip: Set<Int> = emptySet(), val only: Int? = null, val words: ((SShape, Float, Float, Float, Float, Boolean) -> Boolean)? = null) {
    fun hides(ln: SLine): Boolean = if (only != null) ln.at != only else ln.at in skip
}

/** Where the paragraph [at] of [sh] stands, in fractions of the slide (null: it has no words). */
fun Pptx.paragraphBox(sh: SShape, at: Int, w: Float, h: Float, wPt: Float): RectF? {
    val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
    val box = SlideText.lay(sh, bw, bh, w / wPt, false)?.let { SlideText.boxOf(it, sh.lines, at, l, t, bw, bh) } ?: return null
    return RectF(minOf(l, box.left) / w, box.top / h, maxOf(l + bw, box.right) / w, box.bottom / h)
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
            if (sh.place != null) continue   // an empty place of the layout is only for the editor (drawPlaces)
            val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
            c.withSave {
            if (sh.rotation != 0f) c.rotate(sh.rotation, l + bw / 2, t + bh / 2)
            val onDark = textOnDark(sh, bg)
            if (part.only != null) { SlideText.lay(sh, bw, bh, k, onDark, hide = part::hides)?.let { SlideText.draw(c, it, l, t, bw, bh) }; continue }
            sh.look?.shadow?.let { drawShadow(c, sh, it, l, t, bw, bh, k, frames) }
            val fx = sh.look?.effects
            /** The shape without its words. */
            fun body(c: Canvas) {
                val hasFill = fillPaint(fillP, sh, l, t, bw, bh)
                val hasLine = sh.table == null && linePaint(lineP, sh, k)
                val img = sh.image
                if (img == null) { if (hasFill || hasLine) drawOutline(c, sh, l, t, bw, bh, if (hasFill) fillP else null, if (hasLine) lineP else null) }
                else {   // a picture sits between its shape's fill and its outline
                    if (hasFill) drawOutline(c, sh, l, t, bw, bh, fillP, null)
                    if (sh.opacity > 0f) drawPicture(c, sh, img, l, t, bw, bh, k, frames)
                    if (hasLine) drawOutline(c, sh, l, t, bw, bh, null, lineP)
                }
            }
            fun whole(c: Canvas) {
                val far = (fx?.softPt ?: 0f) * k
                if (far > 0f) SlideEffects.soft(c, l, t, bw, bh, far, ::body) else body(c)
                fx?.inner?.let { SlideEffects.inner(c, l, t, bw, bh, k, it, ::body) }
                sh.grid?.let { SlideTable.draw(c, it, l, t, k, bg) { cv, p, x, y, pw, ph -> drawPicture(cv, SShape(0f, 0f, 1f, 1f), p, x, y, pw, ph, k, frames) } }
                    ?: sh.table?.let { drawTable(c, it, l, t, bw, bh, k, sh.line ?: 0xFF333333.toInt(), dark, sh.tableFill) }
                sh.chart?.let { ChartDraw.draw(c, it, l, t, bw, bh, k, if (dark) Color.WHITE else 0xFF333333.toInt()) }
                if (part.words?.invoke(sh, l, t, bw, bh, onDark) != true) SlideText.lay(sh, bw, bh, k, onDark, hide = part::hides)?.let { SlideText.draw(c, it, l, t, bw, bh) }
            }
            if (fx != null && fx.glowPt > 0f) drawGlow(c, sh, fx, l, t, bw, bh, k)
            fx?.mirror?.let { SlideEffects.mirror(c, l, t, bw, bh, k, it, ::whole) }
            whole(c)
            }
        }
    }

/**
 * A picture in its box: cropped as the file says (a negative crop leaves a gap), cut to the shape's outline (a circle, a rounded
 * box, the shape's own outline), mirrored, and as opaque as the file says.
 */
private fun drawPicture(c: Canvas, sh: SShape, img: Picture, l: Float, t: Float, bw: Float, bh: Float, k: Float, frames: Map<Picture, Bitmap>?) {
    val cr = sh.crop
    // The part of the picture that fills the box, in fractions of the picture.
    val fx0 = cr?.left ?: 0f; val fx1 = 1f - (cr?.right ?: 0f); val fy0 = cr?.top ?: 0f; val fy1 = 1f - (cr?.bottom ?: 0f)
    if (fx1 - fx0 <= 0.001f || fy1 - fy0 <= 0.001f || bw <= 0f || bh <= 0f) return
    val tile = sh.tile
    val px = if (tile != null) maxOf(tile.w, tile.h, 1f).times(k).toInt() else maxOf(bw / (fx1 - fx0), bh / (fy1 - fy0)).toInt()
    val bmp = frames?.get(img) ?: AndroidPictures.bitmap(img, px, sh.recolor) ?: return
    val u0 = fx0.coerceAtLeast(0f); val u1 = fx1.coerceAtMost(1f); val v0 = fy0.coerceAtLeast(0f); val v1 = fy1.coerceAtMost(1f)
    if (u1 <= u0 || v1 <= v0) return
    val src = Rect((u0 * bmp.width).toInt(), (v0 * bmp.height).toInt(), (u1 * bmp.width).toInt().coerceAtLeast((u0 * bmp.width).toInt() + 1),
        (v1 * bmp.height).toInt().coerceAtLeast((v0 * bmp.height).toInt() + 1))
    val sx = bw / (fx1 - fx0); val sy = bh / (fy1 - fy0)
    val dst = RectF(l + (u0 - fx0) * sx, t + (v0 - fy0) * sy, l + (u1 - fx0) * sx, t + (v1 - fy0) * sy)
    c.withSave {
    if (sh.flipH || sh.flipV) c.scale(if (sh.flipH) -1f else 1f, if (sh.flipV) -1f else 1f, l + bw / 2, t + bh / 2)
    if (sh.geom != "rect") Outlines.get(sh.geom, bw, bh, sh.adj)?.let { o ->
        val clip = Path(); o.parts.filter { it.fill }.forEach { clip.addPath(it.path) }
        if (!clip.isEmpty && !o.open) { clip.offset(l, t); c.clipPath(clip) }
    }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { alpha = (sh.opacity.coerceIn(0f, 1f) * 255).toInt() }
    if (tile == null) c.drawBitmap(bmp, src, dst, paint)
    else {
        val tw = maxOf(tile.w, 0.5f) * k; val th = maxOf(tile.h, 0.5f) * k
        fun at(align: UByte, size: Float, one: Float) = when (align.toInt()) { 1 -> (size - one) / 2; 2 -> size - one; else -> 0f }
        paint.shader = BitmapShader(bmp, if (tile.flipX) Shader.TileMode.MIRROR else Shader.TileMode.REPEAT, if (tile.flipY) Shader.TileMode.MIRROR else Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(tw / bmp.width, th / bmp.height); postTranslate(l + at(tile.alignX, bw, tw) + tile.dx * k, t + at(tile.alignY, bh, th) + tile.dy * k) })
        }
        if (bmp.width <= 8) paint.isFilterBitmap = false   // the dots of a pattern have hard edges
        c.drawRect(l, t, l + bw, t + bh, paint)
    }
    }
}

/** Whether the text of a shape stands on a dark colour, so that text with no colour of its own is white. */
internal fun textOnDark(sh: SShape, bg: Int?): Boolean = (sh.fill?.let { luminance(it) } ?: luminance(bg ?: Color.WHITE)) < 0.4

/**
 * The empty places of a slide, for the editor: the fill and outline of the layout, a dashed frame in [frame], and the words
 * that say what goes there. [prompt] gives the words of the app for a kind of place whose layout has none. The place at
 * [open] (its number in the shapes) is being typed in, so it shows no words.
 */
fun Pptx.drawPlaces(c: Canvas, s: SlideM, w: Float, h: Float, wPt: Float, frame: Int, open: Int = -1, prompt: (String) -> String) {
    val k = w / wPt
    val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
    val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = (1.2f * k).coerceAtLeast(1f) }
    s.shapes.forEachIndexed { i, sh ->
        val kind = sh.place ?: return@forEachIndexed
        val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
        c.withSave {
        if (sh.rotation != 0f) c.rotate(sh.rotation, l + bw / 2, t + bh / 2)
        val hasFill = fillPaint(fillP, sh, l, t, bw, bh); val hasLine = linePaint(lineP, sh, k)
        if (hasFill || hasLine) drawOutline(c, sh, l, t, bw, bh, if (hasFill) fillP else null, if (hasLine) lineP else null)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = frame; strokeWidth = maxOf(1f, w / 900f); pathEffect = DashPathEffect(floatArrayOf(w / 130f, w / 180f), 0f) }
        c.drawRect(l, t, l + bw, t + bh, edge)
        if (i != open) {
            val words = sh.prompt?.takeIf { it.isNotBlank() } ?: prompt(kind)
            val like = sh.lines.firstOrNull()
            val lines = words.split('\n').map { line ->
                if (like != null) SLine(line, like.sizePt, like.bold, color = like.color, italic = like.italic, align = like.align, underline = like.underline, font = like.font, spacing = like.spacing,
                    bullet = like.list == Lists.BULLET, bulletChar = like.bulletChar, para = like.para)
                else SLine(line, 16f, align = 1)
            }
            SlideText.lay(sh, bw, bh, k, textOnDark(sh, s.bg), lines, pale = true)?.let { laid ->
                SlideText.draw(c, if (like == null) LaidText(laid.layout, laid.paint, laid.left, (bh - laid.layout.height) / 2f, laid.width, laid.boxW, laid.boxH, 0f, laid.k) else laid, l, t, bw, bh)
            }
        }
        }
    }
}

/**
 * One paragraph that comes in, or goes, by word or by letter: each run of its text that is on its way is drawn on its own, moved, grown
 * and faded about its own middle. Laid out once for a layer of [w] x [h] pixels, with the other paragraphs of its shape left clear.
 */
class PieceText private constructor(private val sh: SShape, private val laid: LaidText, private val at: IntRange,
                                    /** The letters of the number before the words: a run counts them, and the layout draws them as a mark. */
                                    private val number: Int, private val w: Float, private val h: Float) {
    private val lay = laid.layout
    private val text = lay.text as android.text.Spannable
    private val paths = HashMap<Long, Path>()
    /** The rows that a run is not on are left clear: high letters of the next row reach into the box of a row. */
    private class Clear : android.text.style.CharacterStyle(), android.text.style.UpdateAppearance {
        override fun updateDrawState(p: TextPaint) { p.color = Color.TRANSPARENT; p.bgColor = Color.TRANSPARENT }
    }
    private val clear = List(2) { Clear() }
    private fun onlyRowsOf(from: Int, to: Int) {
        text.setSpan(clear[0], 0, lay.getLineStart(lay.getLineForOffset(from)), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(clear[1], lay.getLineEnd(lay.getLineForOffset((to - 1).coerceAtLeast(from))), text.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    private fun path(from: Int, to: Int): Path = paths.getOrPut(from.toLong() shl 32 or to.toLong()) { Path().also { lay.getSelectionPath(from, to, it) } }
    /** The bullet or number of the paragraph: beside the words of its first row. */
    private val mark: Path by lazy {
        val row = lay.getLineForOffset(at.first); val top = lay.getLineTop(row).toFloat(); val bottom = lay.getLineBottom(row).toFloat(); val far = lay.width + w
        val start = lay.getPrimaryHorizontal(at.first)
        Path().apply { if (lay.getParagraphDirection(row) >= 0) addRect(-far, top, start, bottom, Path.Direction.CW) else addRect(start, top, far, bottom, Path.Direction.CW) }
    }

    fun draw(c: Canvas, runs: List<documents.core.SlideRun>) {
        val l = sh.x * w; val t = sh.y * h; val bw = sh.w * w; val bh = sh.h * h
        c.withSave {
        if (sh.rotation != 0f) c.rotate(sh.rotation, l + bw / 2, t + bh / 2)
        val length = at.last - at.first
        for ((i, r) in runs.withIndex()) {
            val s = r.state
            if (!s.visible || s.opacity <= 0f) continue
            val from = at.first + (r.from.toInt() - number).coerceIn(0, length); val to = at.first + (r.to.toInt() - number).coerceIn(from - at.first, length)
            // The spaces after a word are not in its box.
            val end = (from + text.substring(from, to).trimEnd().length).coerceAtLeast(minOf(from + 1, to))
            val moves = s.dx != 0f || s.dy != 0f || s.scale != 1f || s.rotationDeg != 0f || s.opacity < 1f || s.wedge < 1f || s.clipL > 0f || s.clipT > 0f || s.clipR < 1f || s.clipB < 1f
            onlyRowsOf(from, to)
            c.withTranslation(s.dx * w, s.dy * h) {
            SlideText.place(c, laid, l, t, bw, bh)
            fun with(shape: Path) = if (i == 0) Path(shape).apply { addPath(mark) } else shape
            if (!moves) {
                if (to - from < length) c.clipPath(with(path(from, to)))
                lay.draw(c)
            } else {
                val shape = path(from, end)
                val b = RectF().also { shape.computeBounds(it, true) }
                c.rotate(s.rotationDeg, b.centerX(), b.centerY()); c.scale(s.scale, s.scale, b.centerX(), b.centerY())
                if (s.wedge < 1f) {
                    val r2 = maxOf(b.width(), b.height())
                    c.clipPath(Path().apply { moveTo(b.centerX(), b.centerY()); arcTo(RectF(b.centerX() - r2, b.centerY() - r2, b.centerX() + r2, b.centerY() + r2), -90f, 360f * s.wedge.coerceIn(0.001f, 0.999f)); close() })
                }
                if (s.clipL > 0f || s.clipT > 0f || s.clipR < 1f || s.clipB < 1f)
                    c.clipRect(b.left + s.clipL * b.width(), b.top + s.clipT * b.height(), b.left + s.clipR * b.width(), b.top + s.clipB * b.height())
                val room = lay.paint.textSize * 2
                if (s.opacity < 1f) c.saveLayerAlpha(if (i == 0) -lay.width - w else b.left - room, b.top - room, if (i == 0) lay.width + w else b.right + room, b.bottom + room, (s.opacity * 255).toInt())
                c.clipPath(with(shape))
                lay.draw(c)
                if (s.opacity < 1f) c.restore()
            }
            }
        }
        }
    }

    companion object {
        /** The paragraph [at] of the layer [s] (null: it has no words). */
        fun of(s: SlideM, at: Int, w: Float, h: Float, wPt: Float): PieceText? {
            for (sh in s.shapes) {
                if (sh.place != null || sh.lines.none { it.at == at }) continue
                val laid = SlideText.lay(sh, sh.w * w, sh.h * h, w / wPt, textOnDark(sh, s.bg), hide = { it.at != at }) ?: continue
                return PieceText(sh, laid, SlideText.rangeOf(sh.lines, at) ?: continue, sh.lines.first { it.at == at }.prefix.length, w, h)
            }
            return null
        }
    }
}

private fun drawTable(c: Canvas, rows: List<List<String>>, l: Float, t: Float, bw: Float, bh: Float, k: Float, line: Int, dark: Boolean, fills: List<List<Int?>>? = null) {
        if (rows.isEmpty()) return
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
    val b = createBitmap(w, h, Bitmap.Config.ARGB_8888)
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
        c.withTranslation(margin, dst.bottom + 30f) {
            c.clipRect(0f, 0f, lay.width.toFloat(), pageH - margin - (dst.bottom + 30f))
            lay.draw(c)
        }
    }
    pdf.finishPage(pg)
}

    // ---------------------------------------------------------------- writing

// ---------------------------------------------------------------- shape look: fills, outlines, line ends and shadows ([SShape.look])

/** Sets [p] up for the shape's fill (a colour with its transparency, or a linear or radial gradient); false when it has none. */
private fun fillPaint(p: Paint, sh: SShape, l: Float, t: Float, bw: Float, bh: Float): Boolean = fillPaint(p, sh.look?.fill, sh.fill, l, t, bw, bh)

/** Sets [p] up for a fill, or for the colour [plain] when there is none; false when nothing is filled. */
internal fun fillPaint(p: Paint, fill: documents.core.SlideFill?, plain: Int?, l: Float, t: Float, bw: Float, bh: Float): Boolean {
    p.shader = null; p.maskFilter = null
    val f = fill ?: return plain?.also { p.color = it } != null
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

/** Light around the shape: its outline grown and soft, in the colour of the light. */
private fun drawGlow(c: Canvas, sh: SShape, fx: documents.core.SlideEffects, l: Float, t: Float, bw: Float, bh: Float, k: Float) {
    val filled = sh.image != null || (sh.look?.fill?.let { it.kind.toInt() != SlideLook.NONE } ?: (sh.fill != null))
    val line = sh.look?.line?.takeIf { it.color != null }?.let { if (it.widthPt > 0f) it.widthPt else 1.2f } ?: if (sh.line != null) maxOf(sh.lineW, 1.2f) else 0f
    if (!filled && line == 0f) return
    val far = (fx.glowPt * k).coerceAtMost(4000f)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fx.glow; strokeJoin = Paint.Join.ROUND; strokeWidth = line * k + far
        style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        maskFilter = BlurMaskFilter((far / 2).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
    }
    if (filled) drawOutline(c, sh, l, t, bw, bh, p, null) else drawOutline(c, sh, l, t, bw, bh, null, p)
}

/**
 * The outer shadow: the shape's outline filled (or stroked, for a shape without fill) in the shadow colour, moved and blurred. A
 * picture with clear parts and nothing behind it has the shadow of what shows of it.
 */
private fun drawShadow(c: Canvas, sh: SShape, s: documents.core.SlideShadow, l: Float, t: Float, bw: Float, bh: Float, k: Float, frames: Map<Picture, Bitmap>?) {
    val filled = sh.look?.fill?.let { it.kind.toInt() != SlideLook.NONE && it.kind.toInt() != SlideLook.PICTURE } ?: (sh.fill != null)
    val img = sh.image
    if (!filled && img == null && sh.look?.line?.color == null && sh.line == null) return
    val off = documents.core.slideShadowOffset(s)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = s.color
        if (s.blurPt > 0f) maskFilter = BlurMaskFilter((s.blurPt * k).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
        if (!filled && img == null) { style = Paint.Style.STROKE; strokeWidth = ((sh.look?.line?.widthPt ?: 1.2f) * k).coerceAtLeast(1f) }
    }
    c.withTranslation(off[0] * k, off[1] * k) {
        // A shadow can be larger or smaller than its shape; it grows from one point of it.
        if (s.scaleX != 1f || s.scaleY != 1f) scale(s.scaleX, s.scaleY, l + s.fromX * bw, t + s.fromY * bh)
        if (img != null && !filled && (frames?.get(img) ?: AndroidPictures.bitmap(img, 64))?.hasAlpha() == true && bw >= 1f && bh >= 1f) {
            val q = minOf(1f, 500f / maxOf(bw, bh))
            val shown = createBitmap((bw * q).toInt().coerceAtLeast(1), (bh * q).toInt().coerceAtLeast(1))
            Canvas(shown).apply { scale(q, q); drawPicture(this, sh, img, 0f, 0f, bw, bh, k, frames) }
            val at = IntArray(2)
            val soft = Paint().apply { if (s.blurPt > 0f) maskFilter = BlurMaskFilter((s.blurPt * k * q).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL) }
            val mask = shown.extractAlpha(soft, at)
            val x = l + at[0] / q; val y = t + at[1] / q
            drawBitmap(mask, null, RectF(x, y, x + mask.width / q, y + mask.height / q), Paint(Paint.FILTER_BITMAP_FLAG).apply { color = s.color })
        } else if (p.style == Paint.Style.STROKE) drawOutline(c, sh, l, t, bw, bh, null, p) else drawOutline(c, sh, l, t, bw, bh, p, null)
    }
}
