package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import `in`.visheshraghuvanshi.voffice.core.Drafts
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import `in`.visheshraghuvanshi.voffice.office.Templates
import `in`.visheshraghuvanshi.voffice.core.Printing
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.draw
import `in`.visheshraghuvanshi.voffice.office.drawPlaces
import `in`.visheshraghuvanshi.voffice.office.exportPdf

@Composable
fun SlideCanvas(slide: SlideM, deck: Deck, modifier: Modifier = Modifier, border: Boolean = true, sync: Boolean = false) {
    // A slide is rendered once, on a background thread, into a cached bitmap: scrolling and recomposition only show a picture.
    // (Drawing it in the draw phase ran the whole renderer, text layout and picture scaling, on the UI thread for every redraw.)
    val shape = RoundedCornerShape(8.dp)
    BoxWithConstraints(modifier.aspectRatio(deck.shape).clip(shape).background(if (slide.layer) Color.Transparent else Color(slide.bg ?: android.graphics.Color.WHITE))
        .then(if (border) Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape) else Modifier)
        // The slide is a picture: TalkBack reads its words instead (it read nothing before).
        .semantics { val t = slideTextCached(slide); if (t.isNotEmpty()) contentDescription = t }) {
        val wPx = SlideBitmaps.bucket(constraints.maxWidth)
        if (wPx <= 0) return@BoxWithConstraints
        // produceState keeps its value when the keys change, so a slot that moves to another slide (presenter view, a pager page
        // reused) must replace the picture explicitly, not only when it is empty.
        // sync (the slide show): a slide that was not drawn ahead is drawn at once, never shown as its background alone for a moment.
        val bmp by produceState(SlideBitmaps.cached(slide, wPx) ?: if (sync) runCatching { SlideBitmaps.render(slide, deck, wPx) }.getOrNull() else null, slide, wPx) {
            value = SlideBitmaps.cached(slide, wPx) ?: withContext(Dispatchers.Default) { SlideBitmaps.render(slide, deck, wPx) }
        }
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

/** Rendered slides, by slide and width (rounded up to 64 px so small layout changes reuse them), sized to an eighth of the heap. */
object SlideBitmaps {
    private class Key(val slide: SlideM, val w: Int) {
        override fun equals(other: Any?) = other is Key && other.slide === slide && other.w == w
        override fun hashCode() = System.identityHashCode(slide) * 31 + w
    }
    private val cache = object : android.util.LruCache<Key, android.graphics.Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: Key, value: android.graphics.Bitmap) = value.byteCount
    }
    fun bucket(px: Int) = if (px <= 0) 0 else ((px + 63) / 64) * 64
    fun cached(slide: SlideM, w: Int): android.graphics.Bitmap? = cache.get(Key(slide, w))
    fun render(slide: SlideM, deck: Deck, w: Int): android.graphics.Bitmap {
        cached(slide, w)?.let { return it }
        // An extreme slide ratio (2000 to 1 from a file) must not make a gigapixel bitmap:
        // cap height, and shrink width with it so the picture keeps its shape.
        val ratio = (deck.hPt / deck.wPt).let { if (it.isFinite() && it > 0f) it else 0.5625f }
        var bw = w.coerceIn(1, 4096)
        var h = (bw * ratio).toInt().coerceAtLeast(1)
        if (h > 4096) { h = 4096; bw = (h / ratio).toInt().coerceAtLeast(1) }
        val b = createBitmap(bw, h, android.graphics.Bitmap.Config.ARGB_8888)
        Pptx.draw(android.graphics.Canvas(b), slide, bw.toFloat(), h.toFloat(), deck.wPt)
        cache.put(Key(slide, w), b)
        return b
    }
}

/** open & present .pptx, build outline decks, export .pptx / PDF. */
@Composable
fun DeckScreen(uri: Uri?, onBack: () -> Unit, closeIcon: Boolean = false, template: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    val snack = remember { SnackbarHostState() }
    // A light confirm tap when the file is saved (no other change on screen but the snackbar).
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var doc by remember(uri) { mutableStateOf<DeckDoc?>(null) }
    var staticDeck by remember(uri) { mutableStateOf<Deck?>(null) }   // .odp: viewable, convertible
    var editing by remember(uri) { mutableStateOf(false) }
    val outline = remember(uri) { mutableStateListOf<BSlide>() }
    var outlineMode by remember(uri) { mutableStateOf(uri == null) }
    var themeIdx by remember { mutableIntStateOf(0) }
    var current by remember { mutableIntStateOf(0) }
    var docUri by remember(uri) { mutableStateOf(uri) }
    var dirty by remember(uri) { mutableStateOf(false) }
    // Undo for the outline editor (new decks): a copy of the slides and the theme after each pause in the changes.
    val outlineUndo = remember(uri) { mutableStateListOf<OutlineSnap>() }
    val outlineRedo = remember(uri) { mutableStateListOf<OutlineSnap>() }
    var outlineLast by remember(uri) { mutableStateOf<OutlineSnap?>(null) }
    var outlineRestoring by remember(uri) { mutableStateOf(false) }
    fun snapOutline() = OutlineSnap(outline.map { Triple(it.title, it.body, it.notes) }, themeIdx)
    fun restoreOutline(t: OutlineSnap) {
        outlineRestoring = true; outline.clear(); outline.addAll(t.slides.map { BSlide(it.first, it.second, it.third) }); themeIdx = t.theme
        outlineLast = t; dirty = true; current = current.coerceIn(0, (outline.size - 1).coerceAtLeast(0))
    }
    fun outlineUndoStep() {
        val cur = snapOutline(); val last = outlineLast
        val t = if (last != null && last != cur) last else outlineUndo.removeLastOrNull() ?: return
        outlineRedo.add(cur); restoreOutline(t)
    }
    fun outlineRedoStep() { val t = outlineRedo.removeLastOrNull() ?: return; outlineUndo.add(snapOutline()); restoreOutline(t) }
    LaunchedEffect(outlineMode) {
        if (outlineMode) snapshotFlow { snapOutline() }.collectLatest { t ->
            kotlinx.coroutines.delay(400)
            if (outlineRestoring) outlineRestoring = false
            else { val p = outlineLast; if (p != null && p != t && p.slides.isNotEmpty()) { outlineUndo.add(p); if (outlineUndo.size > 100) outlineUndo.removeAt(0); outlineRedo.clear() } }
            outlineLast = t
        }
    }
    val draftKey = remember(uri) { Drafts.key(uri, "deck") }
    var draft by remember(uri) { mutableStateOf<java.io.File?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var presenting by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var found by remember(uri) { mutableStateOf<SHit?>(null) }   // the match of Find that has the mark
    var foundAt by remember(uri) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var showName by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var showSorter by remember { mutableStateOf(false) }
    var exportingVideo by remember { mutableStateOf(false) }
    // The export runs in real time (a 20-slide show takes a minute or more): a dialog shows how far it is and can stop it.
    var videoProgress by remember { mutableFloatStateOf(0f) }
    var stopVideo by remember { mutableStateOf(false) }
    if (exportingVideo) AlertDialog(onDismissRequest = {}, title = { Text(stringResource(R.string.making_video)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.making_video_body), style = MaterialTheme.typography.bodyMedium)
            LinearWavyProgressIndicator(progress = { videoProgress }, modifier = Modifier.fillMaxWidth())
        } },
        confirmButton = { ExTextButton(onClick = { stopVideo = true }, enabled = !stopVideo) { Text(stringResource(R.string.cancel)) } })
    var showPictures by remember { mutableStateOf(false) }
    var showPdfOptions by remember { mutableStateOf(false) }
    var showNotesPage by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var pdfOptions by remember { mutableStateOf(SlidePdfOptions()) }
    // Undo / redo behind the EditorHistory seam (docs/CORE_EDIT_MIGRATION.md): moments of the core that share the
    // parts of the file that did not change, later the core DeckEdit history, with no change to the calls below.
    var historyVer by remember(uri) { mutableIntStateOf(0) }
    var selectedObj by remember(uri) { mutableStateOf<Int?>(null) }
    val lastKept = remember(uri) { arrayOfNulls<documents.core.DeckMoment>(1) }
    /** The deck as it is now, for undo: only the parts that changed since the step before take room. */
    fun keep(d: DeckDoc) = d.keep(lastKept[0])?.also { lastKept[0] = it }
    fun snap(d: DeckDoc) = java.io.ByteArrayOutputStream().also { d.write(it) }.toByteArray()
    fun reopen(b: ByteArray, like: DeckDoc): DeckDoc = if (like is OdpDoc) OdpDoc(readZip(b.inputStream())) else PptxDoc(readZip(b.inputStream()))
    val history = remember(uri) {
        DeckSnapshotHistory(
            snapshot = { doc?.let { keep(it) } },
            restore = { m -> doc?.goBack(m) },
        )
    }
    // Slide commands in the core (flag default off, docs/CORE_EDIT_MIGRATION.md) run one after the other, off the main thread.
    val slideCommands = remember(uri) { kotlinx.coroutines.sync.Mutex() }
    fun edit(typing: Boolean, block: (DeckDoc) -> Unit) {
        val d = doc ?: return
        history.record(typing); historyVer++
        block(d); dirty = true
    }
    // The text that is open for typing on the slide.
    val text = remember(uri) { SlideTextEdit { typing, block -> edit(typing, block) } }
    fun undoStep() { if (history.undo()) { dirty = true; if (!text.isOpen) selectedObj = null; historyVer++ } }
    fun redoStep() { if (history.redo()) { dirty = true; if (!text.isOpen) selectedObj = null; historyVer++ } }
    // The empty place of the layout that the next picture, table or chart goes into (null: the first one for it, or none).
    var into by remember(uri) { mutableStateOf<Int?>(null) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val img = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)!!.use { ImageBlock.from(it.readBytes(), maxSide = 2000) } }.getOrNull() }
            var id: Int? = null
            if (img != null) edit(false) { id = it.addPicture(current, img, into) }
            if (id != null) selectedObj = id else snack.showSnackbar(ctx.getString(R.string.cant_add_picture))
        }
    }
    // A picture as the slide's background, stretched over the slide.
    val pickBackground = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val img = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)!!.use { ImageBlock.from(it.readBytes(), maxSide = 2400) } }.getOrNull() }
            var ok = false
            if (img != null) edit(false) { ok = it.setBackgroundPicture(current, img) }
            if (!ok) snack.showSnackbar(ctx.getString(R.string.cant_add_picture))
        }
    }
    var sourceName by remember { mutableStateOf<String?>(null) }
    val title = remember(docUri, sourceName) { docUri?.let { ctx.queryMeta(it).name } ?: sourceName ?: ctx.getString(R.string.name_untitled) + ".pptx" }
    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }

    // A password-protected deck: the password the user typed (null until then), and whether the dialog asks (false) or asks again (true).
    var password by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf<Boolean?>(null) }
    // One slide command: in the core while the flag is on, else the DeckDoc edit as before. The one history of the deck is the
    // snapshot history in both cases: the package from before the command is its undo step.
    fun slideCommand(command: DeckSlideCommand, fallback: (DeckDoc) -> Unit) {
        if (!CoreEditFlags.deckHistory) { edit(false, fallback); return }
        scope.launch {
            slideCommands.withLock {
                val d = doc ?: return@withLock
                val from = d.version
                val before = keep(d)
                val done = withContext(Dispatchers.IO) { runCatching { before to CoreDeck.run(snap(d), title, command)?.let { reopen(it, d) } }.getOrNull() }
                when {
                    doc !== d || d.version != from || done == null -> edit(false, fallback)   // edited in the meantime, or the core cannot read the deck
                    else -> done.second?.let { after -> done.first?.let(history::record); doc = after; dirty = true; historyVer++ }
                }
            }
        }
    }
    LaunchedEffect(uri, password) {
        if (uri == null) {
            if (template != null && template != "blank") { val (o, t) = Templates.deck(template); outline.addAll(o.map { BSlide(it.title, it.body, it.notes) }); themeIdx = t; sourceName = templateName(ctx, Kind.SLIDES, template) + ".pptx" }
            else {
                outline.addAll(listOf(BSlide(ctx.getString(R.string.deck_starter_title_1), ""), BSlide(ctx.getString(R.string.deck_starter_title_2), ctx.getString(R.string.deck_starter_body))))
                draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
            }
            return@LaunchedEffect
        }
        try {
            val nm = ctx.queryMeta(uri).name
            // In-place editing keeps every part of the package, so .pptm / .ppsx / .potx save back as themselves.
            when (withContext(Dispatchers.IO) { Formats.detect(ctx, uri, nm) }) {
                "ppt" -> { // legacy binary: read as real slides into the full editor; Save writes a .pptx copy
                    val bytes = withContext(Dispatchers.IO) { password?.let { p -> OfficePassword.open(ctx, uri, p) } ?: ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                    val imported = withContext(Dispatchers.IO) { runCatching { Formats.openDeck(bytes, "ppt") }.getOrNull() }
                    if (imported != null) doc = imported
                    else { outline.addAll(withContext(Dispatchers.IO) { Formats.legacy { Legacy.readPpt(bytes) } }); outlineMode = true }   // damaged drawing: the text at least
                    docUri = null; sourceName = nm.substringBeforeLast('.') + ".pptx"; ctx.recordOpened(uri)
                }
                "odp" -> { doc = withContext(Dispatchers.IO) {
                        password?.let { p -> Formats.openDeck(OfficePassword.open(ctx, uri, p), "odp") }
                            ?: Formats.openDeck(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, "odp")
                    }; ctx.recordOpened(uri)
                    // Templates and flat files (.otp, .fodp) open as a copy: Save writes a new .odp instead of changing their format.
                    if (Formats.opensAsCopy(nm, "odp")) { docUri = null; sourceName = nm.substringBeforeLast('.') + ".odp" } }
                else -> { doc = withContext(Dispatchers.IO) {
                        password?.let { p -> OfficePassword.open(ctx, uri, p).inputStream().use { PptxDoc(readZip(it)) } }
                            ?: ctx.contentResolver.openInputStream(uri)!!.use { PptxDoc(readZip(it)) }
                    }; ctx.recordOpened(uri)
                    if (Formats.opensAsCopy(nm, "pptx")) { docUri = null; sourceName = nm.substringBeforeLast('.') + ".pptx" } }
            }
        }
        catch (e: Throwable) {
            if (withContext(Dispatchers.IO) { OfficePassword.shouldAsk(ctx, uri, e, password) }) { askPassword = password != null; return@LaunchedEffect }
            error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_open_presentation_msg))
        }
        if (error == null) draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
        // A slide show file (.ppsx, .pps) starts presenting, as in PowerPoint; Back returns to the editor.
        if (error == null && draft == null && ctx.queryMeta(uri).name.substringAfterLast('.', "").lowercase() in setOf("ppsx", "ppsm", "pps")) presenting = true
    }
    val d0 = doc; val ver = d0?.version
    // A letter typed on the slide shows at once in its text field. The slides are read and drawn again when the typing rests.
    var rested by remember(d0) { mutableStateOf(ver) }
    LaunchedEffect(d0, ver) { if (text.typedVersion() == ver) kotlinx.coroutines.delay(400); rested = ver }
    val readVer = if (text.typedVersion() == ver) rested else ver
    val importedDeck = remember(d0, readVer) { d0?.deck() }
    val outlineDeck by remember { derivedStateOf { outlineToDeck(outline.toList(), BThemes[themeIdx]) } }   // re-built only when the outline changes
    val deck: Deck? = if (outlineMode) outlineDeck else (staticDeck ?: importedDeck)
    val count = deck?.slides?.size ?: 0
    HandoffEffect(docUri, Kind.SLIDES, current)
    LaunchedEffect(count > 0) { if (count > 0) Handoff.takePending()?.let { current = it.first.coerceIn(0, count - 1) } }
    if (current >= count && count > 0) current = count - 1

    val pptxOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.presentationml.presentation")) { dst ->
        val d = deck; if (dst != null && d != null) { val pd = doc; val inPlace = pd is PptxDoc && !outlineMode; scope.exportFile(ctx, dst, ctx.getString(R.string.saved), ::toast) {
            if (inPlace) pd.write(it) else if (pd != null && !outlineMode) it.write(pd.withComments(java.io.ByteArrayOutputStream().also { b -> Pptx.write(d, b) }.toByteArray())) else Pptx.write(d, it)
        } }
    }
    val pdfOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        val d = deck; val opt = pdfOptions
        if (dst != null && d != null) scope.exportFile(ctx, dst, ctx.getString(R.string.pdf_exported), ::toast) { Pptx.exportPdf(d, it, opt) }
    }
    val jpgOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { dst ->
        val d = deck; val s = d?.slides?.getOrNull(current)
        if (dst != null && d != null && s != null) scope.exportFile(ctx, dst, ctx.getString(R.string.images_exported), ::toast) { DeckExport.writeJpg(d, s, it) }
    }
    val jpgZipOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { dst ->
        val d = deck; if (dst != null && d != null) scope.exportFile(ctx, dst, ctx.getString(R.string.images_exported), ::toast) { DeckExport.writeJpgZip(d, it) }
    }
    val pngOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { dst ->
        val d = deck; val s = d?.slides?.getOrNull(current)
        if (dst != null && d != null && s != null) scope.exportFile(ctx, dst, ctx.getString(R.string.images_exported), ::toast) { DeckExport.writePng(d, s, it) }
    }
    val zipOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { dst ->
        val d = deck; if (dst != null && d != null) scope.exportFile(ctx, dst, ctx.getString(R.string.images_exported), ::toast) { DeckExport.writePngZip(d, it) }
    }
    val mp4Out = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { dst ->
        val d = deck
        if (dst != null && d != null && !exportingVideo) { exportingVideo = true; videoProgress = 0f; stopVideo = false; scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { DeckExport.writeMp4(ctx, d, dst, { videoProgress = it }, { stopVideo }) } }
            exportingVideo = false
            if (r.exceptionOrNull() is java.util.concurrent.CancellationException) quietly { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, dst) }
            toast(ctx.getString(when { r.isSuccess -> R.string.video_exported; r.exceptionOrNull() is java.util.concurrent.CancellationException -> R.string.video_stopped; else -> R.string.cant_export }))
        } }
    }
    fun printDeck() {
        val d = deck ?: return
        toast(ctx.getString(R.string.print_preparing))
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { Printing.render(ctx, title) { Pptx.exportPdf(d, it) } }.getOrNull() }
            if (f != null) Printing.pdf(ctx, f, title) else toast(ctx.getString(R.string.cant_print))
        }
    }
    // The step after Save (leave, from the unsaved-changes dialog) waits for the name of a new file; it was lost before.
    var nameAfter by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun save(after: () -> Unit = {}) {
        val d = deck ?: return
        val t = docUri
        if (t == null) { nameAfter = after; showName = true; return }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ctx.writeBack(t) { val pd = doc; if (pd != null && !outlineMode) pd.write(it) else Pptx.write(d, it) } }
            if (ok) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(R.string.saved)); after() } else { toast(ctx.getString(R.string.read_only_choose_copy)); pptxOut.launch(title) }
        }
    }
    BackHandler(enabled = dirty) { showDiscard = true }
    DraftOnStop(draftKey, dirty, deck?.let { d -> { os -> val pd = doc; if (pd != null && !outlineMode) pd.write(os) else Pptx.write(d, os) } },
        autoUri = docUri, autoWrite = deck?.let { d -> { os -> val pd = doc; if (pd != null && !outlineMode) pd.write(os) else Pptx.write(d, os) } },
        onAutoSaved = { dirty = false })
    BackHandler(enabled = presenting) { presenting = false }

    fun editorPanel(m: Modifier) = @Composable {
        Column(m.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val s = outline.getOrNull(current)
            if (s != null) {
                Text(stringResource(R.string.slide_n, current + 1), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(s.title, { s.title = it; dirty = true }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.title)) }, singleLine = true)
                OutlinedTextField(s.body, { s.body = it; dirty = true }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.bullets_one_per_line)) }, minLines = 4)
                OutlinedTextField(s.notes, { s.notes = it; dirty = true }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.speaker_notes)) }, minLines = 2)
            }
            Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(BThemes) { i, t ->
                    FilterChip(selected = i == themeIdx, onClick = { themeIdx = i; dirty = true }, label = { Text(t.name) },
                        leadingIcon = { Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(t.accent)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(7.dp))) })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExOutlinedButton(onClick = { outline.add(current + 1, BSlide(ctx.getString(R.string.new_slide), "")); current += 1; dirty = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add)) }
                ExOutlinedButton(onClick = { outline.getOrNull(current)?.let { outline.add(current + 1, BSlide(it.title, it.body, it.notes)); current += 1; dirty = true } }) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.duplicate)) }
                ExOutlinedButton(enabled = current > 0, onClick = { outline.add(current - 1, outline.removeAt(current)); current -= 1; dirty = true }) { Icon(Icons.Rounded.ArrowUpward, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.move_earlier)) }
                ExOutlinedButton(enabled = current < outline.lastIndex, onClick = { outline.add(current + 1, outline.removeAt(current)); current += 1; dirty = true }) { Icon(Icons.Rounded.ArrowDownward, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.move_later)) }
                ExOutlinedButton(enabled = outline.size > 1, onClick = { outline.removeAt(current); current = current.coerceAtMost(outline.lastIndex); dirty = true }) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.delete)) }
            }
        }
    }

    // The insert tools, for the bar under the slide and for the panel. A new object is selected, a new text box opens for typing.
    var tableFor by remember { mutableStateOf<Int?>(null) }; var chartFor by remember { mutableStateOf<Int?>(null) }
    // The words that the general layouts put into their boxes. They are only there to say what goes in a box, so a tap picks them whole.
    val samples = listOf(R.string.ph_title, R.string.ph_subtitle, R.string.ph_body, R.string.ph_body, R.string.ph_heading, R.string.ph_heading, R.string.ph_picture).map { stringResource(it) }
    val insert = SlideInsert(
        newSlide = { l -> text.close(); var ok = false; edit(false) { ok = it.addSlide(current, l) }; if (ok) current += 1 },
        newGeneralSlide = { l -> text.close(); slideCommand(DeckSlideCommand.Add(current, l)) { it.addSlide(current, l, samples) }; current += 1 },
        textBox = {
            text.close()
            var ok = false; edit(false) { ok = it.addTextBox(current, "") }
            val dd = doc; val id = if (ok) dd?.objects(current)?.lastOrNull()?.id else null
            if (dd != null && id != null) { selectedObj = id; showEditor = false; text.open(dd, current, id, fresh = true) }
        },
        shape = { k ->
            text.close()
            var id: Int? = null
            edit(false) { dd -> id = if (SlideShapes.isLine(k)) dd.addLine(current, k, ObjColors[5], 0, if (k == "line") 0 else 1) else { dd.addShape(current, k, ObjColors[0]); null } }
            selectedObj = id ?: doc?.objects(current)?.lastOrNull()?.id
        },
        picture = { text.close(); into = null; pickPicture.launch(arrayOf("image/*")) },
        table = { r, c -> text.close(); var id: Int? = null; edit(false) { id = it.addTable(current, r, c, tableFor) }; selectedObj = id },
        chart = { kind, cats, series, name -> text.close(); var id: Int? = null; edit(false) { id = it.addChart(current, kind, cats, series, name, chartFor) }; selectedObj = id })

    fun textPanel(m: Modifier) = @Composable {
        val d = doc; val dk = deck
        if (d != null && dk != null) SlideEditPanel(d, dk, current, m, insert, ::edit, { current = it.coerceIn(0, (d.deck().slides.size - 1).coerceAtLeast(0)) }, selectedObj, { selectedObj = it }, { pickBackground.launch(arrayOf("image/*")) }, slideCommand = ::slideCommand)
    }

    // The open text goes with the slide, the undo steps and the other tools.
    LaunchedEffect(current) { selectedObj = null }
    LaunchedEffect(doc, ver, current, editing, outlineMode) { if (!editing || outlineMode) text.close() else text.follow(doc, current) }
    LaunchedEffect(presenting, editing) { if (presenting) text.close(); if (presenting || !editing) showFind = false }
    BackHandler(enabled = text.isOpen) { text.close() }

    // The screen itself takes keyboard focus, so F5 / Ctrl+S / Ctrl+P work before anything is clicked.
    val rootFocus = remember { FocusRequester() }
    var slideFocus by remember { mutableStateOf(false) }   // the keys go to the slide, not to a field of the panel
    LaunchedEffect(Unit) { quietly { rootFocus.requestFocus() } }
    val slideZoom = remember(uri) { ZoomState() }
    KeepScreenOn()
    LaunchedEffect(current, editing) { if (editing) slideZoom.reset() }
    Scaffold(
        modifier = Modifier.focusRequester(rootFocus).onFocusChanged { slideFocus = it.isFocused }.focusTarget().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || presenting) return@onPreviewKeyEvent false
            if (!editing && !outlineMode && zoomKey(e, slideZoom)) return@onPreviewKeyEvent true
            when {
                e.isCtrlPressed && e.key == Key.S -> { if (outlineMode || dirty) save(); true }
                e.isCtrlPressed && e.key == Key.P -> { printDeck(); true }
                editing && e.isCtrlPressed && e.key == Key.Z -> { if (e.isShiftPressed) redoStep() else undoStep(); true }
                editing && e.isCtrlPressed && e.key == Key.Y -> { redoStep(); true }
                editing && !outlineMode && doc != null && e.isCtrlPressed && (e.key == Key.F || e.key == Key.H) -> { showFind = true; true }
                // The selected object: Delete takes it away, F2 opens its text, Escape lets it go.
                editing && !text.isOpen && slideFocus && selectedObj != null && (e.key == Key.Delete || e.key == Key.Backspace) -> { val o = selectedObj!!; edit(false) { it.removeObject(current, o) }; selectedObj = null; true }
                editing && !text.isOpen && slideFocus && selectedObj != null && e.key == Key.F2 -> { doc?.let { text.open(it, current, selectedObj!!) }; true }
                editing && !text.isOpen && slideFocus && selectedObj != null && e.key == Key.Escape -> { selectedObj = null; true }
                e.key == Key.F5 -> { if (count > 0) { if (!e.isShiftPressed) current = 0; presenting = true }; true }   // F5 from the start, Shift+F5 from here
                else -> false
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Column { TopAppBar(
                navigationIcon = { ExIconButton(onClick = { if (dirty) showDiscard = true else onBack() }) { Icon(if (closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon) R.string.close else R.string.back)) } },
                title = { Text((if (dirty) "● " else "") + title, Modifier.unsavedTitle(title, dirty), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName()) },
                actions = {
                    if (outlineMode) {
                        val canUndo = outlineUndo.isNotEmpty() || outlineLast.let { it != null && it != snapOutline() }
                        ExIconButton(onClick = { outlineUndoStep() }, enabled = canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                        if (!win.compact) ExIconButton(onClick = { outlineRedoStep() }, enabled = outlineRedo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.redo)) }
                    }
                    if (editing && !outlineMode) {
                        val h = historyVer
                        ExIconButton(onClick = { undoStep() }, enabled = h >= 0 && history.canUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                        if (!win.compact || history.canRedo) ExIconButton(onClick = { redoStep() }, enabled = h >= 0 && history.canRedo) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.redo)) }
                    }
                    // On a phone Find is in More, so the file name has room.
                    if (editing && !outlineMode && doc != null && !win.compact) ExIconButton(onClick = { showFind = true }) { Icon(Icons.Rounded.FindReplace, stringResource(R.string.find_and_replace)) }
                    if (outlineMode && win.compact) ExIconButton(onClick = { showEditor = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit_slide)) }
                    // Editing has its own button in the bar. On a phone the slide itself comes first: tap a text to change it. The panel is one tap away.
                    if (!editing && !outlineMode && staticDeck == null) ExIconButton(onClick = { editing = true }) {
                        Icon(Icons.Rounded.Edit, stringResource(R.string.edit_text_slides)) }
                    // While editing on a phone, Present moves to More so the file name keeps room in the bar.
                    if (!(editing && win.compact)) ExIconButton(onClick = { presenting = true }, enabled = count > 0) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.present)) }
                    SaveAction(outlineMode || dirty) { save() }
                    Box {
                        ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(menu, { menu = false }) {
                            if (staticDeck != null) DropdownMenuItem(text = { Text(stringResource(R.string.convert_to_editable_outline)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; outline.addAll(deckToOutline(staticDeck!!)); outlineMode = true; docUri = null; dirty = true; current = 0 })
                            // A new deck starts as a quick outline with a theme; from here on it is edited like any .pptx (text boxes, layouts,
                            // backgrounds, transitions, notes, pictures, free placement).
                            if (outlineMode) DropdownMenuItem(text = { Text(stringResource(R.string.open_slide_editor)) }, leadingIcon = { Icon(Icons.Rounded.Slideshow, null) }, onClick = {
                                menu = false
                                val bytes = java.io.ByteArrayOutputStream().also { Pptx.write(outlineDeck, it) }.toByteArray()
                                doc = PptxDoc(readZip(bytes.inputStream())); outlineMode = false; editing = true; dirty = true; showEditor = false
                            })
                            if (editing && win.compact) DropdownMenuItem(text = { Text(stringResource(R.string.present)) }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) }, enabled = count > 0, onClick = { menu = false; presenting = true })
                            if (!outlineMode && staticDeck == null) DropdownMenuItem(text = { Text(if (editing) stringResource(R.string.done_editing) else stringResource(R.string.edit_text_slides)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; editing = !editing })
                            if (editing && !outlineMode && doc != null && win.compact) DropdownMenuItem(text = { Text(stringResource(R.string.find_and_replace)) }, leadingIcon = { Icon(Icons.Rounded.FindReplace, null) }, onClick = { menu = false; showFind = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.print)) }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = { menu = false; printDeck() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_as_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; showPdfOptions = true }, enabled = count > 0)
                            DropdownMenuItem(text = { Text(stringResource(R.string.notes_page)) }, leadingIcon = { Icon(Icons.Rounded.EditNote, null) }, onClick = { menu = false; showNotesPage = true }, enabled = count > 0)
                            if (!outlineMode && doc != null) DropdownMenuItem(text = { Text(stringResource(R.string.comments)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Comment, null) }, onClick = { menu = false; showComments = true }, enabled = count > 0)
                            DropdownMenuItem(text = { Text(stringResource(R.string.preview_transition)) }, leadingIcon = { Icon(Icons.Rounded.Replay, null) }, onClick = { menu = false; showPreview = true }, enabled = count > 0)
                            DropdownMenuItem(text = { Text(stringResource(R.string.slide_sorter)) }, leadingIcon = { Icon(Icons.Rounded.GridView, null) }, onClick = { menu = false; showSorter = true }, enabled = count > 0)
                            // One item and a small choice (this slide or all, PNG or JPG) in place of four export lines.
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_pictures)) }, leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null) }, onClick = { menu = false; showPictures = true }, enabled = count > 0)
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_video)) }, leadingIcon = { Icon(Icons.Rounded.Movie, null) }, onClick = { menu = false; mp4Out.launch(title.substringBeforeLast('.') + ".mp4") }, enabled = count > 0 && !exportingVideo)
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_a_copy_pptx)) }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { menu = false; pptxOut.launch(title) })
                            docUri?.let { u -> DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(u) }) }
                        }
                    }
                })
            val dd = doc
            if (showFind && editing && !outlineMode && !presenting && dd != null) DeckFindBar(dd, current, found,
                onFound = { h -> found = h; if (h != null) { text.close(); current = h.slide } },
                edit = { change -> text.close(); edit(false, change) }, say = ::toast, onClose = { showFind = false; quietly { rootFocus.requestFocus() } }) }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
            val d = deck
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_open_presentation), error!!, Modifier.align(Alignment.Center))
                d == null -> LoadingWithText(stringResource(R.string.opening_ellipsis), Modifier.align(Alignment.Center))
                else -> {
                    // The slide menu (a long press or a right-click on a slide or its thumbnail): copy its text and present from it;
                    // while editing, also duplicate, move, hide and delete it.
                    val slideMenu: @Composable ColumnScope.(Int, () -> Unit) -> Unit = { i, close ->
                        val sl = d.slides.getOrNull(i)
                        MenuRow(R.string.copy_text, Icons.Rounded.ContentCopy, enabled = sl != null && slideText(sl).isNotEmpty()) { close(); sl?.let { copyText(ctx, slideText(it)) } }
                        MenuRow(R.string.present, Icons.Rounded.PlayArrow) { close(); current = i; presenting = true }
                        val dd = doc
                        if (editing && !outlineMode && dd != null) {
                            HorizontalDivider()
                            MenuRow(R.string.duplicate, Icons.Rounded.ContentCopy) { close(); slideCommand(DeckSlideCommand.Duplicate(i)) { it.duplicate(i) }; current = i + 1 }
                            MenuRow(R.string.move_earlier, Icons.Rounded.ArrowUpward, enabled = i > 0) { close(); slideCommand(DeckSlideCommand.Move(i, i - 1)) { it.move(i, i - 1) }; current = i - 1 }
                            MenuRow(R.string.move_later, Icons.Rounded.ArrowDownward, enabled = i < count - 1) { close(); slideCommand(DeckSlideCommand.Move(i, i + 1)) { it.move(i, i + 1) }; current = i + 1 }
                            if (sl != null) MenuRow(R.string.hide_slide, if (sl.hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff) { close(); edit(false) { it.setHidden(i, !sl.hidden) } }
                            MenuRow(R.string.delete, Icons.Rounded.Delete, enabled = count > 1) { close(); slideCommand(DeckSlideCommand.Delete(i)) { it.delete(i) }; current = i.coerceAtMost(count - 2).coerceAtLeast(0) }
                        }
                    }
                    val noted = remember(doc, readVer, d.slides.size, outlineMode) { if (outlineMode) emptyList() else doc?.let { x -> d.slides.indices.map { x.comments(it).size } }.orEmpty() }
                    fun commentsOf(i: Int) = noted.getOrElse(i) { 0 }
                    val thumbs: @Composable () -> Unit = {
                        if (win.compact) LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(d.slides) { i, s -> Thumb(i, s, d, i == current, { close -> slideMenu(i, close) }) { current = i } }
                        } else LazyColumn(Modifier.width(200.dp).fillMaxHeight(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(d.slides) { i, s -> Thumb(i, s, d, i == current, { close -> slideMenu(i, close) }) { current = i } }
                        }
                    }
                    val stage: @Composable (Modifier) -> Unit = { m ->
                        val onSlide = editing && !outlineMode && doc?.supportsObjects == true   // its stage has its own edges, so a zoomed slide reaches them
                        Box(if (onSlide) m else m.padding(16.dp), contentAlignment = Alignment.Center) { d.slides.getOrNull(current)?.let { sl ->
                            val dd = doc
                            if (editing && !outlineMode && dd != null && dd.supportsObjects) {
                                // A table is as high as its rows with their text, which can be more than its frame in the file.
                                val objs = remember(dd, readVer, current) { dd.objects(current).map { o -> if (o.kind != "table") o else
                                    sl.shapes.firstOrNull { it.grid != null && it.key == o.key }?.grid?.let { g -> o.tall(SlideTable.heights(g, 4f).sum() / d.hPt) } ?: o } }
                                // The empty places of the layout, by the object that each one is.
                                val places = remember(sl, objs) { val by = sl.shapes.filter { it.place != null && it.key != null }.associate { it.key!! to it.place!! }
                                    objs.mapNotNull { o -> o.key?.let { by[it] }?.let { p -> o.id to p } }.toMap() }
                                fun open(o: SObject, at: androidx.compose.ui.geometry.Offset?) {
                                    val shape = sl.shapes.firstOrNull { it.key != null && it.key == o.key }
                                    if (shape?.waitsForObject == true) when (shape.place) {
                                        "tbl" -> tableFor = o.id
                                        "chart" -> chartFor = o.id
                                        else -> { into = o.id; pickPicture.launch(arrayOf("image/*")) }
                                    } else text.open(dd, current, o.id, at)
                                }
                                val words = PlaceKinds.associateWith { placeWords(it) }
                                val primary = `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current.primary.toArgb()
                                SlideStage(d.shape, d.wPt, text, Modifier.fillMaxSize(), show = foundAt.takeIf { found != null }) { w, h ->
                                    text.k = w / d.wPt
                                    val shown = text.backing?.takeIf { text.isOpen } ?: sl
                                    SlideCanvas(shown, d, Modifier.fillMaxSize())
                                    found?.takeIf { it.slide == current && !text.isOpen }?.let { f -> FoundText(sl, f, w, h, w / d.wPt) { foundAt = it } }
                                    Canvas(Modifier.matchParentSize()) { drawIntoCanvas { c -> Pptx.drawPlaces(c.nativeCanvas, shown, size.width, size.height, d.wPt, (primary and 0xFFFFFF) or 0x80000000.toInt(), if (text.isOpen) text.shape else -1) { words[it] ?: words.getValue("body") } } }
                                    ObjectOverlay(objs, selectedObj, { selectedObj = it; if (it != text.id) text.close() }, { o, x, y, ow, oh -> edit(false) {
                                            if (o.kind == "table") sl.shapes.indexOfFirst { s -> s.grid != null && s.key == o.key }.takeIf { i -> i >= 0 }?.let { i -> it.fitRows(current, i, SlideTable.heights(sl.shapes[i].grid!!, text.k)) }
                                            it.updateObject(current, o.id, x, y, ow, oh, null) } }, Modifier.matchParentSize(),
                                        // A long press or a right-click on an object: edit its text, duplicate, order and delete it.
                                        menu = { o, close ->
                                            if (o.kind !in setOf("picture", "chart", "line")) MenuRow(R.string.edit_the_text, Icons.Rounded.Edit) { close(); open(o, null) }
                                            MenuRow(R.string.duplicate, Icons.Rounded.ContentCopy) { close(); var id: Int? = null; edit(false) { id = it.duplicateObject(current, o.id) }; selectedObj = id }
                                            MenuRow(R.string.bring_forward, Icons.Rounded.FlipToFront) { close(); edit(false) { it.reorderObject(current, o.id, true) } }
                                            MenuRow(R.string.send_backward, Icons.Rounded.FlipToBack) { close(); edit(false) { it.reorderObject(current, o.id, false) } }
                                            MenuRow(R.string.delete, Icons.Rounded.Delete) { close(); edit(false) { it.removeObject(current, o.id) }; selectedObj = null }
                                        }, places = places,
                                        hasWords = { o, p -> if (o.kind == "table") text.cellWords(dd, current, o, p) else sl.shapes.any { s -> s.key != null && s.key == o.key && s.lines.any { it.ref != null && it.words.isNotBlank() } &&
                                            p.x in s.x..(s.x + s.w) && p.y in s.y..(s.y + s.h) } },
                                        onOpen = ::open) { ow, oh ->
                                        SlideTextField(text, sl.bg, ow, oh, d.wPt, primary, samples) { redo -> if (redo) redoStep() else undoStep() }
                                    }
                                    // The size of a table for an empty place, at that place.
                                    tableFor?.let { id -> objs.firstOrNull { it.id == id }?.let { o ->
                                        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((o.x * w).toInt(), (o.y * w * d.hPt / d.wPt).toInt()) }) { TableMenu(true, { tableFor = null }) { r, c -> tableFor = id; insert.table(r, c); tableFor = null } } } }
                                    if (chartFor != null) ChartInsertDialog({ chartFor = null }) { kind, cats, series, name -> insert.chart(kind, cats, series, name); chartFor = null }
                                    if (!text.isOpen) SlideCommentsMark(commentsOf(current), Modifier.align(Alignment.TopEnd)) { showComments = true }
                                }
                            } else androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                // Reading: pinch, Ctrl + wheel or Ctrl + = to look closer at small text, then drag to pan.
                                val w = constraints.maxWidth.toFloat()
                                var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
                                Box(Modifier.fillMaxSize().pinchZoom(slideZoom, null, w, constraints.maxHeight.toFloat())
                                    .pointerInput(slideZoom) { detectTapGestures(onDoubleTap = { slideZoom.toggle(it) }) }, contentAlignment = Alignment.Center) {
                                    Box(Modifier.widthIn(max = 1000.dp).aspectRatio(d.shape).onContextPress { menuAt = it }) {
                                        SlideCanvas(sl, d, Modifier.fillMaxSize().zoomed(slideZoom))
                                        MenuAt(menuAt, { menuAt = null }) { slideMenu(current) { menuAt = null } }
                                        SlideCommentsMark(commentsOf(current), Modifier.align(Alignment.TopEnd)) { showComments = true }
                                    }
                                }
                            }
                        } }
                    }
                    if (win.compact && !editing && !outlineMode) {
                        // Reading on a phone: every slide full width in one scroll (no small stage floating in empty space).
                        val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = current.coerceIn(0, d.slides.lastIndex.coerceAtLeast(0)))
                        // The slide that fills the screen most is the current one (Play starts there); at the end of the list it is the last slide.
                        LaunchedEffect(list) { snapshotFlow { mostVisiblePage(list) }.collect { current = it } }
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                        val w = constraints.maxWidth.toFloat()
                        LazyColumn(Modifier.fillMaxSize().pinchZoom(slideZoom, list, w).zoomed(slideZoom),
                            state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            itemsIndexed(d.slides) { i, s ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
                                    Box(Modifier.fillMaxWidth().onContextPress { menuAt = it }) {
                                        SlideCanvas(s, d, Modifier.fillMaxWidth().shadow(3.dp, MaterialTheme.shapes.small).clip(MaterialTheme.shapes.small), border = false)
                                        MenuAt(menuAt, { menuAt = null }) { slideMenu(i) { menuAt = null } }
                                        SlideCommentsMark(commentsOf(i), Modifier.align(Alignment.TopEnd)) { current = i; showComments = true }
                                    }
                                    Text(pageOf(i + 1, d.slides.size), style = MaterialTheme.typography.labelSmall.counterDirection(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        }
                    } else if (win.compact) Column(Modifier.fillMaxSize().imePadding()) {
                        stage(Modifier.weight(1f).fillMaxWidth())
                        val dd = doc
                        if (editing && !outlineMode && dd != null) {
                            if (text.isOpen) SlideTextBar(text, Modifier.fillMaxWidth())
                            else if (!showFind) {   // the Find bar and the keyboard take their room from the tools, not from the slide
                                if (selectedObj == null) Text(stringResource(R.string.tap_text_hint), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                SlideInsertBar(dd, d.wPt / d.hPt, insert, Modifier.fillMaxWidth()) { showEditor = true }
                                thumbs()
                            }
                        } else thumbs()
                    }
                    else Row(Modifier.fillMaxSize()) {
                        // A medium window (tablet upright, foldable) with the 340dp edit panel open had no room left for the slide
                        // beside a 200dp thumbnail column: there the column is left out (the panel has its own slide row).
                        if (win.expanded || !(outlineMode || editing)) { thumbs(); VerticalDivider() }
                        Column(Modifier.weight(1f).fillMaxHeight().imePadding()) {
                            if (text.isOpen) SlideTextBar(text, Modifier.fillMaxWidth())
                            stage(Modifier.weight(1f).fillMaxWidth())
                        }
                        if (outlineMode) { VerticalDivider(); editorPanel(Modifier.width(340.dp).fillMaxHeight())() } else if (editing) { VerticalDivider(); textPanel(Modifier.width(340.dp).fillMaxHeight())() }
                    }
                }
            }
        }
    }

    if (showEditor && (outlineMode || editing)) ModalBottomSheet(onDismissRequest = { showEditor = false }) { (if (outlineMode) editorPanel(Modifier.fillMaxWidth().padding(bottom = 24.dp)) else textPanel(Modifier.fillMaxWidth().padding(bottom = 24.dp)))() }

    if (presenting && deck != null) {
        // Hidden slides are skipped in the show (as in PowerPoint and Impress), unless every slide is hidden.
        val all = deck
        val shown = remember(all) { all.slides.indices.filter { !all.slides[it].hidden }.ifEmpty { all.slides.indices.toList() } }
        val showDeck = remember(all, shown) { Deck(shown.map { all.slides[it] }, all.wPt, all.hPt) }
        val start = remember { shown.indexOfFirst { it >= current }.let { if (it < 0) shown.lastIndex else it } }
        SlideShow(showDeck, start, { current = shown.getOrElse(it) { current } }, { presenting = false }, inkKey = draftKey, deckTitle = title, places = shown)
    }
    if (showSorter) deck?.let { d ->
        // Slide sorter: every slide in a grid; tap to go there, long-press/right-click for the slide menu,
        // arrows move a slide earlier/later while editing (outline decks reorder their outline).
        androidx.compose.ui.window.Dialog(onDismissRequest = { showSorter = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.slide_sorter), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        ExIconButton(onClick = { showSorter = false }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    }
                    LazyVerticalGrid(GridCells.Adaptive(170.dp), Modifier.weight(1f), contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        gridItemsIndexed(d.slides) { i, s ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                var open by remember { mutableStateOf(false) }
                                Box(Modifier.onSecondaryClick { open = true }.clickable { current = i; showSorter = false }) {
                                    DropdownMenu(open, { open = false }) {
                                        MenuRow(R.string.present, Icons.Rounded.PlayArrow) { open = false; current = i; showSorter = false; presenting = true }
                                        if ((editing && !outlineMode && doc != null) || outlineMode) {
                                            MenuRow(R.string.duplicate, Icons.Rounded.ContentCopy) { open = false
                                                if (outlineMode) { outline.getOrNull(i)?.let { outline.add(i + 1, BSlide(it.title, it.body, it.notes)) }; dirty = true } else slideCommand(DeckSlideCommand.Duplicate(i)) { it.duplicate(i) } }
                                            MenuRow(R.string.delete, Icons.Rounded.Delete, enabled = count > 1) { open = false
                                                if (outlineMode) { outline.removeAt(i); dirty = true } else slideCommand(DeckSlideCommand.Delete(i)) { it.delete(i) }
                                                current = current.coerceAtMost(count - 2).coerceAtLeast(0) }
                                        }
                                    }
                                    SlideCanvas(s, d, Modifier.fillMaxWidth().graphicsLayer { alpha = if (s.hidden) 0.45f else 1f }
                                        .pickRing(i == current, RoundedCornerShape(8.dp), Color.Transparent))
                                    if (s.hidden) Icon(Icons.Rounded.VisibilityOff, stringResource(R.string.hidden_slide), Modifier.align(Alignment.Center).size(28.dp), tint = MaterialTheme.colorScheme.onSurface)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if ((editing && !outlineMode && doc != null) || outlineMode) {
                                        ExIconButton(onClick = { if (outlineMode) { outline.add(i - 1, outline.removeAt(i)); dirty = true } else slideCommand(DeckSlideCommand.Move(i, i - 1)) { it.move(i, i - 1) }; current = i - 1 }, enabled = i > 0) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.move_earlier)) }
                                    }
                                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium)
                                    if ((editing && !outlineMode && doc != null) || outlineMode) {
                                        ExIconButton(onClick = { if (outlineMode) { outline.add(i + 1, outline.removeAt(i)); dirty = true } else slideCommand(DeckSlideCommand.Move(i, i + 1)) { it.move(i, i + 1) }; current = i + 1 }, enabled = i < count - 1) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.move_later)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showPictures) {
        var all by remember { mutableIntStateOf(0) }; var jpg by remember { mutableIntStateOf(0) }
        AlertDialog(onDismissRequest = { showPictures = false }, title = { Text(stringResource(R.string.export_pictures).trimEnd('…')) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ConnectedChoice(listOf(stringResource(R.string.this_slide), stringResource(R.string.all_slides)), all, { all = it })
                ConnectedChoice(listOf("PNG", "JPG"), jpg, { jpg = it })
            } },
            confirmButton = { ExTextButton(onClick = {
                showPictures = false
                val base = title.substringBeforeLast('.')
                when {
                    all == 0 && jpg == 0 -> pngOut.launch("$base-slide-${current + 1}.png")
                    all == 0 -> jpgOut.launch("$base-slide-${current + 1}.jpg")
                    jpg == 0 -> zipOut.launch("$base-slides.zip")
                    else -> jpgZipOut.launch("$base-slides-jpg.zip")
                }
            }) { Text(stringResource(R.string.export)) } },
            dismissButton = { ExTextButton(onClick = { showPictures = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showPdfOptions && deck != null) PdfOptionsDialog(count, pdfOptions, { showPdfOptions = false }) { opt ->
        pdfOptions = opt; showPdfOptions = false; pdfOut.launch(title.substringBeforeLast('.') + ".pdf")
    }
    if (showNotesPage) deck?.let { NotesPageDialog(it, current) { showNotesPage = false } }
    if (showComments && !outlineMode) doc?.let { SlideCommentsSheet(it, current, readVer, { block -> edit(false, block) }) { showComments = false } }
    if (showPreview) deck?.let { SlidePreviewDialog(it, current) { showPreview = false } }
    if (showName) {
        var name by remember { mutableStateOf(sourceName?.substringBeforeLast('.') ?: outline.firstOrNull()?.title?.take(40)?.trim().orEmpty().ifBlank { ctx.getString(R.string.name_presentation) }) }
        val ext = if (doc is OdpDoc && !outlineMode) ".odp" else ".pptx"
        AlertDialog(onDismissRequest = { showName = false; nameAfter = null }, title = { Text(stringResource(R.string.save_presentation)) },
            // An OpenDocument deck (a copy of an .otp / .fodp) is written as ODP, so its name must end in .odp, not .pptx.
            text = { OutlinedTextField(name, { name = it }, singleLine = true, suffix = { Text(ext) }, label = { Text(stringResource(R.string.file_name)) }) },
            confirmButton = { ExTextButton(enabled = name.isNotBlank(), onClick = {
                val fname = name.trim().replace('/', '-') + ext; showName = false
                scope.launch {
                    // A failed write (full storage, a name the folder refuses) keeps the work and says so; it stopped the app.
                    withContext(Dispatchers.IO) { runCatching { ctx.saveToLibrary(fname) { val pd = doc; if (pd != null && !outlineMode) pd.write(it) else Pptx.write(deck!!, it) } } }
                        .onSuccess { docUri = it; Stamps.land(ctx, R.string.stamp_saved); dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(R.string.saved_to_folder, APP_FOLDER)); nameAfter?.invoke(); nameAfter = null }
                        .onFailure { toast(ctx.getString(R.string.save_failed_try_again)) }
                }
            }) { Text(stringResource(R.string.save)) } }, dismissButton = { ExTextButton(onClick = { showName = false; nameAfter = null }) { Text(stringResource(R.string.cancel)) } })
    }
    askPassword?.let { wrong ->
        PasswordDialog(wrong, onCancel = { askPassword = null; onBack() }, title = stringResource(R.string.this_file_is_protected)) { askPassword = null; password = it }
    }
    if (showDiscard) AlertDialog(onDismissRequest = { showDiscard = false }, title = { Text(stringResource(R.string.unsaved_changes)) }, text = { Text(stringResource(R.string.save_before_leaving)) },
        confirmButton = { ExTextButton(onClick = { showDiscard = false; save { onBack() } }) { Text(stringResource(R.string.save)) } },
        dismissButton = { Row { ExTextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.keep_editing)) }; ExTextButton(onClick = { showDiscard = false; dirty = false; Drafts.clear(ctx, draftKey); onBack() }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } } })
    draft?.let { f ->
        RestoreDraftDialog(f, onRestore = {
            draft = null
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { val z = f.inputStream().use { readZip(it) }; if (z.containsKey("content.xml")) OdpDoc(z) else PptxDoc(z) } }
                    .onSuccess { doc = it; outlineMode = false; staticDeck = null; current = 0; dirty = true }
            }
        }, onDiscard = { draft = null; Drafts.clear(ctx, draftKey) })
    }
}

/** The kinds of empty places that a layout can have. */
private val PlaceKinds = listOf("title", "ctrTitle", "subTitle", "body", "pic", "clipArt", "tbl", "chart")

@Composable
private fun Thumb(i: Int, s: SlideM, d: Deck, on: Boolean, menu: @Composable ColumnScope.(close: () -> Unit) -> Unit, onClick: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.onSecondaryClick { open = true }.clickable(onClickLabel = stringResource(R.string.go_to_slide_n, i + 1)) { onClick() }) {
        DropdownMenu(open, { open = false }) { menu { open = false } }
        Box(Modifier.width(150.dp).pickRing(on, RoundedCornerShape(8.dp), Color.Transparent).padding(2.dp)) {
            SlideCanvas(s, d, Modifier.fillMaxWidth().graphicsLayer { alpha = if (s.hidden) 0.45f else 1f })
            if (s.hidden) Icon(Icons.Rounded.VisibilityOff, stringResource(R.string.hidden_slide), Modifier.align(Alignment.Center).size(28.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.icon).padding(4.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, textDecoration = if (s.hidden) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
    }
}

/** The words of a slide, shape by shape (table cells too), one line each. */
private val slideTexts = java.util.WeakHashMap<SlideM, String>()
/** [slideText], kept per slide, at most 400 characters (what TalkBack reads for a slide picture). */
internal fun slideTextCached(s: SlideM): String = synchronized(slideTexts) { slideTexts.getOrPut(s) { slideText(s).replace('\n', ' ').take(400) } }
internal fun slideText(s: SlideM): String =
    s.shapes.flatMap { sh -> sh.lines.map { it.text } + (sh.table?.flatten() ?: emptyList()) }.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

/** PDF export choices: layout (slides, handouts, notes pages), which slides, black and white, notes lines. */
@Composable
private fun PdfOptionsDialog(count: Int, initial: SlidePdfOptions, onDismiss: () -> Unit, onExport: (SlidePdfOptions) -> Unit) {
    var perPage by remember { mutableIntStateOf(initial.perPage) }
    var notesPages by remember { mutableStateOf(initial.notesPages) }
    var grayscale by remember { mutableStateOf(initial.grayscale) }
    var notesLines by remember { mutableStateOf(initial.notesLines) }
    var range by remember { mutableStateOf("") }
    val pages = DeckExport.parsePageRange(range, count)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.pdf_export_options)) },
        text = {
            // Scrolls: on a phone held sideways or with large text the last rows and the buttons were cut off.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.pdf_layout), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !notesPages && perPage == 1, onClick = { notesPages = false; perPage = 1 },
                        label = { Text(stringResource(R.string.pdf_one_per_page)) })
                    for (n in listOf(2, 3, 4, 6)) FilterChip(selected = !notesPages && perPage == n,
                        onClick = { notesPages = false; perPage = n },
                        label = { Text(stringResource(R.string.pdf_handouts, n)) })
                    FilterChip(selected = notesPages, onClick = { notesPages = true },
                        label = { Text(stringResource(R.string.pdf_notes_pages)) })
                }
                OutlinedTextField(range, { range = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.pdf_page_range)) },
                    placeholder = { Text(stringResource(R.string.pdf_page_range_hint)) },
                    isError = pages == null,
                    supportingText = { if (pages == null) Text(stringResource(R.string.pdf_page_range_invalid)) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pdf_grayscale), Modifier.weight(1f))
                    Switch(grayscale, { grayscale = it })
                }
                val linesOk = !notesPages && perPage == 3
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.pdf_notes_lines), color = if (linesOk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        // Says why the switch is grey.
                        if (!linesOk) Text(stringResource(R.string.notes_lines_only_3), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(notesLines, { notesLines = it }, enabled = linesOk)
                }
            }
        },
        confirmButton = {
            ExTextButton(enabled = pages != null, onClick = {
                onExport(SlidePdfOptions(pages = pages, perPage = perPage, grayscale = grayscale,
                    notesLines = notesLines, notesPages = notesPages))
            }) { Text(stringResource(R.string.export)) }
        },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** One step of the outline editor's undo: each slide's title, body and notes, and the theme. */
internal data class OutlineSnap(val slides: List<Triple<String, String, String>>, val theme: Int)
