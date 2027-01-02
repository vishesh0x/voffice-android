package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import documents.core.SlideMirror
import documents.core.SlideShadow

// Looks of a shape beside its shadow: soft edges, a shadow in the shape and its picture on a shining floor. What the shape shows is
// drawn into a picture first. They work at any size; the parts that are soft are made small and drawn large.

/** A small picture of how much of each place a shape covers, with empty room around it. */
private class Cover(val w: Int, val h: Int, val a: FloatArray) {
    /** The middle of the [r] places around each place, in both directions. */
    fun soft(r: Int): Cover {
        if (r < 1) return this
        fun pass(from: FloatArray, n: Int, lines: Int, step: Int, jump: Int): FloatArray {
            val out = FloatArray(from.size)
            for (k in 0 until lines) {
                var sum = 0f; val at = k * jump
                for (i in 0..minOf(r, n - 1)) sum += from[at + i * step]
                for (i in 0 until n) {
                    out[at + i * step] = sum / (2 * r + 1)
                    if (i + r + 1 < n) sum += from[at + (i + r + 1) * step]
                    if (i - r >= 0) sum -= from[at + (i - r) * step]
                }
            }
            return out
        }
        return Cover(w, h, pass(pass(a, w, h, 1, w), h, w, w, 1))
    }

    fun at(x: Int, y: Int): Float = if (x in 0 until w && y in 0 until h) a[y * w + x] else 0f

    fun picture(color: Int, of: (Int, Int) -> Float): Bitmap {
        val px = IntArray(w * h); val top = Color.alpha(color)
        for (y in 0 until h) for (x in 0 until w) px[y * w + x] = (Math.round(of(x, y).coerceIn(0f, 1f) * top) shl 24) or (color and 0xFFFFFF)
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

internal object SlideEffects {
    private const val LARGE = 1400f
    private const val SMALL = 360f

    /** [body] in a picture of the box from ([l], [t]) with [room] around it; [most]: how many pixels it has at most on a side. Null: too small to see. */
    private fun picture(l: Float, t: Float, w: Float, h: Float, room: Float, most: Float, body: (Canvas) -> Unit): Pair<Bitmap, Float>? {
        val wide = w + 2 * room; val high = h + 2 * room
        if (!(wide >= 1f && high >= 1f && wide < 1e6f && high < 1e6f)) return null
        val q = minOf(1f, most / maxOf(wide, high))
        val b = createBitmap(Math.round(wide * q).coerceAtLeast(1), Math.round(high * q).coerceAtLeast(1))
        Canvas(b).apply { scale(q, q); translate(room - l, room - t) }.let(body)
        return b to q
    }

    private fun cover(l: Float, t: Float, w: Float, h: Float, room: Float, body: (Canvas) -> Unit): Pair<Cover, Float>? {
        val (b, q) = picture(l, t, w, h, room, SMALL, body) ?: return null
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Cover(b.width, b.height, FloatArray(px.size) { (px[it] ushr 24) / 255f }) to q
    }

    /** What [body] draws goes clear at its edge: at [far] inside it half of it shows, and all at twice as far. */
    fun soft(c: Canvas, l: Float, t: Float, w: Float, h: Float, far: Float, body: (Canvas) -> Unit) {
        val room = 2 * far + 2f
        val (b, _) = picture(l, t, w, h, room, LARGE, body) ?: return
        val (cover, q) = cover(l, t, w, h, room, body) ?: return
        // Half of the places around an edge are covered: there nothing is left, and all where all are.
        val near = cover.soft(Math.round(2 * far * q).coerceAtLeast(1))
        val mask = near.picture(Color.BLACK) { x, y -> 2 * near.at(x, y) - 1 }
        Canvas(b).drawBitmap(mask, null, RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        c.drawBitmap(b, null, RectF(l - room, t - room, l + w + room, t + h + room), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** A shadow along the edge of what [body] draws, inside it: that of a hole that is moved as [s] says. [k]: pixels for a point. */
    fun inner(c: Canvas, l: Float, t: Float, w: Float, h: Float, k: Float, s: SlideShadow, body: (Canvas) -> Unit) {
        val (cover, q) = cover(l, t, w, h, 2f, body) ?: return
        val near = cover.soft(Math.round(s.blurPt * k * q / 2))
        val off = documents.core.slideShadowOffset(s); val dx = Math.round(off[0] * k * q); val dy = Math.round(off[1] * k * q)
        val shade = near.picture(s.color) { x, y -> cover.at(x, y) * (1 - near.at(x - dx, y - dy)) }
        c.drawBitmap(shade, null, RectF(l - 2, t - 2, l + w + 2, t + h + 2), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /** [body] upside down under its box, as on a shining floor. */
    fun mirror(c: Canvas, l: Float, t: Float, w: Float, h: Float, k: Float, m: SlideMirror, body: (Canvas) -> Unit) {
        val (b, q) = picture(l, t, w, h, 0f, LARGE, body) ?: return
        fun a(v: Float) = Color.argb(Math.round(v.coerceIn(0f, 1f) * 255), 0, 0, 0)
        val from = m.from.coerceIn(0f, 0.98f); val to = m.to.coerceIn(from + 0.01f, 1f)
        val high = b.height.toFloat()
        // It is strong at the lower edge of the shape, and nothing shows from `to` on.
        val fade = LinearGradient(0f, high, 0f, 0f, intArrayOf(a(m.strong), a(m.strong), a(m.weak), if (to < 0.999f) 0 else a(m.weak)), floatArrayOf(0f, from, to, minOf(1f, to + 0.001f)), Shader.TileMode.CLAMP)
        Canvas(b).drawRect(0f, 0f, b.width.toFloat(), high, Paint().apply { shader = fade; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        c.drawBitmap(b, Matrix().apply { setScale(1 / q, -1 / q); postTranslate(l, t + 2 * h + m.distPt * k) }, Paint(Paint.FILTER_BITMAP_FLAG))
    }
}
