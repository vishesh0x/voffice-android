package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import documents.core.MetaFill
import documents.core.MetaLine
import documents.core.MetaOp
import documents.core.MetaPath
import documents.core.MetaPicture
import documents.core.MetaWords
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

/** Draws the EMF, WMF and SVG pictures of documents, which the core turns into lines, areas and text. */
object MetaDraw : documents.core.MetafilePainter {
    /** The longest side of such a picture in pixels, and its pixels for a point. */
    private const val LONGEST = 2400f
    private const val FINE = 4f

    override fun png(bytes: ByteArray): ByteArray? = runCatching {
        bitmap(bytes, LONGEST.toInt())?.let { b -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it); b.recycle() }.toByteArray() }
    }.getOrNull()

    /** The picture about [maxDim] pixels on its longer side, or null when it is no such picture. */
    fun bitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val p = documents.core.metafilePlay(bytes) ?: return null
        val long = maxOf(p.w, p.h)
        if (!(long > 0f) || !long.isFinite()) return null
        // A small picture is often shown larger than it says.
        val k = minOf(maxOf(FINE, 600f / long), minOf(maxDim.toFloat(), LONGEST) / long)
        val b = Bitmap.createBitmap(ceil(p.w * k).toInt().coerceAtLeast(1), ceil(p.h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.scale(k, k); draw(c, p)
        return b
    }

    /** Draws the commands in points, with the corner of the picture at (0, 0). */
    fun draw(c: Canvas, p: MetaPicture) {
        val all = c.saveCount
        fun start() { c.save(); c.clipRect(-1f, -1f, p.w + 1f, p.h + 1f) }
        start()
        for (o in p.ops) when (o) {
            is MetaOp.Shape -> {
                val path = trace(o.path)
                o.fill?.let { area(c, path, it) }
                o.line?.let { c.drawPath(path, pen(it)) }
            }
            is MetaOp.Pixels -> pixels(o.w.toInt(), o.h.toInt(), o.rgba)?.let { place(c, it, o.at) }
            is MetaOp.File -> BitmapFactory.decodeByteArray(o.bytes, 0, o.bytes.size)?.let { place(c, it, o.at) }
            is MetaOp.Text -> words(c, o.words)
            is MetaOp.Clip -> c.clipPath(trace(o.path))
            MetaOp.Unclip -> { c.restoreToCount(all); start() }
        }
        c.restoreToCount(all)
    }

    private fun trace(m: MetaPath): Path {
        val p = Path(); val v = m.points; var i = 0
        for (s in m.steps) when (s.toInt()) {
            0 -> { p.moveTo(v[i], v[i + 1]); i += 2 }
            1 -> { p.lineTo(v[i], v[i + 1]); i += 2 }
            2 -> { p.cubicTo(v[i], v[i + 1], v[i + 2], v[i + 3], v[i + 4], v[i + 5]); i += 6 }
            3 -> { p.quadTo(v[i], v[i + 1], v[i + 2], v[i + 3]); i += 4 }
            else -> p.close()
        }
        p.fillType = if (m.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        return p
    }

    private fun pen(l: MetaLine) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = l.color; strokeWidth = l.width
        if (l.round) { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        // Android needs an even number of lengths.
        val d = if (l.dash.size % 2 == 0) l.dash else l.dash + l.dash
        if (d.isNotEmpty() && d.sum() > 0f) pathEffect = DashPathEffect(d.toFloatArray(), 0f)
    }

    private fun area(c: Canvas, path: Path, f: MetaFill) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (f) {
            is MetaFill.Solid -> c.drawPath(path, paint.apply { color = f.color })
            is MetaFill.Linear -> c.drawPath(path, paint.apply {
                if (f.x1 == f.x2 && f.y1 == f.y2) color = f.a else shader = LinearGradient(f.x1, f.y1, f.x2, f.y2, f.a, f.b, Shader.TileMode.CLAMP)
            })
            is MetaFill.Hatch -> {
                f.under?.let { u -> c.drawPath(path, paint.apply { color = u }) }
                val r = RectF().also { path.computeBounds(it, true) }
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.6f; color = f.color }
                val step = maxOf(6f, maxOf(r.width(), r.height()) / 2000f); val kind = f.kind.toInt()
                c.save(); c.clipPath(path)
                var d = 0f
                while (d <= maxOf(r.width(), r.height())) {
                    if (kind == 0 || kind == 4) c.drawLine(r.left, r.top + d, r.right, r.top + d, line)
                    if (kind == 1 || kind == 4) c.drawLine(r.left + d, r.top, r.left + d, r.bottom, line)
                    d += step
                }
                d = 0f
                while (d <= r.width() + r.height()) {
                    if (kind == 2 || kind == 5) c.drawLine(r.left + d - r.height(), r.top, r.left + d, r.bottom, line)
                    if (kind == 3 || kind == 5) c.drawLine(r.left + d, r.top, r.left + d - r.height(), r.bottom, line)
                    d += step
                }
                c.restore()
            }
        }
    }

    /** A bitmap of red, green, blue and alpha bytes. */
    fun pixels(w: Int, h: Int, rgba: ByteArray): Bitmap? {
        if (w <= 0 || h <= 0 || rgba.size < w.toLong() * h * 4) return null
        val px = IntArray(w * h) { i ->
            val k = i * 4; fun b(n: Int) = rgba[k + n].toInt() and 0xFF
            b(3) shl 24 or (b(0) shl 16) or (b(1) shl 8) or b(2)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun place(c: Canvas, b: Bitmap, at: List<Float>) {
        if (at.size < 6 || b.width <= 0 || b.height <= 0) return
        val (x, y, ax, ay, bx) = at; val by = at[5]
        val m = Matrix().apply { setValues(floatArrayOf(ax / b.width, bx / b.height, x, ay / b.width, by / b.height, y, 0f, 0f, 1f)) }
        c.drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** The font of a file, or the one of Android that is most like it. */
    fun face(name: String, bold: Boolean, italic: Boolean): Typeface = DocFonts.typeface(name, bold, italic)
        ?: Typeface.create(when (DocLooks.family(name)) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }, when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL })

    private fun words(c: Canvas, t: MetaWords) {
        if (t.text.isEmpty() || !(t.size > 0f)) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = t.color; textSize = t.size; isUnderlineText = t.underline; isStrikeThruText = t.strike
            typeface = face(t.font, t.bold, t.italic)
        }
        val own = paint.measureText(t.text)
        // The file says how long the text is; our font can be a little wider or narrower.
        val k = if (t.length > 0f && own > 0f) (t.length / own).coerceIn(0.4f, 2.5f) else t.stretch.takeIf { it > 0f && it.isFinite() } ?: 1f
        val wide = if (t.length > 0f) t.length else own * k
        val x = when (t.align.toInt()) { 1 -> -wide / 2; 2 -> -wide; else -> 0f }
        val y = when (t.hold.toInt()) { 0 -> 0f; 2 -> -paint.descent(); else -> -paint.ascent() }
        c.save(); c.translate(t.x, t.y); c.rotate(t.turn); c.translate(x, y); c.scale(k, 1f)
        c.drawText(t.text, 0f, 0f, paint)
        c.restore()
    }
}
