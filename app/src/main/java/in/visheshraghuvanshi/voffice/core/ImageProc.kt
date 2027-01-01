package `in`.visheshraghuvanshi.voffice.core

import `in`.visheshraghuvanshi.voffice.R
import androidx.annotation.StringRes
import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import kotlin.math.hypot
import kotlin.math.max

/** Real width of the document that [ImageProc.idCardSheet] prints: ISO/IEC 7810 ID-1 (bank and ID cards) or ID-3 (passports, 125 x 88 mm). */
enum class IdLayout(val widthMm: Float) { ID_CARD(85.6f), PASSPORT(125f) }

enum class ScanFilter(@StringRes val label: Int, val tone: ScanTone) {
    ORIGINAL(R.string.filter_original, ScanTone.ORIGINAL),
    AUTO(R.string.filter_auto_enhance, ScanTone.AUTO_ENHANCE),
    ENHANCE(R.string.filter_magic_colour, ScanTone.MAGIC_COLOR),
    WHITEPAPER(R.string.filter_clean_paper, ScanTone.CLEAN_PAPER),
    GRAY(R.string.filter_grayscale, ScanTone.GRAY),
    BW(R.string.filter_black_white, ScanTone.BLACK_WHITE),
    WHITEBOARD(R.string.filter_whiteboard, ScanTone.WHITEBOARD),
    LIGHTEN(R.string.filter_lighten, ScanTone.LIGHTEN),
}

val FullCorners = listOf(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))

object ImageProc {
    /** The power-of-two step that makes a [w] x [h] picture about [maxDim] on its longer side when decoded (never smaller than that). */
    fun sampleFor(w: Int, h: Int, maxDim: Int): Int { var s = 1; while (max(w, h) / (s * 2) >= maxDim) s *= 2; return s }

    /**
     * A picture held in memory (from a document or a PDF), decoded at most about [maxDim] pixels on its longer side. A 6000 x 4000
     * photo would otherwise take about 96 MB and can stop the app on a phone with little memory.
     */
    fun decodeBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return `in`.visheshraghuvanshi.voffice.office.MetaDraw.bitmap(bytes, maxDim)
        val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleFor(o.outWidth, o.outHeight, maxDim) }) ?: return null
        return scaleDown(bm, maxDim).also { if (it !== bm) bm.recycle() }
    }

    fun decode(path: String, maxDim: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (max(o.outWidth, o.outHeight) / (s * 2) >= maxDim) s *= 2
        val bm = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
            ?: throw java.io.IOException("Cannot decode image")
        val turn = ExifTurn.of(runCatching { ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1))
        return rotatedAndScaled(bm, turn, maxDim)
    }

    /** Applies the EXIF turn (and mirror) and the size cap, recycling the bitmaps that each step replaces. */
    private fun rotatedAndScaled(bm: Bitmap, turn: ExifTurn, maxDim: Int): Bitmap {
        // Turn first, then mirror: EXIF 5 (transpose) is a quarter turn clockwise and then a mirror left to right.
        val t = rotate(bm, turn.degrees); if (t !== bm) bm.recycle()
        val r = if (turn.mirror) Bitmap.createBitmap(t, 0, 0, t.width, t.height, Matrix().apply { postScale(-1f, 1f) }, true) else t
        if (r !== t) t.recycle()
        val s = scaleDown(r, maxDim); if (s !== r) r.recycle()
        return s
    }

    fun decodeUri(ctx: Context, uri: Uri, maxDim: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (ctx.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException(ctx.getString(R.string.cant_open_image_msg))).use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (max(o.outWidth, o.outHeight) / (s * 2) >= maxDim) s *= 2
        val bm = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            ?: throw java.io.IOException(ctx.getString(R.string.image_format_unsupported))
        val turn = ExifTurn.of(runCatching { ctx.contentResolver.openInputStream(uri)!!.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1))
        return rotatedAndScaled(bm, turn, maxDim)
    }

    fun rotate(b: Bitmap, deg: Int): Bitmap {
        if (deg % 360 == 0) return b
        val m = Matrix().apply { postRotate(deg.toFloat()) }
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    fun scaleDown(b: Bitmap, maxDim: Int): Bitmap {
        val s = maxDim.toFloat() / max(b.width, b.height)
        if (s >= 1f) return b
        return b.scale((b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1))
    }

    fun warp(src: Bitmap, c: List<Pt>): Bitmap {
        if (c == FullCorners) return src
        val w = src.width.toFloat(); val h = src.height.toFloat()
        val p = c.map { PointF(it.x * w, it.y * h) }
        fun d(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)
        val ow = max(d(p[0], p[1]), d(p[3], p[2])).toInt().coerceIn(32, 4000)
        val oh = max(d(p[0], p[3]), d(p[1], p[2])).toInt().coerceIn(32, 4000)
        val s = floatArrayOf(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y)
        val dst = floatArrayOf(0f, 0f, ow.toFloat(), 0f, ow.toFloat(), oh.toFloat(), 0f, oh.toFloat())
        val m = Matrix().apply { setPolyToPoly(s, 0, dst, 0, 4) }
        val out = createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun filter(b: Bitmap, f: ScanFilter): Bitmap {
        if (f == ScanFilter.ORIGINAL) return b
        // The Rust filters remove shadows / uneven light; the colour-matrix paths below are the fallback if the native call fails.
        when (f) {
            ScanFilter.ENHANCE -> Detector.magicColor(b)?.let { return it }
            ScanFilter.WHITEPAPER -> Detector.cleanPaper(b, false)?.let { return it }
            ScanFilter.BW -> Detector.cleanPaper(b, true)?.let { return it }
            ScanFilter.WHITEBOARD -> Detector.whiteboard(b)?.let { return it }
            ScanFilter.AUTO, ScanFilter.LIGHTEN, ScanFilter.GRAY ->
                Detector.edit(b, ScanSpec(tone = f.tone))?.let { return it }
            // ORIGINAL returned above, so every filter has its branch: a new filter must get one here.
        }
        return matrixFilter(b, f)
    }

    private fun matrixFilter(b: Bitmap, f: ScanFilter): Bitmap {
        val cm = ColorMatrix()
        when (f) {
            ScanFilter.ENHANCE, ScanFilter.WHITEPAPER, ScanFilter.WHITEBOARD -> { val c = 1.35f; val t = (1 - c) * 128f + 12f
                cm.set(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)) }
            ScanFilter.GRAY -> { cm.setSaturation(0f)
                val c = 1.2f; val t = (1 - c) * 128f
                cm.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f))) }
            else -> { val s = 5f; val t = (-0.5f * s + 0.5f) * 255f
                cm.set(floatArrayOf(0.299f * s, 0.587f * s, 0.114f * s, 0f, t, 0.299f * s, 0.587f * s, 0.114f * s, 0f, t, 0.299f * s, 0.587f * s, 0.114f * s, 0f, t, 0f, 0f, 0f, 1f, 0f)) }
        }
        val out = createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    /**
     * Rotate, crop and filter one scan. [base] is left untouched (callers keep it for re-editing); every intermediate full-size bitmap
     * is recycled as soon as the next step has produced its own copy, so a 12 MP page needs two bitmaps at a time instead of four.
     * The result is always a new bitmap, never [base] itself: with no rotation and the full frame (after "Reset crop") the filters
     * work on a software ARGB copy, the same kind of bitmap a rotated page gives them, and a caller that recycles the result
     * cannot free the cached preview that is still on screen.
     */
    fun process(base: Bitmap, rotation: Int, corners: List<Pt>, f: ScanFilter,
                brightness: Float = 0f, contrast: Float = 0f, sharpness: Float = 0f,
                removeGlare: Boolean = false, removeShadows: Boolean = false, deskew: Boolean = false): Bitmap {
        // Any adjustment beyond the plain filter goes through the Rust edit pipeline in one pass
        // (crop + deskew + shadow/glare + tone + sliders), so the preview and the export are the same picture.
        if (brightness != 0f || contrast != 0f || sharpness != 0f || removeGlare || removeShadows || deskew) {
            val turned = rotate(base, rotation)
            val spec = ScanSpec(corners = FloatArray(8) { i -> if (i % 2 == 0) corners[i / 2].x else corners[i / 2].y },
                deskew = deskew, removeShadows = removeShadows, removeGlare = removeGlare, tone = f.tone,
                brightness = brightness, contrast = contrast, sharpness = sharpness)
            val out = Detector.edit(turned, spec)
            if (turned !== base) turned.recycle()
            if (out != null) return out
            // Native call failed: fall through to the plain filter path below.
        }
        val turned = rotate(base, rotation)
        val rotated = if (turned === base && corners == FullCorners) base.copy(Bitmap.Config.ARGB_8888, true) else turned
        val warped = warp(rotated, corners)
        if (rotated !== base && rotated !== warped) rotated.recycle()
        val out = filter(warped, f)
        if (warped !== base && warped !== out) warped.recycle()
        return out
    }

    /**
     * Both sides of an ID card (or both pages of a passport) on one A4 sheet at their real size ([layout] width), front above back,
     * as offices ask for a copy. 200 dpi: 1654 x 2339 px. The sides keep their own aspect ratio. Recycles [front] and [back].
     */
    fun idCardSheet(front: Bitmap, back: Bitmap, layout: IdLayout = IdLayout.ID_CARD): Bitmap {
        val sheet = createBitmap(1654, 2339, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(sheet)
        c.drawColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
        val maxW = layout.widthMm / 25.4f * 200f    // 85.6 mm = 674 px at 200 dpi
        val gap = 120f
        var top = 2339f * 0.12f
        // A portrait card at full width is too tall for two on one page: each side gets at most half of the free height.
        val maxH = (2339f - 2f * top - gap) / 2f
        for (b in listOf(front, back)) {
            if (b.width > 0 && b.height > 0) {
                val scale = minOf(maxW / b.width, maxH / b.height)
                val w = b.width * scale; val h = b.height * scale
                val left = (1654f - w) / 2f
                c.drawBitmap(b, null, android.graphics.RectF(left, top, left + w, top + h), paint)
                top += h + gap
            }
            b.recycle()
        }
        return sheet
    }
}
