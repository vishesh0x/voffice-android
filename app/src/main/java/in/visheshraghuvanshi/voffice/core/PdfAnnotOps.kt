package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import documents.core.AnnotInfoRec
import documents.core.AnnotRec
import documents.core.AnnotType
import documents.core.DrawItemRec
import documents.core.pdfAddAnnots
import documents.core.pdfAnnotPicture
import documents.core.pdfDeleteAnnots
import documents.core.pdfEraseAt
import documents.core.pdfFlattenAnnots
import documents.core.pdfLinks
import documents.core.pdfListAnnots
import documents.core.pdfPageDisplay
import java.io.File

/** A link area on a page: 0..1 of the page as shown, origin top left. [uri] is a web or mail address, or empty; [target] a page or -1. */
data class PageLink(val page: Int, val l: Float, val t: Float, val r: Float, val b: Float, val uri: String, val target: Int) {
    fun contains(x: Float, y: Float, slop: Float = 0f) = x >= l - slop && x <= r + slop && y >= t - slop && y <= b + slop
}

/** The link under ([x], [y]) on [page] (fractions of the page), the smallest one when links overlap; null when there is none. */
fun List<PageLink>.linkAt(page: Int, x: Float, y: Float, slop: Float = 0.01f): PageLink? =
    filter { it.page == page && it.contains(x, y, slop) }.minByOrNull { (it.r - it.l) * (it.b - it.t) }

/** Only web and mail addresses are opened from a tap; anything else in a link is ignored. */
fun isOpenableLink(uri: String): Boolean {
    val u = uri.trim().lowercase()
    return u.startsWith("http://") || u.startsWith("https://") || u.startsWith("mailto:")
}

/**
 * The width of one ink point for a stylus at [pressure] (0..1): from 40 % of [base] at a light touch to 160 % at a firm one. A finger
 * (or a mouse) has no real pressure and always gets [base].
 */
fun pressureWidth(base: Float, pressure: Float, stylus: Boolean): Float =
    if (!stylus || !pressure.isFinite()) base else base * (0.4f + 1.2f * pressure.coerceIn(0f, 1f))

/**
 * The part of a page that is on screen, as fractions of the page (l, t, r, b), from the page's box on screen and the visible box of the
 * viewer (both in screen pixels). Null when no part of the page shows.
 */
fun visibleRegion(pl: Float, pt: Float, pr: Float, pb: Float, vl: Float, vt: Float, vr: Float, vb: Float): FloatArray? {
    val w = pr - pl; val h = pb - pt
    if (w <= 0f || h <= 0f) return null
    val l = maxOf(pl, vl); val t = maxOf(pt, vt); val r = minOf(pr, vr); val b = minOf(pb, vb)
    if (r <= l || b <= t) return null
    return floatArrayOf(((l - pl) / w).coerceIn(0f, 1f), ((t - pt) / h).coerceIn(0f, 1f), ((r - pl) / w).coerceIn(0f, 1f), ((b - pt) / h).coerceIn(0f, 1f))
}

/** Annotation kinds of the list panel, from the subtype names the core gives. */
enum class AnnotGroup { DRAWING, SHAPE, TEXT, STAMP, MARKUP, NOTE, OTHER }

fun annotGroup(kind: String): AnnotGroup = when (kind) {
    "Ink" -> AnnotGroup.DRAWING
    "Line", "PolyLine", "Polygon", "Square", "Circle" -> AnnotGroup.SHAPE
    "FreeText", "FreeTextCallout" -> AnnotGroup.TEXT
    "Stamp" -> AnnotGroup.STAMP
    "Highlight", "Underline", "Squiggly", "StrikeOut" -> AnnotGroup.MARKUP
    "Text" -> AnnotGroup.NOTE
    else -> AnnotGroup.OTHER
}

/**
 * Real PDF annotations (ink, lines, shapes, text boxes, callouts, stamps) and links, through the Rust core (rust/core/src/pdf_annot.rs).
 * Coordinates are fractions of the page as shown (0..1, origin top left); widths and font sizes for new annotations are in points.
 */
object PdfAnnotOps {
    private inline fun <T> withCopy(ctx: Context, uri: Uri, block: (String) -> T): T {
        val tmp = ctx.copyToCache(uri)
        try { return block(tmp.path) } finally { tmp.delete() }
    }

    fun links(path: String): List<PageLink> = pdfLinks(path).mapNotNull { l ->
        if (l.rect.size < 4) null else PageLink(l.page.toInt(), l.rect[0], l.rect[1], l.rect[2], l.rect[3], l.uri, l.target)
    }

    /** What to draw over [page]: every annotation except text markup, links, form fields, pop-ups and hidden ones. */
    fun display(path: String, page: Int): List<DrawItemRec> = pdfPageDisplay(path, page.toUInt())

    /** The picture of a stamp, or null when the core cannot read it. */
    fun picture(path: String, page: Int, index: Int): Bitmap? {
        val p = pdfAnnotPicture(path, page.toUInt(), index.toUInt())
        val w = p.width.toInt(); val h = p.height.toInt()
        if (w <= 0 || h <= 0 || p.rgba.size < w * h * 4) return null
        return rgbaBitmap(p.rgba, w, h)
    }

    fun list(path: String): List<AnnotInfoRec> = pdfListAnnots(path)
    fun list(ctx: Context, uri: Uri): List<AnnotInfoRec> = withCopy(ctx, uri) { list(it) }

    /** Removes the annotations given as (page, index) pairs. */
    fun delete(ctx: Context, uri: Uri, which: List<Pair<Int, Int>>, out: File): File {
        withCopy(ctx, uri) { pdfDeleteAnnots(it, which.flatMap { (p, i) -> listOf(p.toUInt(), i.toUInt()) }, out.path) }
        return out
    }

    /** Draws every annotation into the page content and removes it (form fields stay). */
    fun flatten(ctx: Context, uri: Uri, out: File): File {
        withCopy(ctx, uri) { pdfFlattenAnnots(it, emptyList(), false, out.path) }
        return out
    }

    fun add(input: String, page: Int, items: List<AnnotRec>, author: String, output: String) = pdfAddAnnots(input, page.toUInt(), items, author, output)

    /** Removes saved ink and shapes within [radius] (page widths) of ([x], [y]); [output] is written only when some went. */
    fun eraseAt(input: String, page: Int, x: Float, y: Float, radius: Float, output: String): Int = pdfEraseAt(input, page.toUInt(), x, y, radius, output).toInt()

    // --- Builders for new annotations -------------------------------------------------------------------------------------------

    private fun rec(kind: AnnotType, rgb: Int, opacity: Float, width: Float = 1f, points: List<Float> = emptyList(), rect: List<Float> = emptyList()) = AnnotRec(
        kind = kind, points = points, strokeLens = emptyList(), widths = emptyList(), rect = rect, width = width, rgb = (rgb and 0xFFFFFF).toUInt(),
        fill = -1L, opacity = opacity.coerceIn(0.05f, 1f), text = "", fontSize = 12f, align = 0u, arrowStart = false, arrowEnd = false, label = "",
        pictureRgba = ByteArray(0), pictureWidth = 0u, pictureHeight = 0u, multiply = false)

    /** Ink: [strokes] of (x, y) points with one width (points) per point when [widths] is given. A highlighter blends by multiplying. */
    fun ink(strokes: List<List<Pair<Float, Float>>>, widths: List<List<Float>>?, width: Float, rgb: Int, opacity: Float, highlighter: Boolean): AnnotRec {
        val keep = strokes.indices.filter { strokes[it].isNotEmpty() }
        val w = if (widths != null && keep.all { widths.getOrNull(it)?.size == strokes[it].size }) keep.flatMap { widths[it] } else emptyList()
        return rec(AnnotType.INK, rgb, opacity, width, keep.flatMap { i -> strokes[i].flatMap { listOf(it.first, it.second) } })
            .copy(strokeLens = keep.map { strokes[it].size.toUInt() }, widths = w, multiply = highlighter)
    }

    fun line(ax: Float, ay: Float, bx: Float, by: Float, width: Float, rgb: Int, opacity: Float, arrow: Boolean) =
        rec(AnnotType.LINE, rgb, opacity, width, listOf(ax, ay, bx, by)).copy(arrowEnd = arrow)

    /** A rectangle or (with [ellipse]) an ellipse in the box l, t, r, b; [fill] -1 = none. */
    fun shape(ellipse: Boolean, l: Float, t: Float, r: Float, b: Float, width: Float, rgb: Int, opacity: Float, fill: Int = -1) =
        rec(if (ellipse) AnnotType.CIRCLE else AnnotType.SQUARE, rgb, opacity, width, rect = box(l, t, r, b)).copy(fill = if (fill < 0) -1L else (fill and 0xFFFFFF).toLong())

    /** A text box (typewriter text with no border when [border] is 0). */
    fun freeText(l: Float, t: Float, r: Float, b: Float, text: String, fontPt: Float, rgb: Int, opacity: Float = 1f, border: Float = 0f) =
        rec(AnnotType.FREE_TEXT, rgb, opacity, border, rect = box(l, t, r, b)).copy(text = text, fontSize = fontPt)

    /** A callout: a text box with a line and arrow to ([tipX], [tipY]). */
    fun callout(tipX: Float, tipY: Float, l: Float, t: Float, r: Float, b: Float, text: String, fontPt: Float, rgb: Int, opacity: Float = 1f) =
        rec(AnnotType.CALLOUT, rgb, opacity, 1f, listOf(tipX, tipY), box(l, t, r, b)).copy(text = text, fontSize = fontPt, fill = 0xFFFFFFL)

    /** A stamp with a [label] ("Approved", "Confidential", "Draft"…) drawn as a rounded box, or a [picture] (straight RGBA) when given. */
    fun stamp(l: Float, t: Float, r: Float, b: Float, label: String, rgb: Int, opacity: Float = 1f, picture: Bitmap? = null): AnnotRec {
        val base = rec(AnnotType.STAMP, rgb, opacity, 0f, rect = box(l, t, r, b)).copy(label = label)
        if (picture == null) return base
        return base.copy(pictureRgba = straightRgba(picture), pictureWidth = picture.width.toUInt(), pictureHeight = picture.height.toUInt())
    }

    private fun box(l: Float, t: Float, r: Float, b: Float) = listOf(minOf(l, r), minOf(t, b), maxOf(l, r), maxOf(t, b)).map { it.coerceIn(0f, 1f) }

    private fun straightRgba(bmp: Bitmap): ByteArray {
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val out = ByteArray(px.size * 4)
        for (i in px.indices) { val c = px[i]; out[i * 4] = (c shr 16).toByte(); out[i * 4 + 1] = (c shr 8).toByte(); out[i * 4 + 2] = c.toByte(); out[i * 4 + 3] = (c ushr 24).toByte() }
        return out
    }

    private fun rgbaBitmap(rgba: ByteArray, w: Int, h: Int): Bitmap {
        val px = IntArray(w * h)
        for (i in px.indices) {
            val k = i * 4
            px[i] = ((rgba[k + 3].toInt() and 0xFF) shl 24) or ((rgba[k].toInt() and 0xFF) shl 16) or ((rgba[k + 1].toInt() and 0xFF) shl 8) or (rgba[k + 2].toInt() and 0xFF)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
