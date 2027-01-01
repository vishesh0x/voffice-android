package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import documents.core.DeckRecolor
import java.io.ByteArrayOutputStream

/** Android side of [Picture]s: re-encoding through BitmapFactory, and decoded bitmaps for drawing, cached per picture. */
object AndroidPictures : PictureCodec {
    override fun shrink(raw: ByteArray, maxSide: Int): Encoded? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, b)
        if (b.outWidth <= 0 || b.outHeight <= 0) return MetaDraw.bitmap(raw, maxSide)?.let { m ->
            val os = ByteArrayOutputStream(); m.compress(Bitmap.CompressFormat.PNG, 100, os); Encoded(os.toByteArray(), "png", m.width, m.height)
        }
        var sample = 1; while (maxOf(b.outWidth, b.outHeight) / sample > maxSide) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val asPng = Picture.typeOf(raw) == "png" || bmp.hasAlpha(); val os = ByteArrayOutputStream()
        bmp.compress(if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 88, os)
        return Encoded(os.toByteArray(), if (asPng) "png" else "jpeg", bmp.width, bmp.height)
    }

    private class Key(val p: Picture, val sample: Int, val recolor: List<DeckRecolor>) {
        override fun equals(other: Any?) = other is Key && other.p === p && other.sample == sample && other.recolor == recolor
        override fun hashCode() = System.identityHashCode(p) * 31 + sample
    }
    private val cache = object : LruCache<Key, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
        override fun sizeOf(key: Key, value: Bitmap) = value.byteCount
    }

    /** The picture decoded for drawing about [drawPx] pixels wide or high (never more than 1600 px), or null when it can't be decoded. */
    fun bitmap(p: Picture, drawPx: Int, recolor: List<DeckRecolor> = emptyList()): Bitmap? {
        val target = drawPx.coerceIn(64, 1600)
        var sample = 1; while (maxOf(p.width, p.height) / (sample * 2) >= target) sample *= 2
        // A drawing is made for its size on the screen: in steps, so that a zoom does not fill the cache.
        var wide = 256; while (wide < target) wide *= 2
        val key = Key(p, if (p.isDrawing) -wide else sample, recolor)
        cache.get(key)?.let { return it }
        val made = if (p.isDrawing) MetaDraw.bitmap(p.bytes, wide) else BitmapFactory.decodeByteArray(p.bytes, 0, p.bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        return made?.let { if (recolor.isEmpty()) it else recolored(it, recolor) }?.also { cache.put(key, it) }
    }

    private fun recolored(b: Bitmap, by: List<DeckRecolor>): Bitmap {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val raw = ByteArray(px.size * 4)
        px.forEachIndexed { i, c -> raw[i * 4] = (c shr 16).toByte(); raw[i * 4 + 1] = (c shr 8).toByte(); raw[i * 4 + 2] = c.toByte(); raw[i * 4 + 3] = (c ushr 24).toByte() }
        return MetaDraw.pixels(b.width, b.height, documents.core.pictureRecolor(raw, by)) ?: b
    }
}
