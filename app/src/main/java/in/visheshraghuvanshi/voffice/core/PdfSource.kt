package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import java.io.Closeable
import java.io.File

class PasswordRequired : Exception("password required")
class WrongPassword : Exception("wrong password")
/** Protection that no password opens here: certificate encryption or another program's security handler (a DRM plug-in). */
class UnsupportedProtection : Exception("This PDF uses a kind of protection that Voffice cannot open")


/** Page renderer on top of android.graphics.pdf.PdfRenderer (fully on-device). */
class PdfSource private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    /** The URI the pages were read from (the original, or a decrypted or repaired cache copy). */
    val effectiveUri: Uri,
    /** True when Android's renderer refused the file and the pages come from a copy that the core repaired. */
    val repaired: Boolean = false,
) : Closeable {
    val pageCount: Int = renderer.pageCount
    private val lock = Any()
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Set under [lock] by [close]; work that arrives later is cancelled instead of touching a closed renderer. */
    private var closed = false
    private fun checkOpen() { if (closed) throw kotlinx.coroutines.CancellationException("PDF closed") }

    /** Page [i], or null when PDFium cannot load it (a damaged page in a file whose other pages are fine). */
    private fun page(i: Int): PdfRenderer.Page? = try { renderer.openPage(i) } catch (e: IllegalStateException) { null }

    /** Width / height of page [i]: always a finite number above 0 (see [safeRatio]). A page that cannot be loaded has the shape of A4. */
    fun ratio(i: Int): Float = synchronized(lock) {
        checkOpen()
        page(i)?.use { safeRatio(it.width, it.height) } ?: 0.707f
    }

    /** The size of page [i] as shown, in points (1/72 inch); at least 1 x 1, so no caller divides by 0. */
    fun pagePoints(i: Int): Pair<Float, Float> = synchronized(lock) {
        checkOpen()
        page(i)?.use { it.width.coerceAtLeast(1).toFloat() to it.height.coerceAtLeast(1).toFloat() } ?: (595f to 842f)
    }

    /** True when page [i] opens in the renderer (PDFium cannot load the pages of some damaged files). */
    fun pageOpens(i: Int): Boolean = synchronized(lock) {
        checkOpen()
        runCatching { renderer.openPage(i).close() }.isSuccess
    }

    fun render(i: Int, widthPx: Int): Bitmap {
        val key = "$i@$widthPx"
        cache.get(key)?.let { return it }
        val bmp = synchronized(lock) {
            checkOpen()
            // A page that PDFium cannot load (a damaged page in a file whose other pages are fine) shows as a blank page.
            val page = page(i) ?: run {
                return createBitmap(widthPx.coerceAtLeast(1), (widthPx * 1.414f).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            }
            page.use { p ->
                val (w, h) = fit(widthPx, p.width, p.height, maxPixels)
                val b = try { createBitmap(w, h, Bitmap.Config.ARGB_8888) } catch (e: OutOfMemoryError) {
                    // Low memory: let go of the kept pages and draw this one at half size, which is blurred but does not crash.
                    cache.evictAll(); createBitmap((w / 2).coerceAtLeast(1), (h / 2).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                }
                b.also {
                    it.eraseColor(Color.WHITE)
                    p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
        cache.put(key, bmp)
        return bmp
    }

    /**
     * Draws only the part l, t, r, b (fractions of the page) of page [i] as it would be in a page drawn [fullW] pixels wide, for a sharp
     * zoomed view. The result has at most [maxPx] pixels (it is drawn at a lower scale when it would have more); not kept in the cache.
     */
    fun renderRegion(i: Int, fullW: Int, l: Float, t: Float, r: Float, b: Float, maxPx: Int = maxPixels): Bitmap? = synchronized(lock) {
        checkOpen()
        page(i)?.use { p ->
            if (p.width <= 0 || p.height <= 0 || r <= l || b <= t) return@use null
            var scale = fullW.toFloat() / p.width
            var w = (r - l) * p.width * scale; var h = (b - t) * p.height * scale
            if (w * h > maxPx) { val k = kotlin.math.sqrt(maxPx / (w * h)); scale *= k; w *= k; h *= k }
            val bw = w.toInt().coerceAtLeast(1); val bh = h.toInt().coerceAtLeast(1)
            val bmp = try { createBitmap(bw, bh, Bitmap.Config.ARGB_8888) } catch (e: OutOfMemoryError) { return@use null }
            bmp.eraseColor(Color.WHITE)
            val m = android.graphics.Matrix().apply { postScale(scale, scale); postTranslate(-l * p.width * scale, -t * p.height * scale) }
            p.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    /**
     * Closes the renderer. Takes the same lock as rendering, so a screen that leaves while a page is being drawn on a background thread
     * waits for that page instead of closing the renderer under it; later calls end with a CancellationException, which coroutines ignore.
     */
    override fun close() = synchronized(lock) {
        if (closed) return@synchronized
        closed = true
        quietly { renderer.close() }; quietly { pfd.close() }
        cache.evictAll()
    }

    /** The most pixels of one page bitmap: a share of the app's memory, at most 8 million (a phone with little memory gets less). */
    private val maxPixels = maxPixelsFor(Runtime.getRuntime().maxMemory())

    companion object {
        /** About one twelfth of the heap per page (4 bytes a pixel), between 1 and 8 million pixels. */
        /**
         * Width / height of a page [w] x [h] points, as a finite number between 1/50 and 50. A page 0 points high, or a
         * crop box outside the page (PDFium then gives 0 x 0), would give an infinite or NaN ratio, and Compose's
         * aspectRatio stops the app on it. A broken size gets the A4 ratio.
         */
        fun safeRatio(w: Int, h: Int): Float {
            val r = w.toFloat() / h
            return if (r.isFinite() && r > 0f) r.coerceIn(0.02f, 50f) else 0.707f
        }
        fun maxPixelsFor(heapBytes: Long): Int = (heapBytes / 48).coerceIn(1_000_000L, 8_000_000L).toInt()
        /**
         * The bitmap size for a page [pageW] x [pageH] drawn [widthPx] wide, made smaller when it would have more than [maxPixels]
         * pixels. A very tall page or a very wide screen otherwise asks for a bitmap that can crash the app.
         */
        fun fit(widthPx: Int, pageW: Int, pageH: Int, maxPixels: Int): Pair<Int, Int> {
            val ratio = pageH.toFloat() / pageW.coerceAtLeast(1)
            var w = widthPx.coerceAtLeast(1)
            if (w.toLong() * (w * ratio).toLong() > maxPixels) w = kotlin.math.sqrt(maxPixels / ratio.toDouble()).toInt().coerceAtLeast(1)
            return w to (w * ratio).toInt().coerceAtLeast(1)
        }
        fun open(ctx: Context, uri: Uri, password: String? = null): PdfSource {
            var target = uri
            if (password != null) target = Uri.fromFile(decrypt(ctx, uri, password))
            val src = try {
                build(ctx, target)
            } catch (e: SecurityException) {
                if (protectionUnsupported(ctx, target)) throw UnsupportedProtection()
                throw PasswordRequired()
            } catch (e: java.io.IOException) {
                // some providers hand out non-seekable descriptors: work on a cache copy
                val copy = ctx.copyToCache(target)
                try { build(ctx, Uri.fromFile(copy)) } catch (e2: java.io.IOException) {
                    // PDFium refuses the file itself (for example, cut short or with a broken trailer)
                    try { return repairedCopy(ctx, copy) } catch (e3: Exception) { throw e2 } finally { copy.delete() }
                }
            }
            // PDFium opens some damaged files but cannot load their pages (a loop or junk in the page tree).
            if (src.pageCount > 0 && src.pageOpens(0) && src.pageOpens(src.pageCount - 1)) return src
            src.close()
            val copy = ctx.copyToCache(target)
            return try { repairedCopy(ctx, copy) } catch (e: Exception) { throw java.io.IOException("cannot load the pages", e) } finally { copy.delete() }
        }

        /** Opens the core's repaired copy of the damaged file [damaged] (see voffice-core pdf_repair). */
        private fun repairedCopy(ctx: Context, damaged: File): PdfSource {
            val out = File(ctx.cacheDir, "rep_${System.nanoTime()}.pdf")
            try {
                RustPdf.repair(damaged.path, out.path)
                val src = build(ctx, Uri.fromFile(out), repaired = true)
                if (src.pageCount > 0 && src.pageOpens(0)) return src
                src.close()
                throw java.io.IOException("cannot load the pages")
            } catch (e: Exception) { out.delete(); throw e }
        }

        private fun protectionUnsupported(ctx: Context, uri: Uri): Boolean = try {
            val tmp = ctx.copyToCache(uri)
            try { RustPdf.protectionUnsupported(tmp.path) } finally { tmp.delete() }
        } catch (_: Throwable) { false }

        private fun build(ctx: Context, uri: Uri, repaired: Boolean = false): PdfSource {
            val pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: throw java.io.IOException("cannot open")
            return try { PdfSource(pfd, PdfRenderer(pfd), uri, repaired) } catch (e: Exception) { pfd.close(); throw e }
        }

        private fun decrypt(ctx: Context, uri: Uri, pw: String): File {
            val out = File(ctx.cacheDir, "dec_${System.nanoTime()}.pdf")
            val tmp = ctx.copyToCache(uri)
            try {
                RustPdf.unlock(tmp.path, pw, out.path)
            } catch (e: Exception) {
                out.delete()
                throw when {
                    e.message?.contains("Incorrect password", ignoreCase = true) == true -> WrongPassword()
                    e.message?.contains("protection that Voffice cannot open", ignoreCase = true) == true -> UnsupportedProtection()
                    else -> e
                }
            } finally { tmp.delete() }
            return out
        }

        private val thumbs = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }

        private val pageCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()
        /** The page count seen when a thumbnail of this file was made, or null when none was made yet. */
        fun knownPageCount(uri: Uri): Int? = pageCounts[uri.toString()]

        fun thumbnail(ctx: Context, uri: Uri, page: Int = 0, width: Int = 240): Bitmap? {
            val key = "$uri#$page@$width"
            thumbs.get(key)?.let { return it }
            return try {
                open(ctx, uri).use { s -> pageCounts[uri.toString()] = s.pageCount; s.render(page, width).also { thumbs.put(key, it) } }
            } catch (_: Throwable) { null }
        }
    }
}

fun Context.pdfPageCount(uri: Uri, password: String? = null): Int = PdfSource.open(this, uri, password).use { it.pageCount }

/** Bookmarks (outline) of a PDF, flattened with depth; empty when there are none or the file cannot be read. */
fun Context.pdfOutline(uri: Uri): List<OutlineItem> {
    val tmp = copyToCache(uri)
    return try { RustPdf.outline(tmp.path) } catch (_: Throwable) { emptyList() } finally { tmp.delete() }
}

/** page index -> highlight rectangles, for every page that contains [q]. */
fun Context.pdfSearchHits(uri: Uri, q: String): Map<Int, List<NRect>> {
    if (q.isBlank()) return emptyMap()
    val tmp = copyToCache(uri)
    return try { RustPdf.search(tmp.path, q.trim()) } finally { tmp.delete() }
}
