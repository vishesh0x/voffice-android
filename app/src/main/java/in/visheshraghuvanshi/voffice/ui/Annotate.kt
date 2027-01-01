package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.graphics.graphicsLayer
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import documents.core.AnnotRec
import documents.core.AnnotType
import documents.core.DrawItemRec
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What a drag draws: freehand ink, or a shape from where the drag starts to where it ends. */
internal enum class Shape(val label: Int) { PEN(R.string.pen), LINE(R.string.shape_line), ARROW(R.string.shape_arrow), RECT(R.string.shape_rectangle), ELLIPSE(R.string.shape_ellipse) }

/** A shape as a polyline (an arrow's head is drawn as two strokes back from its tip). */
internal fun shapePoints(t: Shape, a: Offset, b: Offset): List<Offset> = when (t) {
    Shape.PEN -> listOf(a, b)
    Shape.LINE -> listOf(a, b)
    Shape.ARROW -> {
        val ang = kotlin.math.atan2(b.y - a.y, b.x - a.x); val len = (b - a).getDistance().coerceAtMost(60f).coerceAtLeast(12f) * 0.35f
        fun head(d: Float) = Offset(b.x - len * cos(ang + d), b.y - len * sin(ang + d))
        listOf(a, b, head(0.5f), b, head(-0.5f))
    }
    Shape.RECT -> listOf(a, Offset(b.x, a.y), b, Offset(a.x, b.y), a)
    Shape.ELLIPSE -> { val c = (a + b) / 2f; val rx = abs(b.x - a.x) / 2; val ry = abs(b.y - a.y) / 2
        (0..48).map { k -> val t2 = 2 * Math.PI * k / 48; Offset(c.x + rx * cos(t2).toFloat(), c.y + ry * sin(t2).toFloat()) } }
}

/** Typed text as a transparent picture in the ink colour. */
internal fun textBitmap(text: String, argb: Int): Bitmap {
    val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = argb; textSize = 72f }
    val w = text.lines().maxOf { paint.measureText(it) }.toInt().coerceAtLeast(1) + 16
    val layout = android.text.StaticLayout.Builder.obtain(text, 0, text.length, paint, w).build()
    val bmp = createBitmap(w, layout.height.coerceAtLeast(1) + 8, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bmp).apply { translate(8f, 4f); layout.draw(this) }
    return bmp
}

private val Inks = listOf(0xFF181816.toInt(), 0xFF2F5DD0.toInt(), 0xFFC62828.toInt(), 0xFF2E7D32.toInt(), 0xFFFDD835.toInt())

/** The tools of the annotate screen. A drag draws with the first seven; text boxes and callouts start with a tap or a drag. */
internal enum class MarkTool(val label: Int) {
    PEN(R.string.pen), HIGHLIGHTER(R.string.highlighter), LINE(R.string.shape_line), ARROW(R.string.shape_arrow), RECT(R.string.shape_rectangle),
    ELLIPSE(R.string.shape_ellipse), TEXT(R.string.text_box), CALLOUT(R.string.annot_callout), ERASER(R.string.annot_eraser)
}

/** Preset stamps: the name saved in the PDF (also its words), the menu label and the colour. */
internal val PresetStamps = listOf(Triple("Approved", R.string.annot_stamp_approved, 0x2E7D32), Triple("Confidential", R.string.annot_stamp_confidential, 0xC62828),
    Triple("Draft", R.string.annot_stamp_draft, 0x2F5DD0))

/** A mark made on this screen and not saved yet: what is saved ([rec]) and how it looks now ([look]). A placed box can still move. */
internal class Pending(val page: Int, rec: AnnotRec, look: DrawItemRec, val pic: ImageBitmap? = null) {
    var rec by mutableStateOf(rec)
    var look by mutableStateOf(look)
}

/** One step that Undo takes back. */
private sealed interface Step {
    class Added(val item: Pending) : Step
    class Removed(val items: List<Pair<Int, Pending>>) : Step
    /** Saved annotations were erased from the working copy; [before] is the copy as it was. */
    class Erased(val before: File) : Step
}

/** Where the line of a callout leaves its box: the middle of the side that faces the tip (as the core draws it). */
internal fun calloutEdge(tipX: Float, tipY: Float, l: Float, t: Float, r: Float, b: Float): Pair<Float, Float> {
    val cx = (l + r) / 2f; val cy = (t + b) / 2f
    val dx = tipX - cx; val dy = tipY - cy
    return if (abs(dx) * (b - t) >= abs(dy) * (r - l)) (if (dx < 0f) l else r) to cy else cx to (if (dy < 0f) t else b)
}

/** How a new annotation looks before it is saved, as the display list of the core gives saved ones (page [pageW] points wide). */
internal fun lookOf(rec: AnnotRec, pageW: Float): DrawItemRec {
    val w = pageW.coerceAtLeast(1f)
    val kind = when (rec.kind) {
        AnnotType.INK -> "ink"; AnnotType.LINE -> "line"; AnnotType.SQUARE -> "rect"; AnnotType.CIRCLE -> "ellipse"
        AnnotType.FREE_TEXT -> "text"; AnnotType.CALLOUT -> "callout"; AnnotType.STAMP -> "stamp"
    }
    var points = rec.points; var arrowStart = rec.arrowStart
    if (rec.kind == AnnotType.CALLOUT && rec.points.size >= 2 && rec.rect.size >= 4) {
        val (ex, ey) = calloutEdge(rec.points[0], rec.points[1], rec.rect[0], rec.rect[1], rec.rect[2], rec.rect[3])
        points = listOf(rec.points[0], rec.points[1], ex, ey); arrowStart = true
    }
    return DrawItemRec(index = 0u, kind = kind, points = points, strokeLens = rec.strokeLens, widths = rec.widths.map { it / w }, strokeWidth = rec.width / w,
        rgb = rec.rgb, fill = rec.fill, opacity = if (rec.multiply) rec.opacity.coerceAtMost(0.6f) else rec.opacity,
        text = if (rec.kind == AnnotType.STAMP) rec.label else rec.text, fontSize = rec.fontSize / w,
        arrowStart = arrowStart, arrowEnd = rec.arrowEnd, hasPicture = rec.pictureWidth > 0u, rect = rec.rect)
}

/** Distance from (px, py) to the segment a–b. */
private fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax; val dy = by - ay
    val len2 = dx * dx + dy * dy
    val t = if (len2 <= 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
    val qx = ax + t * dx - px; val qy = ay + t * dy - py
    return sqrt(qx * qx + qy * qy)
}

/**
 * True when the eraser at ([x], [y]) (fractions of the page) with [radius] (page widths) touches [d]: ink, lines and the outlines of
 * rectangles and ellipses, as the core's eraser does for saved ones. [ratio] is the page's width / height.
 */
/** True when ([x], [y]) (page fractions) is inside [d]'s box, with [pad] (page widths) around it. */
internal fun insideBox(d: DrawItemRec, x: Float, y: Float, pad: Float = 0f): Boolean {
    if (d.rect.size < 4) return false
    val (l, t, r, b) = d.rect
    return x in (minOf(l, r) - pad)..(maxOf(l, r) + pad) && y in (minOf(t, b) - pad)..(maxOf(t, b) + pad)
}

internal fun eraserHits(d: DrawItemRec, x: Float, y: Float, radius: Float, ratio: Float): Boolean {
    val k = 1f / ratio.coerceAtLeast(0.01f)   // a page-height fraction in page widths
    val py = y * k
    fun near(lines: List<List<Pair<Float, Float>>>, pad: Float): Boolean = lines.any { l ->
        if (l.size == 1) segDist(x, py, l[0].first, l[0].second * k, l[0].first, l[0].second * k) <= radius + pad
        else l.zipWithNext().any { (a, b) -> segDist(x, py, a.first, a.second * k, b.first, b.second * k) <= radius + pad }
    }
    val all = d.points.chunked(2).filter { it.size == 2 }.map { it[0] to it[1] }
    val pad = d.strokeWidth / 2f
    return when (d.kind) {
        "ink" -> {
            val lens = if (d.strokeLens.isEmpty()) listOf(all.size) else d.strokeLens.map { it.toInt() }
            var start = 0
            val strokes = lens.map { n -> all.subList(start.coerceAtMost(all.size), (start + n).coerceAtMost(all.size)).also { start += n } }
            near(strokes, (d.widths.maxOrNull() ?: d.strokeWidth) / 2f)
        }
        "line" -> near(listOf(all), pad)
        "rect", "ellipse" -> {
            if (d.rect.size < 4) return false
            val (l, t, r, b) = d.rect
            val outline = if (d.kind == "rect") listOf(l to t, r to t, r to b, l to b, l to t)
            else (0..48).map { i -> val a = 2 * Math.PI * i / 48; ((l + r) / 2f + (r - l) / 2f * cos(a).toFloat()) to ((t + b) / 2f + (b - t) / 2f * sin(a).toFloat()) }
            near(listOf(outline), pad)
        }
        // Text boxes, callouts and stamps (signatures too) are hit anywhere inside their box: before, the eraser passed over them.
        "text", "callout", "stamp" -> insideBox(d, x, y, radius)
        else -> false
    }
}

/** The size in points of a text box for [text] at [fontPt], at most [maxW] wide (long lines wrap). [measure] gives a line's width in points. */
internal fun textBoxPoints(text: String, fontPt: Float, maxW: Float, measure: (String) -> Float): Pair<Float, Float> {
    val pad = 2f * 2f + 2f
    val lines = text.lines()
    val widest = lines.maxOfOrNull { measure(it) } ?: 0f
    val w = (widest + pad).coerceIn(fontPt * 2f, maxW.coerceAtLeast(fontPt * 2f))
    val rows = lines.sumOf { l -> ceil((measure(l) / (w - pad).coerceAtLeast(1f)).toDouble()).toInt().coerceAtLeast(1) }
    return w to rows * fontPt * 1.17f + pad + fontPt * 0.3f
}

/** [rec] moved by ([dx], [dy]) (fractions of the page) and scaled by [zoom] about its centre; a text's font scales with it, a callout keeps its tip. */
internal fun movedRec(rec: AnnotRec, dx: Float, dy: Float, zoom: Float): AnnotRec {
    if (rec.rect.size < 4) return rec
    val (l, t, r, b) = rec.rect
    val w0 = r - l; val h0 = b - t
    // Not smaller than 3 % of the page width, not larger than the page.
    val z = zoom.coerceAtLeast(0.03f / w0.coerceAtLeast(0.001f)).coerceAtMost(1f / maxOf(w0, h0).coerceAtLeast(0.001f))
    val w = w0 * z; val h = h0 * z
    val cx = ((l + r) / 2f + dx).coerceIn(w / 2f, 1f - w / 2f); val cy = ((t + b) / 2f + dy).coerceIn(h / 2f, 1f - h / 2f)
    val text = rec.kind == AnnotType.FREE_TEXT || rec.kind == AnnotType.CALLOUT
    return rec.copy(rect = listOf(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), fontSize = if (text) (rec.fontSize * z).coerceIn(4f, 200f) else rec.fontSize)
}

/**
 * Draw / sign: pen (with stylus pressure), highlighter, lines, arrows, rectangles, ellipses, text boxes, callouts, preset and picture
 * stamps, saved as real PDF annotations that other readers show and can edit; an eraser for marks made here and saved ones.
 */
@Composable
fun AnnotateScreen(uri: Uri, onBack: () -> Unit, onSaved: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    var src by remember { mutableStateOf<PdfSource?>(null) }
    // A private copy of the file: the eraser removes saved annotations here, and Save adds the new ones to it.
    var work by remember { mutableStateOf<File?>(null) }
    var workRev by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }
    val pending = remember { mutableStateListOf<Pending>() }
    val history = remember { mutableStateListOf<Step>() }
    var tool by remember { mutableStateOf(MarkTool.PEN) }
    var ink by remember { mutableIntStateOf(Inks[0]) }
    var penW by remember { mutableFloatStateOf(2.2f) }
    var hlW by remember { mutableFloatStateOf(14f) }
    var penA by remember { mutableFloatStateOf(1f) }
    var hlA by remember { mutableFloatStateOf(0.4f) }
    var placing by remember { mutableStateOf<Pending?>(null) }
    var style by remember { mutableStateOf(false) }
    var shapeMenu by remember { mutableStateOf(false) }
    var textMenu by remember { mutableStateOf(false) }
    var stampMenu by remember { mutableStateOf(false) }
    var askText by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var signSheet by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val eraseLock = remember { Mutex() }
    var pagePts by remember { mutableStateOf(595f to 842f) }
    val hl = tool == MarkTool.HIGHLIGHTER
    val curW = if (hl) hlW else penW
    val curA = if (hl) hlA else penA
    val author = remember { authorOf(ctx).ifBlank { "Voffice" } }

    fun add(p: Pending, place: Boolean = false) { pending += p; history += Step.Added(p); placing = if (place) p else null }
    fun addRec(rec: AnnotRec, place: Boolean = false, pic: ImageBitmap? = null) = add(Pending(page, rec, lookOf(rec, pagePts.first), pic), place)
    fun undo() {
        when (val st = history.removeLastOrNull() ?: return) {
            is Step.Added -> { pending.remove(st.item); if (placing === st.item) placing = null }
            is Step.Removed -> st.items.asReversed().forEach { (i, p) -> pending.add(i.coerceIn(0, pending.size), p) }
            is Step.Erased -> scope.launch {
                eraseLock.withLock { withContext(Dispatchers.IO) { quietly { work?.let { st.before.copyTo(it, overwrite = true) } }; st.before.delete() } }
                workRev++
            }
        }
    }
    /** A stamp of the preset [label] in [rgb], put near the top of the page to be moved and sized. */
    fun stampLabel(label: String, rgb: Int) {
        val (pw, ph) = pagePts
        val w = 0.32f; val h = w * pw / 3.4f / ph
        addRec(PdfAnnotOps.stamp(0.5f - w / 2, 0.25f - h / 2, 0.5f + w / 2, 0.25f + h / 2, label, rgb), place = true)
    }
    /** A picture stamp (a signature), put near the bottom of the page to be moved and sized. */
    fun stampPicture(bmp: Bitmap) {
        val (pw, ph) = pagePts
        val w = 0.3f; val h = (w * pw / ph * bmp.height / bmp.width.coerceAtLeast(1)).coerceAtMost(0.5f)
        addRec(PdfAnnotOps.stamp(0.5f - w / 2, 0.78f - h / 2, 0.5f + w / 2, 0.78f + h / 2, "Signature", 0, picture = bmp), place = true, pic = bmp.asImageBitmap())
    }
    val textPaint = remember { android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    /** Asks for text, then adds a text box with its top left at ([x], [y]), or a callout pointing at [tip] with its box centred there. */
    fun textAt(x: Float, y: Float, tip: Offset?) {
        askText = { text ->
            val (pw, ph) = pagePts
            val font = 14f
            textPaint.textSize = font
            val (bw, bh) = textBoxPoints(text, font, pw * 0.8f) { textPaint.measureText(it) }
            val w = (bw / pw).coerceAtMost(0.95f); val h = (bh / ph).coerceAtMost(0.9f)
            if (tip == null) {
                val l = x.coerceIn(0f, 1f - w); val t = y.coerceIn(0f, 1f - h)
                addRec(PdfAnnotOps.freeText(l, t, l + w, t + h, text, font, ink and 0xFFFFFF, 1f, 0f), place = true)
            } else {
                val l = (x - w / 2).coerceIn(0f, 1f - w); val t = (y - h / 2).coerceIn(0f, 1f - h)
                addRec(PdfAnnotOps.callout(tip.x, tip.y, l, t, l + w, t + h, text, font, ink and 0xFFFFFF), place = true)
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { loadSignature(ctx, u) }.getOrNull() }
            if (bmp == null) error = ctx.getString(R.string.cant_read_image)
            else { stampPicture(bmp); withContext(Dispatchers.IO) { quietly { SavedSignatures.save(ctx, bmp) } } }   // kept for the next document
        }
    }

    LaunchedEffect(uri) {
        try {
            val s = withContext(Dispatchers.IO) { PdfSource.open(ctx, uri) }
            src = s
            work = withContext(Dispatchers.IO) { ctx.copyToCache(s.effectiveUri, "annot_${System.nanoTime()}.pdf") }
        }
        catch (e: PasswordRequired) { error = ctx.getString(R.string.pdf_protected_unlock_first) } catch (e: Throwable) { error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_read_pdf_msg)) }
    }
    DisposableEffect(Unit) { onDispose { src?.close(); work?.delete(); history.forEach { (it as? Step.Erased)?.before?.delete() } } }
    LaunchedEffect(src, page) { src?.let { s -> pagePts = withContext(Dispatchers.IO) { runCatching { s.pagePoints(page) }.getOrDefault(595f to 842f) } } }
    LaunchedEffect(page) { placing = null }
    val total = src?.pageCount ?: 0
    val dirty = pending.isNotEmpty() || history.any { it is Step.Erased }
    val leave = rememberLeaveGuard(dirty && !saving, onBack)   // marks not saved yet are not lost to a stray Back

    fun save() {
        val w = work ?: return
        saving = true
        val byPage = pending.groupBy { it.page }.mapValues { (_, l) -> l.map { it.rec } }.toSortedMap()
        scope.launch {
            val r = eraseLock.withLock {
                withContext(Dispatchers.IO) {
                    runCatching {
                        var cur = w
                        val temps = mutableListOf<File>()
                        try {
                            for ((pg, recs) in byPage) {
                                val out = File(ctx.cacheDir, "annot_out_${System.nanoTime()}.pdf").also { temps += it }
                                PdfAnnotOps.add(cur.path, pg, recs, author, out.path)
                                cur = out
                            }
                            // "(signed)" only when a signature picture was placed; ink, shapes and text alone are an edit.
                            val dst = uniqueFile(ctx.libraryDir(), ctx.queryMeta(uri).name.substringBeforeLast('.') + (if (pending.any { it.pic != null }) " (signed).pdf" else " (edited).pdf"))
                            cur.copyTo(dst, overwrite = true)
                            ctx.publish(dst)
                        } finally { temps.forEach { it.delete() } }
                    }
                }
            }
            saving = false
            // A failed save keeps the marks on screen (the error screen would hide them): it is said in a short message instead.
            r.onSuccess { if (pending.any { p -> p.pic != null }) Stamps.land(ctx, R.string.stamp_signed); onSaved(it) }.onFailure { ctx.saveFailed() }
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.draw_sign), Modifier.screenTitle(), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { ExIconButton(onClick = leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
            actions = {
                if (placing != null) ExIconButton(onClick = { placing?.let { p -> pending.remove(p); history.removeAll { it is Step.Added && it.item === p } }; placing = null }) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.annot_remove_item))
                }
                ExIconButton(onClick = ::undo, enabled = history.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                ExButton(enabled = dirty && !saving && work != null, modifier = Modifier.padding(end = 8.dp), onClick = { placing = null; save() }) {
                    Text(if (saving) stringResource(R.string.saving) else stringResource(R.string.save))
                }
            })
    }, bottomBar = {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(belowTheBar()).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // On a phone held sideways a colour tap also closes the panel, so the page is back at once (little height is left with it open).
            if (style) StylePanel(ink, { ink = it; if (win.shortH) style = false }, curW, if (hl) 4f..30f else 0.5f..12f, { if (hl) hlW = it else penW = it }, curA, { if (hl) hlA = it else penA = it }, wide = win.shortH)
            HorizontalFloatingToolbar(expanded = true, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
                leadingContent = { ExIconButton(onClick = { page = (page - 1).coerceAtLeast(0) }, enabled = page > 0) { Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.previous_page)) } },
                trailingContent = { ExIconButton(onClick = { page = (page + 1).coerceAtMost(total - 1) }, enabled = page < total - 1) { Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.next_page)) } },
                content = {
                    // On a narrow phone the tools scroll sideways instead of pushing the page buttons off the toolbar.
                    Row(Modifier.widthIn(max = (win.widthDp - 136).coerceAtLeast(160).dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        // The page number opens Go to page (only one page at a time could be stepped: 39 taps to reach page 40).
                        var goTo by remember { mutableStateOf(false) }
                        ExTextButton(onClick = { goTo = true }) { Text(pageOf(page + 1, total), style = MaterialTheme.typography.labelLarge.counterDirection()) }
                        if (goTo) GoToPageDialog(total, { page = it }) { goTo = false }
                        val pick: (MarkTool) -> Unit = { t -> tool = t; placing = null }
                        // Signing is the main reason to open this screen: Signatures has its own button, first (it was the last item of Stamps).
                        ExIconButton(onClick = { signSheet = true }) { Icon(Icons.Rounded.Gesture, stringResource(R.string.signatures)) }
                        ExIconToggle(checked = tool == MarkTool.PEN, onCheckedChange = { pick(MarkTool.PEN) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.pen)) }
                        ExIconToggle(checked = hl, onCheckedChange = { pick(MarkTool.HIGHLIGHTER) }) { Icon(Icons.Rounded.Highlight, stringResource(R.string.highlighter)) }
                        Box {
                            val shape = tool in listOf(MarkTool.LINE, MarkTool.ARROW, MarkTool.RECT, MarkTool.ELLIPSE)
                            ExIconToggle(checked = shape, onCheckedChange = { shapeMenu = true }) {
                                Icon(when (tool) { MarkTool.LINE -> Icons.Rounded.HorizontalRule; MarkTool.ARROW -> Icons.Rounded.NorthEast; MarkTool.RECT -> Icons.Rounded.CropSquare
                                    MarkTool.ELLIPSE -> Icons.Rounded.RadioButtonUnchecked; else -> Icons.Rounded.Category }, stringResource(R.string.shapes))
                            }
                            DropdownMenu(shapeMenu, { shapeMenu = false }) {
                                listOf(MarkTool.LINE, MarkTool.ARROW, MarkTool.RECT, MarkTool.ELLIPSE).forEach { t ->
                                    DropdownMenuItem(text = { Text(stringResource(t.label)) }, onClick = { pick(t); shapeMenu = false }, trailingIcon = { if (t == tool) Icon(Icons.Rounded.Check, null) })
                                }
                            }
                        }
                        Box {
                            ExIconToggle(checked = tool == MarkTool.TEXT || tool == MarkTool.CALLOUT, onCheckedChange = { textMenu = true }) {
                                Icon(if (tool == MarkTool.CALLOUT) Icons.Rounded.ChatBubbleOutline else Icons.Rounded.TextFields, stringResource(R.string.text))
                            }
                            DropdownMenu(textMenu, { textMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.text_box)) }, leadingIcon = { Icon(Icons.Rounded.TextFields, null) },
                                    onClick = { pick(MarkTool.TEXT); textMenu = false })
                                DropdownMenuItem(text = { Text(stringResource(R.string.annot_callout)) }, leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, null) },
                                    onClick = { pick(MarkTool.CALLOUT); textMenu = false })
                            }
                        }
                        Box {
                            ExIconButton(onClick = { stampMenu = true }) { Icon(Icons.Rounded.Approval, stringResource(R.string.annot_stamps)) }
                            DropdownMenu(stampMenu, { stampMenu = false }) {
                                PresetStamps.forEach { (label, name, rgb) ->
                                    DropdownMenuItem(text = { Text(stringResource(name)) }, leadingIcon = { Icon(Icons.Rounded.Approval, null, tint = readable(Color(0xFF000000.toInt() or rgb), MaterialTheme.colorScheme.surfaceContainer)) },
                                        onClick = { stampMenu = false; tool = MarkTool.PEN; stampLabel(label, rgb) })
                                }
                            }
                        }
                        ExIconToggle(checked = tool == MarkTool.ERASER, onCheckedChange = { pick(MarkTool.ERASER) }) { Icon(Icons.Rounded.CleaningServices, stringResource(R.string.annot_eraser)) }
                        // The colour button had no name for TalkBack; it opens the ink colour and size panel.
                        val inkLabel = stringResource(R.string.pick_ink_colour)
                        ExIconToggle(checked = style, onCheckedChange = { style = it }, modifier = Modifier.semantics { contentDescription = inkLabel }) {
                            Box(Modifier.size(22.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).background(Color(ink))
                                .border(2.dp, MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch))
                        }
                        if (placing != null) ExIconButton(onClick = { placing = null }) { Icon(Icons.Rounded.Check, stringResource(R.string.annot_done_placing)) }
                    }
                })
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
            // Text boxes and callouts start on the page: a short line says how.
            val hint = when { placing != null -> R.string.annot_place_hint; tool == MarkTool.TEXT -> R.string.annot_text_hint; tool == MarkTool.CALLOUT -> R.string.annot_callout_hint; else -> 0 }
            if (hint != 0 && src != null) Surface(Modifier.align(Alignment.TopCenter).padding(top = 4.dp).zIndex(1f), shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text(stringResource(hint), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
            val s = src
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_annotate), error!!, action = { ExButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
                s == null -> LoadingIndicator(Modifier.size(64.dp))
                else -> key(page) {
                    val ratio by produceState(0.707f, s, page) { value = withContext(Dispatchers.IO) { runCatching { s.ratio(page) }.getOrDefault(0.707f) } }
                    val bmp by produceState<Bitmap?>(null, s, page) { value = withContext(Dispatchers.IO) { runCatching { s.render(page, 1400) }.getOrNull() } }
                    val saved by produceState<PageAnnots?>(null, work, workRev, page) {
                        val f = work ?: return@produceState
                        value = eraseLock.withLock { withContext(Dispatchers.IO) { runCatching { readPageAnnots(f.path, page) }.getOrNull() } }
                    }
                    var size by remember { mutableStateOf(IntSize(1, 1)) }
                    var live by remember { mutableStateOf<DrawItemRec?>(null) }
                    var eraserAt by remember { mutableStateOf<Offset?>(null) }
                    val st = rememberUpdatedState(Triple(tool, ink, curW to curA))
                    val pl = placing
                    // Two fingers zoom (up to 5x) and move the page, so a small signature line or one word can be hit; one finger draws.
                    var zoom by remember { mutableFloatStateOf(1f) }
                    var pan by remember { mutableStateOf(Offset.Zero) }
                    Box(Modifier.padding(12.dp).aspectRatio(ratio).pinchToZoom(pl == null, { zoom }, { pan }) { z, o -> zoom = z; pan = o }
                        .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }
                        .background(Color.White).onSizeChanged { size = it }
                        .pointerInput(pl != null) {
                            if (pl != null) detectTransformGestures { _, pan, zoom, _ ->
                                val p = placing ?: return@detectTransformGestures
                                p.rec = movedRec(p.rec, pan.x / size.width, pan.y / size.height, zoom); p.look = lookOf(p.rec, pagePts.first)
                            } else awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                val (t, colour, wa) = st.value
                                val (bw, alpha) = wa
                                val stylus = down.type == PointerType.Stylus
                                val rgb = colour and 0xFFFFFF
                                val w = size.width.toFloat().coerceAtLeast(1f); val h = size.height.toFloat().coerceAtLeast(1f)
                                fun frac(o: Offset) = (o.x / w).coerceIn(0f, 1f) to (o.y / h).coerceIn(0f, 1f)
                                val pts = mutableListOf(frac(down.position))
                                val widths = mutableListOf(pressureWidth(bw, down.pressure, stylus))
                                var end = down.position
                                var moved = false
                                val removed = mutableListOf<Pair<Int, Pending>>()
                                val erasePts = mutableListOf<Pair<Float, Float>>()
                                val r = 0.012f
                                fun eraseAt(f: Pair<Float, Float>) {
                                    if (erasePts.lastOrNull()?.let { abs(it.first - f.first) + abs(it.second - f.second) < r * 0.6f } == true) return
                                    erasePts += f
                                    for (p in pending.toList()) {
                                        if (p.page != page || !eraserHits(p.look, f.first, f.second, r, ratio)) continue
                                        removed += pending.indexOf(p) to p; pending.remove(p)
                                    }
                                }
                                fun preview(): DrawItemRec? = when (t) {
                                    MarkTool.PEN, MarkTool.HIGHLIGHTER -> lookOf(PdfAnnotOps.ink(listOf(pts), if (stylus && t == MarkTool.PEN) listOf(widths) else null, bw, rgb, alpha, t == MarkTool.HIGHLIGHTER), pagePts.first)
                                    MarkTool.LINE, MarkTool.ARROW -> if (!moved) null else frac(end).let { (ex, ey) -> lookOf(PdfAnnotOps.line(pts[0].first, pts[0].second, ex, ey, bw, rgb, alpha, t == MarkTool.ARROW), pagePts.first) }
                                    MarkTool.RECT, MarkTool.ELLIPSE -> if (!moved) null else frac(end).let { (ex, ey) -> lookOf(PdfAnnotOps.shape(t == MarkTool.ELLIPSE, pts[0].first, pts[0].second, ex, ey, bw, rgb, alpha), pagePts.first) }
                                    MarkTool.CALLOUT -> if (!moved) null else frac(end).let { (ex, ey) -> lookOf(PdfAnnotOps.line(pts[0].first, pts[0].second, ex, ey, 1f, rgb, 1f, false).copy(arrowStart = true), pagePts.first) }
                                    else -> null
                                }
                                if (t == MarkTool.ERASER) { eraserAt = down.position; eraseAt(pts[0]) }
                                live = preview()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    if (ev.changes.count { it.pressed } > 1) { pts.clear(); break }   // two fingers: not a mark
                                    if (!moved && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                    c.consume()
                                    end = c.position
                                    when (t) {
                                        MarkTool.PEN, MarkTool.HIGHLIGHTER -> { pts += frac(c.position); widths += pressureWidth(bw, c.pressure, stylus) }
                                        MarkTool.ERASER -> { eraserAt = c.position; eraseAt(frac(c.position)) }
                                        else -> {}
                                    }
                                    live = preview()
                                }
                                live = null; eraserAt = null
                                // A tap on a placed text box, callout, stamp or signature selects it again, to move, resize or delete it
                                // (before, only Undo could take back one placed in the wrong spot, and Undo also took later marks).
                                if (!moved && t != MarkTool.ERASER && pts.isNotEmpty()) {
                                    val (tx, ty) = pts[0]
                                    val hit = pending.lastOrNull { it.page == page && it.look.kind in setOf("text", "callout", "stamp") && insideBox(it.look, tx, ty) }
                                    if (hit != null) { placing = hit; return@awaitEachGesture }
                                }
                                if (pts.isEmpty()) {
                                    removed.asReversed().forEach { (i, p) -> pending.add(i.coerceIn(0, pending.size), p) }
                                    return@awaitEachGesture
                                }
                                val (sx, sy) = pts[0]; val (ex, ey) = frac(end)
                                when (t) {
                                    MarkTool.PEN, MarkTool.HIGHLIGHTER -> addRec(PdfAnnotOps.ink(listOf(pts.toList()), if (stylus && t == MarkTool.PEN) listOf(widths.toList()) else null, bw, rgb, alpha, t == MarkTool.HIGHLIGHTER))
                                    MarkTool.LINE, MarkTool.ARROW -> if (moved) addRec(PdfAnnotOps.line(sx, sy, ex, ey, bw, rgb, alpha, t == MarkTool.ARROW))
                                    MarkTool.RECT, MarkTool.ELLIPSE -> if (moved && abs(ex - sx) > 0.005f && abs(ey - sy) > 0.005f) addRec(PdfAnnotOps.shape(t == MarkTool.ELLIPSE, sx, sy, ex, ey, bw, rgb, alpha))
                                    MarkTool.TEXT -> if (!moved) textAt(sx, sy, null)
                                    MarkTool.CALLOUT -> if (moved) textAt(ex, ey, Offset(sx, sy)) else textAt((sx + 0.18f).coerceAtMost(0.85f), (sy - 0.08f).coerceAtLeast(0.05f), Offset(sx, sy))
                                    MarkTool.ERASER -> {
                                        if (removed.isNotEmpty()) history += Step.Removed(removed.toList())
                                        val f = work
                                        val at = erasePts.toList()
                                        if (f != null && saved?.items?.isNotEmpty() == true) scope.launch {
                                            val before = eraseLock.withLock {
                                                withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val copy = File(ctx.cacheDir, "annot_undo_${System.nanoTime()}.pdf").also { f.copyTo(it, overwrite = true) }
                                                        var n = 0
                                                        for ((x, y) in at) {
                                                            val out = File(ctx.cacheDir, "annot_erase_${System.nanoTime()}.pdf")
                                                            try { if (PdfAnnotOps.eraseAt(f.path, page, x, y, r, out.path) > 0) { out.copyTo(f, overwrite = true); n++ } } finally { out.delete() }
                                                        }
                                                        if (n > 0) copy else { copy.delete(); null }
                                                    }.getOrNull()
                                                }
                                            }
                                            if (before != null) { history += Step.Erased(before); workRev++ }
                                        }
                                    }
                                }
                            }
                        }) {
                        bmp?.let { Image(it.asImageBitmap(), stringResource(R.string.page_n, page + 1), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                        Canvas(Modifier.fillMaxSize()) {
                            saved?.let { drawAnnots(it.items, it.pictures) }
                            pending.filter { it.page == page }.forEach { p -> drawAnnots(listOf(p.look), p.pic?.let { mapOf(0 to it) } ?: emptyMap()) }
                            live?.let { drawAnnots(listOf(it)) }
                            pl?.look?.rect?.takeIf { it.size >= 4 }?.let { (l, t, r, b) ->
                                drawRect(Color(0xFF2F5DD0), Offset(l * size.width - 4f, t * size.height - 4f), androidx.compose.ui.geometry.Size((r - l) * size.width + 8f, (b - t) * size.height + 8f),
                                    style = DrawStroke(2.dp.toPx()))
                            }
                            eraserAt?.let { drawCircle(Color(0x99000000), 0.012f * size.width, it, style = DrawStroke(1.5.dp.toPx())) }
                        }
                    }
                }
            }
        }
    }
    if (signSheet) SignatureSheet(ink, onPick = { signSheet = false; stampPicture(it) }, onImport = { signSheet = false; picker.launch(arrayOf("image/*")) }, onDismiss = { signSheet = false })
    askText?.let { done ->
        var t by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }   // kept when the phone turns
        AlertDialog(onDismissRequest = { askText = null }, title = { Text(stringResource(R.string.add_text)) },
            text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.text)) }, minLines = 2) },
            confirmButton = { ExButton(enabled = t.isNotBlank(), onClick = { askText = null; done(t.trimEnd()) }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { ExTextButton(onClick = { askText = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

/** Colour, thickness and opacity of the current tool. */
@Composable
private fun StylePanel(ink: Int, onInk: (Int) -> Unit, width: Float, range: ClosedFloatingPointRange<Float>, onWidth: (Float) -> Unit, alpha: Float, onAlpha: (Float) -> Unit,
                       wide: Boolean = false) {
    // On a short window (a phone held sideways) the two sliders sit side by side, so the panel takes half the height and leaves
    // room for the page (it was very small with the panel open).
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 3.dp,
        modifier = Modifier.widthIn(max = if (wide) 760.dp else 420.dp).padding(horizontal = 16.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = if (wide) 6.dp else 12.dp)) {
            // 48dp touch areas, each colour said by name, and the chosen one said as selected (all five were "Pick ink colour").
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Inks.forEach { c ->
                    val name = colourName(c)
                    Box(Modifier.size(48.dp).selectable(selected = c == ink, role = androidx.compose.ui.semantics.Role.RadioButton) { onInk(c) }
                        .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(if (c == ink) 32.dp else 28.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).background(Color(c))
                            .pickRing(c == ink, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch))
                    }
                }
            }
            @Composable fun thickness(m: Modifier) = Column(m) {
                Text(stringResource(R.string.annot_thickness_pt, width), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = if (wide) 0.dp else 8.dp))
                ExSlider(width.coerceIn(range), onWidth, valueRange = range)
            }
            @Composable fun opacity(m: Modifier) = Column(m) {
                Text(stringResource(R.string.annot_opacity_percent, (alpha * 100).toInt()), style = MaterialTheme.typography.labelLarge)
                ExSlider(alpha, onAlpha, valueRange = 0.1f..1f)
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { thickness(Modifier.weight(1f)); opacity(Modifier.weight(1f)) }
            else { thickness(Modifier); opacity(Modifier) }
        }
    }
}

/** Loads a photo or scan of a signature and makes the paper background transparent so only the ink is stamped. */
private fun loadSignature(ctx: android.content.Context, uri: Uri): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1; while (bounds.outWidth / sample > 1200) sample *= 2
    val src = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        ?: throw java.io.IOException("Unreadable image")
    val w = src.width; val h = src.height; val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
    var hasAlpha = false
    for (c in px) if (AColor.alpha(c) < 250) { hasAlpha = true; break }
    if (!hasAlpha) for (i in px.indices) {
        val c = px[i]; val lum = (AColor.red(c) * 299 + AColor.green(c) * 587 + AColor.blue(c) * 114) / 1000
        val a = ((225 - lum) * 255 / 85).coerceIn(0, 255) // white paper -> transparent, dark ink -> opaque
        px[i] = AColor.argb(a, AColor.red(c), AColor.green(c), AColor.blue(c))
    }
    val out = createBitmap(w, h, Bitmap.Config.ARGB_8888); out.setPixels(px, 0, w, 0, 0, w, h)
    if (out !== src) src.recycle()
    return out
}
