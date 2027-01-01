package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.togetherWith

import `in`.visheshraghuvanshi.voffice.core.copyToCache
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import `in`.visheshraghuvanshi.voffice.core.Printing
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.annotation.StringRes
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.ui.zIndex
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.findRootCoordinates
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.prefs
import kotlin.math.abs
import kotlin.math.ceil
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.res.pluralStringResource

private sealed interface VState {
    data object Loading : VState
    data class Need(val wrong: Boolean) : VState
    data class Fail(val msg: String) : VState
    data class Ready(val src: PdfSource) : VState
}

/** How big a page is drawn: the reader's own choice ([Auto]), the full width of the window, or the whole page in view. */
enum class PageFit { Auto, Width, Page }

/**
 * The zoom that makes a page (or a spread of [spread] pages) as wide as the cells it sits in. Each cell is [cellW] x [cellH] and a page
 * of width/height [ratio] is fitted inside it, so a page taller than its cell is shown narrower; at least 1 (no zooming out).
 */
internal fun fitWidthScale(cellW: Float, cellH: Float, ratio: Float): Float {
    if (cellW <= 0f || cellH <= 0f || ratio <= 0f) return 1f
    val shownW = minOf(cellW, cellH * ratio)
    return (cellW / shownW).coerceIn(1f, 5f)
}

/** The page width of the scrolling layout that shows one whole page of width/height [ratio] in a [w] x [h] viewer (both less the margins). */
internal fun fitPageWidth(w: Float, h: Float, ratio: Float): Float = if (!ratio.isFinite() || ratio <= 0f || !w.isFinite() || !h.isFinite()) w.coerceAtLeast(0f) else minOf(w, h * ratio).coerceAtLeast(0f)

enum class ReadMode(@StringRes val label: Int) { Continuous(R.string.read_mode_scroll), Single(R.string.read_mode_single), TwoUp(R.string.read_mode_two_up) }

class ZoomState {
    var scale by mutableFloatStateOf(1f); var offsetX by mutableFloatStateOf(0f); var offsetY by mutableFloatStateOf(0f)
    /** True while the user drags to select text, so the pinch and pan handler leaves the moves to the page. */
    var selecting = false
    /** The size of the zoomed box in pixels, for keeping the panned view inside it (0: not known yet). */
    var boxW = 0f; var boxH = 0f
    /** The size of what is shown inside the box when it is smaller (a picture fitted with bands above or beside it; 0: fills the box). */
    var fitW = 0f; var fitH = 0f
    /** How far the view can pan from the centre: up to the edges of what is shown, never into the empty bands around it. */
    val maxX get() = (((if (fitW > 0f) fitW else boxW) * scale - boxW) / 2f).coerceAtLeast(0f)
    val maxY get() = (((if (fitH > 0f) fitH else boxH) * scale - boxH) / 2f).coerceAtLeast(0f)
    /** Pans vertically too (a single page or picture); false where a list scrolls instead. */
    var panY = false
    fun reset() { scale = 1f; offsetX = 0f; offsetY = 0f }
    /** Zooms to [to] (1× to 5×) keeping the point [focus] (pixels in the box, null: the centre) where it is on screen. */
    fun zoomTo(to: Float, focus: androidx.compose.ui.geometry.Offset? = null) {
        if (!to.isFinite()) return
        val next = to.coerceIn(1f, 5f)
        if (next <= 1.02f) { reset(); return }
        val f = next / scale
        if (focus != null && boxW > 0f) {
            val fx = focus.x - boxW / 2f; val fy = focus.y - boxH / 2f
            offsetX = fx - (fx - offsetX) * f
            offsetY = fy - (fy - offsetY) * f
        } else { offsetX *= f; offsetY *= f }
        scale = next; clamp()
    }
    fun panBy(dx: Float, dy: Float) { if (dx.isFinite()) offsetX += dx; if (panY && dy.isFinite()) offsetY += dy; clamp() }

    /**
     * A vertical drag of [dy] screen pixels on a zoomed list. The list scrolls ([scroll] gets the list delta and returns what it used,
     * as LazyListState.dispatchRawDelta does). Where the list cannot scroll further (the top of the first page, the end of the last
     * one), the zoomed view pans instead, so those edges can be reached; a drag back first undoes that pan, then scrolls the list.
     */
    fun dragList(dy: Float, scroll: (Float) -> Float) {
        var rest = dy
        if (offsetY != 0f && rest != 0f && (offsetY > 0f) != (rest > 0f)) {
            val back = minOf(abs(rest), abs(offsetY))
            offsetY -= back * kotlin.math.sign(offsetY); rest -= back * kotlin.math.sign(rest)
        }
        if (rest != 0f) {
            val used = scroll(-rest / scale)
            val left = rest + used * scale
            if (abs(left) > 0.01f) offsetY += left
        }
        clamp()
    }
    private fun clamp() {
        offsetX = if (boxW > 0f) offsetX.coerceIn(-maxX, maxX) else 0f
        offsetY = if (boxH > 0f) offsetY.coerceIn(-maxY, maxY) else 0f
    }
    /** Double tap: zoom in on the tapped point, or back to the whole page. */
    fun toggle(at: androidx.compose.ui.geometry.Offset, zoomed: Float = 2.5f) { if (scale > 1.2f) reset() else zoomTo(zoomed, at) }
}

/** Applies [z] to what this modifier draws (scale about the centre, then the pan). */
fun Modifier.zoomed(z: ZoomState) = graphicsLayer { scaleX = z.scale; scaleY = z.scale; translationX = z.offsetX; translationY = z.offsetY }

/** Ctrl + mouse wheel (or touchpad scroll) zooms at the pointer, as in desktop viewers; plain scrolling still scrolls. */
fun Modifier.ctrlWheelZoom(z: ZoomState) = pointerInput(z) {
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (ev.type == PointerEventType.Scroll && (ev.keyboardModifiers.isCtrlPressed || ev.keyboardModifiers.isMetaPressed)) {
                val c = ev.changes.firstOrNull()
                val dy = c?.scrollDelta?.y ?: 0f
                if (dy != 0f) z.zoomTo(z.scale * if (dy < 0) 1.1f else 1f / 1.1f, c?.position)
                ev.changes.forEach { it.consume() }
            }
        }
    }
}

/**
 * Pinch to zoom (about the fingers) + pan. Single-finger drags stay with the list or pager unless already zoomed in. With no [list],
 * a zoomed view pans up and down too; with a list, up and down scrolls the list, and pans the view at the list's two ends.
 */
fun Modifier.pinchZoom(z: ZoomState, list: LazyListState?, width: Float, height: Float = 0f, onEdge: ((Int) -> Unit)? = null) = onSizeChanged { z.boxW = it.width.toFloat(); z.boxH = it.height.toFloat(); z.panY = list == null }
    .ctrlWheelZoom(z).pointerInput(width, height, onEdge) {
    val edgePx = 72.dp.toPx()
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // How far one finger pushed sideways past the edge of the zoomed page (a pager cannot swipe while zoomed). Only a drag that
        // starts with the page already at that edge turns it, so a pan to the edge never turns the page by itself.
        var over = 0f; var pinched = false
        val edgeX = z.maxX
        val atLeft = z.scale > 1.02f && z.offsetX >= edgeX - 1f; val atRight = z.scale > 1.02f && z.offsetX <= -edgeX + 1f
        do {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = ev.changes.count { it.pressed }
            if (!z.selecting && (pressed >= 2 || z.scale > 1.02f)) {
                val zoom = ev.calculateZoom(); val pan = ev.calculatePan()
                if (pressed >= 2) { pinched = true; over = 0f }
                if (pressed >= 2 && zoom != 1f) z.zoomTo(z.scale * zoom, ev.calculateCentroid(useCurrent = true).takeIf { it.isSpecified })
                val before = z.offsetX
                z.panBy(pan.x, pan.y)
                if (pressed == 1 && !pinched) over += pan.x - (z.offsetX - before)
                if (list != null) z.dragList(pan.y) { list.dispatchRawDelta(it) }
                ev.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (ev.changes.any { it.pressed })
        // A clear push past the left or right edge turns to the previous or next page, as in other readers.
        if (onEdge != null && over < -edgePx && atRight) onEdge(1)
        if (onEdge != null && over > edgePx && atLeft) onEdge(-1)
    }
}

/** Invert + 180° hue rotation: light/dark flips but colours keep their hue, so photos and charts stay recognisable. */
private val Invert = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.574f, -1.430f, -0.144f, 0f, 255f,
    -0.426f, -0.430f, -0.144f, 0f, 255f,
    -0.426f, -1.430f, 0.856f, 0f, 255f,
    0f, 0f, 0f, 1f, 0f)))
private val Sepia = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.62f, 0.31f, 0.07f, 0f, 0f, 0.28f, 0.66f, 0.06f, 0f, 0f, 0.22f, 0.43f, 0.35f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
private val Dim = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    0.72f, 0f, 0f, 0f, 0f, 0f, 0.72f, 0f, 0f, 0f, 0f, 0f, 0.72f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
val PageModes = listOf(R.string.as_printed, R.string.sepia, R.string.dim, R.string.invert)

val PdfToolList = listOf(
    Triple("organize", R.string.organize_pages, Icons.Rounded.ViewModule),
    Triple("annotate", R.string.draw_sign, Icons.Rounded.Draw),
    Triple("form", R.string.fill_form, Icons.Rounded.EditNote),
    Triple("redact", R.string.redact, Icons.Rounded.VisibilityOff),
    Triple("SPLIT", R.string.split, Icons.AutoMirrored.Rounded.CallSplit),
    Triple("EXTRACT", R.string.extract_pages, Icons.Rounded.ContentCut),
    Triple("DELETE", R.string.delete_pages, Icons.Rounded.DeleteSweep),
    Triple("ROTATE", R.string.rotate, Icons.AutoMirrored.Rounded.RotateRight),
    Triple("COMPRESS", R.string.compress, Icons.Rounded.Compress),
    Triple("PROTECT", R.string.protect, Icons.Rounded.Lock),
    Triple("WATERMARK", R.string.watermark, Icons.Rounded.WaterDrop),
    Triple("NUMBERS", R.string.page_numbers, Icons.Rounded.Tag),
    Triple("TEXT", R.string.extract_text, Icons.AutoMirrored.Rounded.Article),
    Triple("TO_IMAGES", R.string.save_as_images, Icons.Rounded.Image),
    Triple("CROP", R.string.crop_pages, Icons.Rounded.Crop),
    Triple("PROPERTIES", R.string.pdf_properties, Icons.Rounded.Info),
    Triple("TO_WORD", R.string.pdf_to_word, Icons.Rounded.Description),
    Triple("TO_EXCEL", R.string.pdf_to_excel, Icons.Rounded.TableChart),
)

@Composable
fun PdfViewerScreen(uri: Uri, onBack: () -> Unit, onTool: (String, Uri) -> Unit, closeIcon: Boolean = false) {
    val ctx = LocalContext.current
    val win = LocalWin.current
    val scope = rememberCoroutineScope()
    // Messages are snackbars in the screen, not toasts over it.
    val snack = remember { SnackbarHostState() }
    fun say(m: String) { scope.launch { snack.showSnackbar(m) } }
    val settings by ctx.prefs.settings.collectAsState(Settings())
    // Bookmark and comment changes are saved to an edited copy in the library; the viewer then shows that copy ([shown]).
    var edited by remember(uri) { mutableStateOf<Uri?>(null) }
    var editRev by remember(uri) { mutableIntStateOf(0) }
    val shown = edited ?: uri
    val meta = remember(shown, editRev) { ctx.queryMeta(shown) }
    var password by remember(uri) { mutableStateOf<String?>(null) }
    var state by remember(uri, password) { mutableStateOf<VState>(VState.Loading) }
    var keepPage by remember(uri) { mutableIntStateOf(-1) }

    LaunchedEffect(shown, editRev, password) {
        if (editRev == 0) state = VState.Loading
        state = withContext(Dispatchers.IO) {
            try { VState.Ready(PdfSource.open(ctx, shown, if (edited != null) null else password)) }
            catch (e: PasswordRequired) { VState.Need(false) }
            catch (e: WrongPassword) { VState.Need(true) }
            catch (e: Throwable) { VState.Fail(ctx.openFailure(shown, e, ctx.getString(R.string.file_cant_be_opened))) }
        }
        if (state is VState.Ready) ctx.recordOpened(shown)
        // The renderer refused this damaged file; the pages come from a copy that the core repaired. Say so once.
        if ((state as? VState.Ready)?.src?.repaired == true && editRev == 0) say(ctx.getString(R.string.pdf_repaired_copy))
    }
    val current0 = state   // capture: onDispose must close the source that was *replaced*, not the new one
    DisposableEffect(current0) { onDispose { (current0 as? VState.Ready)?.src?.close() } }
    KeepScreenOn()

    val saveCopy = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        if (dst != null) { val src = (state as? VState.Ready)?.src?.effectiveUri ?: uri
            scope.exportFile(ctx, dst, ctx.getString(R.string.saved), { say(it) }) { o -> ctx.contentResolver.openInputStream(src)!!.use { it.copyTo(o) } } }
    }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var hitMap by remember { mutableStateOf<Map<Int, List<NRect>>>(emptyMap()) }
    // System Back closes the search first, as the top-bar arrow does (it left the whole PDF).
    androidx.activity.compose.BackHandler(searching) { searching = false; hitMap = emptyMap(); query = "" }
    val hits = remember(hitMap) { hitMap.keys.toList() }
    var hitIdx by remember { mutableIntStateOf(0) }
    var noMatch by remember { mutableStateOf(false) }
    var current by rememberSaveable(uri) { mutableIntStateOf(0) }
    var jump by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var modeSel by remember { mutableStateOf(ReadMode.Continuous) }
    // The page appearance is a reading choice, never a side-effect of the app theme.
    var readMode by remember(settings.pageMode) { mutableIntStateOf(settings.pageMode) }
    val tint: ColorFilter? = when (readMode) { 1 -> Sepia; 2 -> Dim; 3 -> Invert; else -> null }
    var showModes by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    var pageText by remember { mutableStateOf<String?>(null) }
    var showPanel by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var linkAsk by remember { mutableStateOf<String?>(null) }
    var showAnnots by remember { mutableStateOf(false) }
    var fit by rememberSaveable(uri) { mutableStateOf(PageFit.Auto) }
    var fitTick by remember { mutableLongStateOf(0L) }
    var fitRatio by rememberSaveable(uri) { mutableFloatStateOf(0.707f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { quietly { focus.requestFocus() } }
    // The counter shows the target at once; the reader then scrolls there and keeps the counter on the page that fills the screen most.
    fun go(p: Int) { current = p.coerceAtLeast(0); jump = p to System.nanoTime() }
    // The page bar: full, small (only the page count), or hidden. Scrolling or 3.5 s with no use makes it small, so it covers little
    // of the page; a tap on the page hides it or brings it back; a tap on the small count opens it again.
    val bar = rememberPageBar(uri.toString())
    HandoffEffect(uri, Kind.PDF, current)
    val ready = state as? VState.Ready
    LaunchedEffect(ready) { if (ready != null) Handoff.takePending()?.let { go(it.first) } }
    LaunchedEffect(ready) { if (ready != null && keepPage >= 0) { go(keepPage.coerceAtMost(ready.src.pageCount - 1)); keepPage = -1 } }
    // Opening a PDF again goes back to the page where the reader stopped (kept for the last 100 files).
    var resumed by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (ready == null || resumed) return@LaunchedEffect
        val p = ctx.prefs.position(uri.toString())
        resumed = true
        if (p in 1 until ready.src.pageCount && jump == null) go(p)
    }
    LaunchedEffect(current, resumed) { if (resumed) { kotlinx.coroutines.delay(1500); ctx.prefs.setPosition(uri.toString(), current) } }
    var editing by remember { mutableStateOf(false) }
    /** Runs [op] on the shown file; the first change makes "<name> (edited).pdf" in the library, later ones overwrite it. */
    fun applyEdit(op: PdfEdit) {
        val r = ready ?: return
        // One change at a time (each writes the whole file): a second tap during it is said, not lost without a word.
        if (editing) { say(ctx.getString(R.string.wait_for_change)); return }
        editing = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = java.io.File(ctx.cacheDir, "edit_${System.nanoTime()}.pdf")
                    try {
                        op(r.src.effectiveUri, tmp)
                        val e = edited
                        if (e == null) {
                            val dir = java.io.File(ctx.cacheDir, "edit_${System.nanoTime()}").apply { mkdirs() }
                            val named = java.io.File(dir, meta.name.substringBeforeLast('.') + " (edited).pdf")
                            try { tmp.copyTo(named); ctx.publish(named) } finally { named.delete(); dir.delete() }
                        }
                        else { ctx.contentResolver.openOutputStream(e, "wt")!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }; e }
                    } finally { tmp.delete() }
                }
            }
            editing = false
            res.onSuccess { u ->
                val first = edited == null
                keepPage = current; edited = u; editRev++
                if (first) say(ctx.getString(R.string.pdf_saved_edited, ctx.queryMeta(u).name))
            }.onFailure { say(ctx.getString(R.string.pdf_edit_failed, ctx.failureText(it, ctx.getString(R.string.something_went_wrong)))) }
        }
    }
    val count = ready?.src?.pageCount ?: 0
    val mode = if (win.book) ReadMode.TwoUp else modeSel

    fun runSearch() {
        val s = ready?.src ?: return
        scope.launch {
            noMatch = false
            hitMap = withContext(Dispatchers.IO) { runCatching { ctx.pdfSearchHits(s.effectiveUri, query) }.getOrDefault(emptyMap()) }
            hitIdx = 0
            if (hits.isEmpty()) noMatch = true else go(hits[0])
        }
    }

    val zoom = remember(uri) { ZoomState() }
    fun zoomBy(f: Float) { zoom.zoomTo(zoom.scale * f) }
    fun printPdf() {
        val src = (state as? VState.Ready)?.src ?: return
        say(ctx.getString(R.string.print_preparing))
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { ctx.copyToCache(src.effectiveUri, "print_${System.nanoTime()}.pdf") }.getOrNull() }
            if (f != null) Printing.pdf(ctx, f, meta.name) else say(ctx.getString(R.string.cant_print))
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snack) },
        modifier = Modifier.onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                e.isCtrlPressed && e.key == Key.F -> { searching = true; true }
                e.isCtrlPressed && e.key == Key.P -> { printPdf(); true }
                e.isCtrlPressed && (e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd) -> { zoomBy(1.25f); true }
                e.isCtrlPressed && (e.key == Key.Minus || e.key == Key.NumPadSubtract) -> { zoomBy(0.8f); true }
                e.isCtrlPressed && (e.key == Key.Zero || e.key == Key.NumPad0) -> { zoomBy(0f); true }
                e.key == Key.PageDown || e.key == Key.DirectionRight -> { go((current + 1).coerceAtMost(count - 1)); true }
                e.key == Key.PageUp || e.key == Key.DirectionLeft -> { go((current - 1).coerceAtLeast(0)); true }
                e.key == Key.MoveHome -> { go(0); true }
                e.key == Key.MoveEnd -> { go(count - 1); true }
                else -> false
            }
        }.focusRequester(focus).focusTarget(),
        topBar = {
            TopAppBar(
                navigationIcon = { ExIconButton(onClick = { if (searching) { searching = false; hitMap = emptyMap(); query = "" } else onBack() }) {
                    Icon(if (searching || closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon || searching) R.string.close else R.string.back)) } },
                title = {
                    // The title and the search field cross-fade instead of swapping in one frame.
                    val reduceTitle = LocalReducedMotion.current
                    androidx.compose.animation.AnimatedContent(searching, transitionSpec = {
                        if (reduceTitle) Motion.reducedIn togetherWith Motion.reducedOut
                        else (androidx.compose.animation.fadeIn(Motion.enter(40)) togetherWith androidx.compose.animation.fadeOut(Motion.exit()))
                            .using(androidx.compose.animation.SizeTransform(clip = false))
                    }, label = "pdfTitle") { searching ->
                    if (searching) {
                        val f = remember { FocusRequester() }
                        LaunchedEffect(Unit) { f.requestFocus() }
                        TextField(query, { query = it; noMatch = false }, Modifier.fillMaxWidth().focusRequester(f), singleLine = true,
                            placeholder = { Text(stringResource(R.string.find_in_document)) }, isError = noMatch,
                            supportingText = if (noMatch) ({ Text(stringResource(R.string.no_matches)) }) else null,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
                    } else Text(meta.name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName())
                    }
                },
                actions = {
                    if (!searching) ExIconButton(onClick = { searching = true }, enabled = ready != null) { Icon(Icons.Rounded.Search, stringResource(R.string.search_in_document)) }
                    // The pages and bookmarks panel opens from here wherever it is not shown beside the pages (a medium window, such as a
                    // foldable or a small phone held sideways, had neither the panel nor this button).
                    if (!win.sidePanels || win.tabletop) ExIconButton(onClick = { showPanel = true }, enabled = ready != null) { Icon(Icons.AutoMirrored.Rounded.ViewSidebar, stringResource(R.string.pages_and_bookmarks)) }
                    Box {
                        ExIconButton(onClick = { showModes = true }) { Icon(Icons.Rounded.Contrast, stringResource(R.string.page_appearance)) }
                        DropdownMenu(showModes, { showModes = false }) {
                            PageModes.forEachIndexed { i, label ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, leadingIcon = { if (i == readMode) Icon(Icons.Rounded.Check, null) }, onClick = { readMode = i; showModes = false })
                            }
                        }
                    }
                    Box {
                        ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(menu, { menu = false }) {
                            MenuHeader(stringResource(R.string.menu_view))
                            DropdownMenuItem(text = { Text(stringResource(R.string.go_to_page)) }, leadingIcon = { Icon(Icons.Rounded.Pin, null) }, onClick = { menu = false; showGoto = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.fit_width)) }, leadingIcon = { Icon(Icons.Rounded.FitScreen, null) },
                                trailingIcon = { if (fit == PageFit.Width) Icon(Icons.Rounded.Check, null) }, enabled = ready != null, onClick = {
                                    menu = false; fit = PageFit.Width; fitTick = System.nanoTime()
                                })
                            DropdownMenuItem(text = { Text(stringResource(R.string.fit_page)) }, leadingIcon = { Icon(Icons.Rounded.CropPortrait, null) },
                                trailingIcon = { if (fit == PageFit.Page) Icon(Icons.Rounded.Check, null) }, enabled = ready != null, onClick = {
                                    menu = false
                                    val r = ready ?: return@DropdownMenuItem
                                    scope.launch {
                                        fitRatio = withContext(Dispatchers.IO) { runCatching { r.src.ratio(current) }.getOrDefault(0.707f) }
                                        fit = PageFit.Page; fitTick = System.nanoTime()
                                    }
                                })
                            DropdownMenuItem(text = { Text(stringResource(R.string.reading_view)) }, leadingIcon = { Icon(Icons.Rounded.FormatSize, null) }, enabled = ready != null, onClick = { menu = false; reading = true })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.menu_edit))
                            DropdownMenuItem(text = { Text(stringResource(R.string.annot_list_title)) }, leadingIcon = { Icon(Icons.Rounded.Layers, null) }, enabled = ready != null,
                                onClick = { menu = false; showAnnots = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.pdf_tools)) }, leadingIcon = { Icon(Icons.Rounded.Handyman, null) }, onClick = { menu = false; showTools = true })
                            // The page's text in a sheet where any part can be selected, also with TalkBack (a long press on the page was the only way).
                            DropdownMenuItem(text = { Text(stringResource(R.string.select_page_text)) }, leadingIcon = { Icon(Icons.Rounded.TextFields, null) }, enabled = state is VState.Ready, onClick = {
                                menu = false
                                val r = state as? VState.Ready
                                if (r != null) scope.launch {
                                    val t = withContext(Dispatchers.IO) { runCatching { PdfOps.pageText(ctx, r.src.effectiveUri, current) }.getOrDefault("") }
                                    if (t.isEmpty()) say(ctx.getString(R.string.no_text_on_page)) else pageText = t
                                }
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.copy_page_text)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = {
                                menu = false
                                val r = state as? VState.Ready
                                if (r != null) scope.launch {
                                    val t = withContext(Dispatchers.IO) { runCatching { PdfOps.pageText(ctx, r.src.effectiveUri, current) }.getOrDefault("") }.trim()
                                    if (t.isEmpty()) say(ctx.getString(R.string.no_text_on_page))
                                    else { quietly { ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(ctx.getString(R.string.page_n, current + 1), t)) }
                                        if (android.os.Build.VERSION.SDK_INT < 33) say(ctx.getString(R.string.page_text_copied)) }
                                }
                            })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.menu_file))
                            DropdownMenuItem(text = { Text(stringResource(R.string.print)) }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = { menu = false; printPdf() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(shown) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_a_copy)) }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { menu = false; saveCopy.launch(meta.name) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.open_in_new_window)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = {
                                menu = false; ctx.openInNewWindow(shown)
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.document_info)) }, leadingIcon = { Icon(Icons.Rounded.Info, null) }, onClick = { menu = false; showInfo = true })
                        }
                    }
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(if (readMode == 3) Color(0xFF0B0B0B) else MaterialTheme.colorScheme.surfaceContainer)) {
            // A bar shows that a change is being written (nothing on screen showed it).
            if (editing) LinearWavyProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).zIndex(1f))
            when (val s = state) {
                is VState.Loading -> LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                is VState.Fail -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_open_pdf), s.msg, Modifier.align(Alignment.Center), action = { ExButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
                is VState.Need -> PasswordDialog(s.wrong, onBack) { password = it }
                is VState.Ready -> {
                    val selection = remember(s.src) {
                        TextSelection(scope, zoom, load = { p -> withContext(Dispatchers.IO) { runCatching { PdfOps.pageChars(ctx, s.src.effectiveUri, p) }.getOrNull() } },
                            onNoText = { say(ctx.getString(R.string.no_text_here)) })
                    }
                    // Android's page renderer leaves annotations out, so highlights, underlines and strike-throughs are drawn over the pages.
                    val markups by produceState(emptyMap<Int, List<PdfMarkup>>(), s.src) {
                        value = withContext(Dispatchers.IO) { runCatching { PdfOps.markups(ctx, s.src.effectiveUri).groupBy { it.page } }.getOrDefault(emptyMap()) }
                    }
                    // A private copy of the shown file, read by the Rust core for links and annotations (made once per opened file).
                    val local by produceState<java.io.File?>(null, s.src) {
                        val f = withContext(Dispatchers.IO) { runCatching { ctx.copyToCache(s.src.effectiveUri, "view_${System.nanoTime()}.pdf") }.getOrNull() }
                        value = f
                        awaitDispose { f?.delete() }
                    }
                    // Link areas of every page, read once per opened file; a tap on one goes to its page or asks before opening its address.
                    val links by produceState(emptyMap<Int, List<PageLink>>(), local) {
                        val f = local ?: return@produceState
                        value = withContext(Dispatchers.IO) { runCatching { PdfAnnotOps.links(f.path) }.getOrDefault(emptyList()).groupBy { it.page } }
                    }
                    // Ink, shapes, text boxes and stamps are drawn over the pages too (read page by page from the same copy).
                    val annots by produceState<AnnotPages?>(null, local) { local?.let { value = AnnotPages.open(it.path) } }
                    // The annotation list keeps the last copy it read while an edit reloads the file, so the sheet stays open.
                    var annotPath by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(local) { local?.let { annotPath = it.path } }
                    if (showAnnots) annotPath?.let { p -> AnnotListSheet(p, onGo = ::go, onEdit = ::applyEdit, onDismiss = { showAnnots = false }) }
                    val onLink: (PageLink) -> Unit = { l ->
                        if (l.uri.isNotBlank()) { if (isOpenableLink(l.uri)) linkAsk = l.uri.trim() } else if (l.target in 0 until count) go(l.target)
                    }
                    // The toolbar and the right-click menu mark the selection, and the menu can add a comment where it was opened.
                    var commentAt by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
                    val mark: (String, Int) -> Unit = { kind, rgb ->
                        val t = selection.sel
                        if (t != null) {
                            val boxes = t.boxes; val text = t.text.take(2000); val author = authorOf(ctx).ifBlank { "Voffice" }
                            selection.clear()
                            applyEdit { src, out -> PdfOps.textMarkup(ctx, src, t.page, kind, boxes, rgb, text, author, out) }
                        }
                    }
                    selection.onMark = mark
                    selection.onComment = { p, x, y -> commentAt = Triple(p, x, y) }
                    commentAt?.let { (p, x, y) ->
                        TextPrompt(stringResource(R.string.add_comment), "", multiline = true, onDone = { t ->
                            commentAt = null
                            if (t.isNotBlank()) {
                                val author = authorOf(ctx).ifBlank { "Voffice" }
                                applyEdit { src, out -> PdfOps.addNote(ctx, src, p, x.coerceIn(0f, 0.96f), y.coerceIn(0f, 0.96f), t.trim(), author, out) }
                            }
                        }, onDismiss = { commentAt = null })
                    }
                    val body: @Composable (Modifier) -> Unit = { m ->
                        Reader(s.src, mode, tint, current, jump, hitMap, { current = it }, m, zoom, markups, selection,
                            onTap = bar::tap, onScroll = bar::scrolled, links = links, onLink = onLink, fit = fit, fitTick = fitTick, fitRatio = fitRatio, annots = annots)
                    }
                    if (win.tabletop) {
                        Column(Modifier.fillMaxSize()) {
                            body(Modifier.weight(1f))
                            HorizontalDivider()
                            Box(Modifier.weight(1f)) { SidePanel(s.src, current, ::go, ::applyEdit, editRev) }
                        }
                    } else if (win.sidePanels) {
                        Row(Modifier.fillMaxSize()) {
                            Surface(Modifier.width(280.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) { SidePanel(s.src, current, ::go, ::applyEdit, editRev) }
                            VerticalDivider()
                            body(Modifier.weight(1f))
                        }
                    } else body(Modifier.fillMaxSize())

                    Reveal(selection.sel != null, Modifier.align(Alignment.BottomCenter)) {
                        TextSelectionBar(selection, onMark = mark, Modifier.padding(bottom = 16.dp))
                    }
                    PdfPageBar(bar, selection.sel == null && !win.tabletop, Modifier.align(Alignment.BottomCenter),
                        label = if (hits.isNotEmpty()) stringResource(R.string.match_n_of_m, hitIdx + 1, hits.size, hits[hitIdx] + 1) else if (mode == ReadMode.TwoUp && current + 1 < count) "${current + 1}–${current + 2} / $count" else pageOf(current + 1, count),
                        searching = hits.isNotEmpty(), canPrev = hits.isNotEmpty() || current > 0, canNext = hits.isNotEmpty() || current < count - 1,
                        onPrev = { if (hits.isNotEmpty()) { hitIdx = (hitIdx - 1 + hits.size) % hits.size; go(hits[hitIdx]) } else go((current - 1).coerceAtLeast(0)) },
                        onNext = { if (hits.isNotEmpty()) { hitIdx = (hitIdx + 1) % hits.size; go(hits[hitIdx]) } else go((current + 1).coerceAtMost(count - 1)) },
                        onCount = { showGoto = true },
                        modeButton = if (win.book) null else ({
                            ExIconButton(onClick = { bar.use(); modeSel = ReadMode.entries[(modeSel.ordinal + 1) % 3] }) {
                                Icon(when (modeSel) { ReadMode.Continuous -> Icons.Rounded.ViewDay; ReadMode.Single -> Icons.Rounded.CropPortrait; else -> Icons.Rounded.AutoStories }, stringResource(R.string.layout_mode_desc, stringResource(modeSel.label)))
                            }
                        }))
                }
            }
        }
    }

    if (showPanel && ready != null) ModalBottomSheet(onDismissRequest = { showPanel = false }) {
        Box(Modifier.height(minOf(520, (LocalWin.current.heightDp * 0.7f).toInt()).dp)) { SidePanel(ready.src, current, { showPanel = false; go(it) }, ::applyEdit, editRev) }
    }
    if (showTools) ModalBottomSheet(onDismissRequest = { showTools = false }) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text(stringResource(R.string.tools_for_this_pdf), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
            // 18 chips in groups with titles, as on the Tools tab (they were one flat cloud).
            listOf(R.string.section_edit_protect to listOf("annotate", "form", "redact", "PROTECT", "WATERMARK"),
                R.string.section_organize to listOf("organize", "SPLIT", "EXTRACT", "DELETE", "ROTATE", "CROP", "NUMBERS"),
                R.string.section_convert_export to listOf("TEXT", "TO_IMAGES", "TO_WORD", "TO_EXCEL", "COMPRESS", "PROPERTIES")).forEach { (title, ids) ->
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, bottom = 6.dp).semantics { heading() })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfToolList.filter { it.first in ids }.forEach { (id, label, icon) ->
                        AssistChip(onClick = { showTools = false; onTool(id, ready?.src?.effectiveUri ?: uri) }, label = { Text(stringResource(label)) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })
                    }
                }
            }
        }
    }
    pageText?.let { t -> ModalBottomSheet(onDismissRequest = { pageText = null }) {
        androidx.compose.foundation.text.selection.SelectionContainer(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            Text(t, style = MaterialTheme.typography.bodyLarge)
        }
    } }
    if (showGoto) GoToPageDialog(count, { go(it) }) { showGoto = false }
    linkAsk?.let { address -> LinkSheet(address) { linkAsk = null } }
    if (reading && ready != null) ReadingView(ready.src.effectiveUri, current) { reading = false }
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false }, title = { Text(stringResource(R.string.document_info)) },
        text = { Text(meta.name + "\n" + pluralStringResource(R.plurals.pages_n, count, count) + "\n" + (if (meta.size > 0) niceSize(meta.size) else "")) },
        confirmButton = { ExTextButton(onClick = { showInfo = false }) { Text(stringResource(R.string.ok)) } })
}

