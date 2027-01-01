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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.core.net.toUri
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

@Composable
internal fun PasswordDialog(wrong: Boolean, onCancel: () -> Unit, title: String = stringResource(R.string.this_pdf_is_protected), onSubmit: (String) -> Unit) {
    val field = androidx.compose.foundation.text.input.rememberTextFieldState()
    val pw = field.text.toString()
    AlertDialog(onDismissRequest = onCancel, icon = { Icon(Icons.Rounded.Lock, null) }, title = { Text(title) },
        text = { OutlinedSecureTextField(field, label = { Text(stringResource(R.string.password)) }, isError = wrong,
            supportingText = if (wrong) ({ Text(stringResource(R.string.wrong_password_try_again)) }) else null,
            textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), onKeyboardAction = { onSubmit(field.text.toString()) }) },
        confirmButton = { ExTextButton(onClick = { onSubmit(pw) }, enabled = pw.isNotEmpty()) { Text(stringResource(R.string.unlock)) } },
        dismissButton = { ExTextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun Reader(src: PdfSource, mode: ReadMode, tint: ColorFilter?, current: Int, jump: Pair<Int, Long>?, marks: Map<Int, List<NRect>>, onPage: (Int) -> Unit, modifier: Modifier, zoom: ZoomState,
                   markups: Map<Int, List<PdfMarkup>> = emptyMap(), selection: TextSelection? = null, onTap: () -> Unit = {}, onScroll: () -> Unit = {},
                   links: Map<Int, List<PageLink>> = emptyMap(), onLink: (PageLink) -> Unit = {}, fit: PageFit = PageFit.Auto, fitTick: Long = 0L, fitRatio: Float = 0.707f,
                   annots: AnnotPages? = null) {
    PagedReader(src.pageCount, mode, current, jump, onPage, zoom, modifier, { if (selection?.sel != null) selection.clear() else onTap() }, onScroll,
        fit, fitTick, fitRatio, ratioOf = { src.ratio(it) }) { i, widthPx, m ->
        PageImage(src, i, widthPx, tint, m, marks[i], markups[i], selection, links[i], onLink, zoom, annots)
    }
}

/**
 * The page list (one long column) or pager (one page or a two-page spread) of a document with [pageCount] pages. [onPage] gets the
 * zero-based page that fills the screen most (in a spread, its left page). A new layout opens at [current], so changing the layout
 * keeps the place; a new [jump] scrolls there. [page] draws page `i` at `widthPx` pixels wide.
 */
@Composable
internal fun PagedReader(pageCount: Int, mode: ReadMode, current: Int, jump: Pair<Int, Long>?, onPage: (Int) -> Unit, zoom: ZoomState, modifier: Modifier = Modifier,
                         onTap: (() -> Unit)? = null, onScroll: () -> Unit = {}, fit: PageFit = PageFit.Auto, fitTick: Long = 0L, fitRatio: Float = 0.707f,
                         ratioOf: ((Int) -> Float)? = null, page: @Composable (Int, Int, Modifier) -> Unit) {
    val scrolled by rememberUpdatedState(onScroll)
    val report by rememberUpdatedState(onPage)
    // The jump that was already there when this layout opened has been handled by opening at [current].
    val seenJump = remember(mode) { jump?.second }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val maxPage: Dp = if (mode == ReadMode.Continuous && fit == PageFit.Auto) minOf(maxWidth, 860.dp) else maxWidth
        if (mode == ReadMode.Continuous) {
            // Fit width uses the whole window; fit page makes one page (as it was when chosen) as tall as the window.
            val pageW = if (fit == PageFit.Page) fitPageWidth((maxPage - 24.dp).value, (maxHeight - 24.dp).value, fitRatio).dp else maxPage - 24.dp
            val widthPx = with(density) { (pageW.toPx() * 1.3f).toInt() }
            val list = rememberLazyListState(initialFirstVisibleItemIndex = current.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
            LaunchedEffect(list) { snapshotFlow { mostVisiblePage(list) }.collect { report(it) } }
            LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress }.collect { if (it) scrolled() } }
            LaunchedEffect(jump) { jump?.takeIf { it.second != seenJump }?.let { list.animateScrollToItem(it.first.coerceIn(0, (pageCount - 1).coerceAtLeast(0))) } }
            // A fit choice starts from the whole page width, with the current page at the top.
            LaunchedEffect(fit, fitTick) { if (fitTick != 0L) { zoom.reset(); quietly { list.scrollToItem(current.coerceIn(0, (pageCount - 1).coerceAtLeast(0))) } } }
            Box(Modifier.fillMaxSize().pinchZoom(zoom, list, constraints.maxWidth.toFloat())
                .pointerInput(onTap) { detectTapGestures(onTap = { onTap?.invoke() }, onDoubleTap = { zoom.toggle(it, 2.2f) }) }) {
                LazyColumn(Modifier.fillMaxSize().zoomed(zoom).testTag("pdf-pages"), state = list,
                    contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    items(pageCount) { i -> page(i, widthPx, Modifier.width(pageW)) }
                }
            }
        } else {
            val spread = if (mode == ReadMode.TwoUp) 2 else 1
            // One pager per layout: a pager left from single pages would otherwise count spreads as pages.
            val pager = key(spread) { rememberPagerState(initialPage = current.coerceAtLeast(0) / spread) { ceil(pageCount / spread.toFloat()).toInt() } }
            // Book view uses the whole area: thin outer margins, the two pages meet at the fold (a hairline gap), and nothing is kept
            // free at the bottom (the page bar floats over the page and gets small or hides). Single pages keep a little more air.
            val book = spread == 2
            val edge = if (book) 4.dp else 12.dp
            val widthPx = with(density) { ((maxWidth - edge * 2) / spread).toPx().toInt() }
            // A double tap in book view zooms until the spread fills the height (then drag to read across); single pages zoom 2.5x.
            val fitHeight = if (book) (maxHeight.value / ((maxWidth.value - 8f) / 2f * 1.414f)).coerceIn(1.6f, 3f) else 2.5f
            LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { report((it * spread).coerceAtMost((pageCount - 1).coerceAtLeast(0))) } }
            LaunchedEffect(pager) { snapshotFlow { pager.isScrollInProgress }.collect { if (it) scrolled() } }
            LaunchedEffect(pager, jump) { jump?.takeIf { it.second != seenJump }?.let { pager.animateScrollToPage(it.first.coerceAtLeast(0) / spread) } }
            // A new page (or spread) starts at its whole size; pinch, double tap, Ctrl + wheel or Ctrl + = look closer, then drag to pan.
            // With fit width, each new page is zoomed until it is as wide as the window, starting at its top.
            val cellW = constraints.maxWidth.toFloat() / spread - with(density) { (edge * 2).toPx() } / spread
            val cellH = constraints.maxHeight.toFloat() - with(density) { (edge * 2).toPx() }
            LaunchedEffect(pager.currentPage, fit, fitTick) {
                zoom.reset()
                if (fit != PageFit.Width) return@LaunchedEffect
                val idx = (pager.currentPage * spread).coerceAtMost((pageCount - 1).coerceAtLeast(0))
                val ratio = ratioOf?.let { r -> withContext(Dispatchers.IO) { runCatching { r(idx) }.getOrNull() } } ?: 0.707f
                val sc = fitWidthScale(cellW, cellH, ratio)
                if (sc <= 1.02f) return@LaunchedEffect
                zoom.zoomTo(sc)
                val shownH = minOf(cellW / ratio, cellH)
                zoom.offsetY = ((sc * shownH - constraints.maxHeight) / 2f).coerceAtLeast(0f).coerceAtMost(zoom.maxY)
            }
            val heightPx = constraints.maxHeight.toFloat()
            val turn = rememberCoroutineScope()
            val onEdge: (Int) -> Unit = remember(pager) { { d -> turn.launch { pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0))) } } }
            HorizontalPager(pager, Modifier.fillMaxSize().testTag("pdf-pages").pinchZoom(zoom, null, constraints.maxWidth.toFloat(), heightPx, onEdge)
                .pointerInput(onTap, fitHeight) { detectTapGestures(onTap = { onTap?.invoke() }, onDoubleTap = { zoom.toggle(it, fitHeight) }) }
                .zoomed(zoom), contentPadding = PaddingValues(edge), pageSpacing = if (book) 8.dp else 12.dp, userScrollEnabled = zoom.scale <= 1.02f) { p ->
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(if (book) 1.dp else 8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    for (k in 0 until spread) {
                        val idx = p * spread + k
                        if (idx < pageCount) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = if (spread == 2) (if (k == 0) Alignment.CenterEnd else Alignment.CenterStart) else Alignment.Center) {
                            page(idx, widthPx, Modifier)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The page that fills most of the list's viewport. At the top of the list it is the first page and at the end the last one, so a
 * short last page is still counted.
 */
internal fun mostVisiblePage(list: LazyListState): Int {
    val info = list.layoutInfo
    val items = info.visibleItemsInfo
    if (items.isEmpty()) return list.firstVisibleItemIndex
    if (!list.canScrollBackward) return items.first().index
    if (!list.canScrollForward) return items.last().index
    return mostVisible(items.map { Triple(it.index, it.offset, it.size) }, info.viewportStartOffset, info.viewportEndOffset)
}

/** Of `(index, offset, size)` items, the index of the one with the most pixels between [start] and [end] (the first one on a tie). */
internal fun mostVisible(items: List<Triple<Int, Int, Int>>, start: Int, end: Int): Int =
    items.maxByOrNull { (_, off, size) -> (minOf(off + size, end) - maxOf(off, start)).coerceAtLeast(0) }?.first ?: 0

@Composable
private fun PageImage(src: PdfSource, i: Int, widthPx: Int, tint: ColorFilter?, modifier: Modifier, marks: List<NRect>? = null,
                      markups: List<PdfMarkup>? = null, selection: TextSelection? = null, links: List<PageLink>? = null, onLink: (PageLink) -> Unit = {},
                      zoom: ZoomState? = null, annots: AnnotPages? = null) {
    val ratio by produceState(0.707f, src, i) { value = withContext(Dispatchers.IO) { runCatching { src.ratio(i) }.getOrDefault(0.707f) } }
    val bmp by produceState<Bitmap?>(null, src, i, widthPx) { value = withContext(Dispatchers.IO) { runCatching { src.render(i, widthPx) }.getOrNull() } }
    val sharp = sharpRegion(src, i, zoom, bmp?.width ?: 0)
    val pageAnnots by produceState(annots?.cached(i), annots, i) { annots?.let { value = it.load(i) } }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // The page is white in dark mode too: what is drawn on it takes the light colours (the selection could not be seen).
    val onPaper = `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current.primary
    val selColor = onPaper.copy(alpha = 0.3f)
    // Long press selects a word; dragging after it extends the selection (the list does not scroll, because the moves are consumed here).
    val select = if (selection == null) Modifier else Modifier.pointerInput(selection, i) {
        detectDragGesturesAfterLongPress(
            onDragStart = { o -> haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); selection.start(i, o.x / size.width, o.y / size.height) },
            onDrag = { ch, _ -> ch.consume(); selection.drag(i, ch.position.x / size.width, ch.position.y / size.height) },
            onDragEnd = { selection.end() }, onDragCancel = { selection.end() })
    }
    // With a mouse or touchpad: press and drag selects text as in a desktop viewer, and a right-click opens the menu at the pointer.
    val mouse = if (selection == null) Modifier else Modifier.pointerInput(selection, i) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.type != androidx.compose.ui.input.pointer.PointerType.Mouse) return@awaitEachGesture
            val buttons = currentEvent.buttons
            if (buttons.isSecondaryPressed) {
                down.consume()
                selection.openMenu(i, down.position.x / size.width, down.position.y / size.height)
                do { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
                return@awaitEachGesture
            }
            if (!buttons.isPrimaryPressed) return@awaitEachGesture
            var started = false
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                if (!started && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    started = true
                    selection.start(i, down.position.x / size.width, down.position.y / size.height)
                }
                if (started) { c.consume(); selection.drag(i, c.position.x / size.width, c.position.y / size.height) }
            }
            if (started) selection.end()
        }
    }
    // A short tap on a link opens it (the tap is used up, so the reader does not also show or hide its bar); other taps pass through.
    val linkTap = if (links.isNullOrEmpty()) Modifier else Modifier.pointerInput(links, i) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) return@awaitEachGesture
            val hit = links.linkAt(i, up.position.x / size.width, up.position.y / size.height) ?: return@awaitEachGesture
            up.consume(); onLink(hit)
        }
    }
    val selBoxes = selection?.sel?.takeIf { it.page == i }?.boxes
    val menuAt = selection?.menu?.takeIf { it.first == i }
    Box(modifier.aspectRatio(ratio).then(sharp.modifier).clip(RoundedCornerShape(4.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)).then(mouse).then(select).then(linkTap)) {
        // The page with its annotations is one picture, and the reading mode's colours apply to it as a whole: over an inverted page, a
        // black pen stroke was black on black and a highlight could not be seen.
        Box(Modifier.fillMaxSize().then(if (tint != null) Modifier.tinted(tint) else Modifier).background(Color.White)) {
            bmp?.let { Image(it.asImageBitmap(), stringResource(R.string.page_n, i + 1), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                ?: LoadingIndicator(Modifier.align(Alignment.Center).size(36.dp), color = onPaper)
            // When zoomed in, the part of the page on screen is drawn again at the zoomed size, over the page, so text stays sharp.
            sharp.tile?.let { t -> androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawImage(t.image, dstOffset = androidx.compose.ui.unit.IntOffset((t.l * size.width).toInt(), (t.t * size.height).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(((t.r - t.l) * size.width).toInt().coerceAtLeast(1), ((t.b - t.t) * size.height).toInt().coerceAtLeast(1)),
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
            } }
            val pa = pageAnnots
            if (!markups.isNullOrEmpty() || !marks.isNullOrEmpty() || !selBoxes.isNullOrEmpty() || pa != null) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                markups?.let { drawMarkups(it) }
                pa?.let { drawAnnots(it.items, it.pictures) }
                marks?.forEach { m -> drawRect(Color(0x80FFD54F), androidx.compose.ui.geometry.Offset(m.l * size.width, m.t * size.height), androidx.compose.ui.geometry.Size((m.r - m.l) * size.width, (m.b - m.t) * size.height)) }
                selBoxes?.let { drawSelection(it, selColor) }
            }
        }
        // A zero-size anchor at the click, so the menu opens at the pointer.
        if (selection != null && menuAt != null) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(Modifier.offset(maxWidth * menuAt.second, maxHeight * menuAt.third).size(0.dp)) { TextSelectionMenu(selection, i) }
        }
    }
}

/** Draws the content as one picture through [filter]. A canvas layer (not a graphics layer), so a zoomed page is not made blurry. */
private fun Modifier.tinted(filter: ColorFilter): Modifier = drawWithContent {
    val canvas = drawContext.canvas
    canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { colorFilter = filter })
    drawContent()
    canvas.restore()
}

/** A part of a page drawn at the zoomed size: [image] covers l, t, r, b (fractions of the page). */
private class SharpTile(val image: androidx.compose.ui.graphics.ImageBitmap, val l: Float, val t: Float, val r: Float, val b: Float)

private class SharpRegion(val modifier: Modifier, val tile: SharpTile?)

/**
 * Keeps a sharp drawing of the part of page [i] that is on screen while the view is zoomed past the page bitmap's own size ([baseW]
 * pixels wide). It is drawn again 200 ms after the zoom or the scroll stops, and dropped when the page leaves the screen or the zoom
 * goes back; one tile per visible page, of at most the page bitmap's pixel budget.
 */
@Composable
private fun sharpRegion(src: PdfSource, i: Int, zoom: ZoomState?, baseW: Int): SharpRegion {
    if (zoom == null) return SharpRegion(Modifier, null)
    var tile by remember(src, i) { mutableStateOf<SharpTile?>(null) }
    val holder = remember(src, i) { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    var moved by remember(src, i) { mutableIntStateOf(0) }
    LaunchedEffect(src, i, baseW) {
        snapshotFlow { Triple(zoom.scale, zoom.offsetX, zoom.offsetY) to moved }.collectLatest {
            if (zoom.scale <= 1.05f) { tile = null; return@collectLatest }
            kotlinx.coroutines.delay(200)
            val c = holder[0]?.takeIf { it.isAttached } ?: return@collectLatest
            val root = c.findRootCoordinates()
            val a = c.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
            val z = c.localToRoot(androidx.compose.ui.geometry.Offset(c.size.width.toFloat(), c.size.height.toFloat()))
            val screenW = z.x - a.x
            if (baseW <= 0 || screenW <= baseW * 1.1f) { tile = null; return@collectLatest }
            val reg = visibleRegion(a.x, a.y, z.x, z.y, 0f, 0f, root.size.width.toFloat(), root.size.height.toFloat())
            if (reg == null) { tile = null; return@collectLatest }
            val old = tile
            if (old != null && old.image.width >= ((reg[2] - reg[0]) * screenW * 0.95f).toInt() && reg[0] >= old.l && reg[1] >= old.t && reg[2] <= old.r && reg[3] <= old.b) return@collectLatest
            val (l, t, r, b) = reg.toList()
            val bmp = withContext(Dispatchers.IO) { runCatching { src.renderRegion(i, screenW.toInt(), l, t, r, b) }.getOrNull() }
            tile = bmp?.let { SharpTile(it.asImageBitmap(), l, t, r, b) }
        }
    }
    val m = Modifier.onGloballyPositioned { holder[0] = it; if (zoom.scale > 1.05f) moved++ }
    return SharpRegion(m, tile)
}

/** Thumbnails, bookmarks and comments, shown as a permanent side panel on large windows and in a sheet on phones. */
@Composable
fun SidePanel(src: PdfSource, current: Int, onGo: (Int) -> Unit, onEdit: ((PdfEdit) -> Unit)? = null, rev: Int = 0) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val outline by produceState(emptyList<OutlineItem>(), src, rev) { value = withContext(Dispatchers.IO) { ctx.pdfOutline(src.effectiveUri) } }
    val comments by produceState(emptyList<PdfComment>(), src, rev, tab) { if (tab == 2) value = withContext(Dispatchers.IO) { runCatching { PdfOps.comments(ctx, src.effectiveUri) }.getOrDefault(emptyList()) } }
    val annots by produceState(emptyList<documents.core.AnnotInfoRec>(), src, rev, tab) { if (tab == 3) value = withContext(Dispatchers.IO) { runCatching { PdfAnnotOps.list(ctx, src.effectiveUri) }.getOrDefault(emptyList()) } }
    Column(Modifier.fillMaxSize()) {
        ConnectedChoice(listOf(stringResource(R.string.pages), stringResource(R.string.bookmarks), stringResource(R.string.comments), stringResource(R.string.annotations)), tab, { tab = it }, Modifier.padding(12.dp))
        when (tab) {
            0 -> {
                val list = rememberLazyListState()
                LaunchedEffect(current) { quietly { list.animateScrollToItem(current) } }
                LazyColumn(state = list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize()) {
                    items(src.pageCount) { i ->
                        val b by produceState<Bitmap?>(null, src, i) { value = withContext(Dispatchers.IO) { runCatching { src.render(i, 240) }.getOrNull() } }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClickLabel = stringResource(R.string.go_to_page_2)) { onGo(i) }) {
                            // The tile takes the page's own shape (a fixed A4 shape squashed landscape pages and slides).
                            val ratio = b?.let { (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.3f, 3f) } ?: 0.707f
                            Box(Modifier.width(132.dp).aspectRatio(ratio).clip(RoundedCornerShape(6.dp)).background(Color.White)
                                .pickRing(i == current, RoundedCornerShape(6.dp), MaterialTheme.colorScheme.outlineVariant)) {
                                b?.let { Image(it.asImageBitmap(), stringResource(R.string.page_n_thumbnail, i + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                            }
                            Text("${i + 1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            1 -> BookmarksEditor(outline, current, onGo, onEdit)
            2 -> CommentsPane(comments, current, onGo, onEdit)
            else -> AnnotListPane(annots, onGo, onEdit)
        }
    }
}

/** The PDF viewer's page bar: all its controls, the page count only, or out of the way. */
internal enum class PageBar { Full, Small, Hidden }
internal const val PAGE_BAR_IDLE_MS = 3500L

/**
 * Where the page bar stands. Scrolling the pages, or [PAGE_BAR_IDLE_MS] with no use, makes it small (the page count only), so it
 * covers little of the page; a tap on the page hides it or brings it back; any use of the bar opens it fully again.
 */
internal class PageBarState(initial: PageBar) {
    var value by mutableStateOf(initial)
    var usedAt by mutableLongStateOf(System.nanoTime())
    fun use() { usedAt = System.nanoTime(); value = PageBar.Full }
    fun tap() { if (value == PageBar.Hidden) use() else value = PageBar.Hidden }
    /** A scroll the bar's own buttons started (a page turn) does not count. */
    fun scrolled() { if (value == PageBar.Full && System.nanoTime() - usedAt > 800_000_000L) value = PageBar.Small }
}

@Composable
internal fun rememberPageBar(key: String): PageBarState {
    val saved = rememberSaveable(key) { mutableStateOf(PageBar.Full) }
    val s = remember(key) { PageBarState(saved.value) }
    saved.value = s.value
    LaunchedEffect(s, s.value, s.usedAt) { if (s.value == PageBar.Full) { kotlinx.coroutines.delay(PAGE_BAR_IDLE_MS); s.value = PageBar.Small } }
    return s
}

/** The floating page bar: previous, the page count (a tap asks for a page), next, and the layout button. While a search has matches it stays open. */
@Composable
internal fun PdfPageBar(state: PageBarState, allowed: Boolean, modifier: Modifier, label: String, searching: Boolean, canPrev: Boolean, canNext: Boolean,
                        onPrev: () -> Unit, onNext: () -> Unit, onCount: () -> Unit, modeButton: (@Composable () -> Unit)?) {
    val full = state.value == PageBar.Full || searching
    Reveal(allowed && (state.value != PageBar.Hidden || searching), modifier) {
        HorizontalFloatingToolbar(expanded = full, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
            modifier = Modifier.padding(bottom = 16.dp).testTag("pdf-page-bar"),
            leadingContent = {
                ExIconButton(onClick = { state.use(); onPrev() }, enabled = canPrev) {
                    if (searching) Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.previous_match)) else Icon(Icons.AutoMirrored.Rounded.NavigateBefore, stringResource(R.string.previous_page))
                }
            },
            trailingContent = {
                ExIconButton(onClick = { state.use(); onNext() }, enabled = canNext) {
                    if (searching) Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.next_match)) else Icon(Icons.AutoMirrored.Rounded.NavigateNext, stringResource(R.string.next_page))
                }
            },
            content = {
                // Small: the count only, and a tap opens the bar again. Full: a tap on the count asks for a page.
                ExTextButton(onClick = { val was = full; state.use(); if (was) onCount() }) { Text(label, style = MaterialTheme.typography.labelLarge.counterDirection()) }
                if (full) modeButton?.invoke()
            },
        )
    }
}

/** Asks before a web or mail address from a link in the PDF opens in another app, and shows the whole address first. */
@Composable
internal fun LinkSheet(address: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDone) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.link_open_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.link_open_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(address, Modifier.padding(12.dp).fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                ExTextButton(onClick = {
                    quietly { ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(address, address)) }
                    onDone()
                }) { Text(stringResource(R.string.link_copy)) }
                ExTextButton(onClick = onDone) { Text(stringResource(R.string.cancel)) }
                ExButton(onClick = {
                    onDone()
                    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, address.toUri()).addCategory(android.content.Intent.CATEGORY_BROWSABLE)) }
                    catch (_: Exception) { android.widget.Toast.makeText(ctx, R.string.link_no_app, android.widget.Toast.LENGTH_SHORT).show() }
                }) { Text(stringResource(R.string.link_open)) }
            }
        }
    }
}
