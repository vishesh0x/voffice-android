package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import `in`.visheshraghuvanshi.voffice.core.Drafts
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material3.AssistChip
import `in`.visheshraghuvanshi.voffice.office.Runs
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import `in`.visheshraghuvanshi.voffice.office.TextCase
import `in`.visheshraghuvanshi.voffice.office.Notes as DocNotes
import `in`.visheshraghuvanshi.voffice.office.Templates
import androidx.compose.material.icons.automirrored.rounded.*
import `in`.visheshraghuvanshi.voffice.office.DocHistory
import `in`.visheshraghuvanshi.voffice.core.Printing
import androidx.compose.ui.input.key.isShiftPressed
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.res.pluralStringResource
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.readDoc

private const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

private fun writeDoc(m: DocModel, name: String, os: java.io.OutputStream) = Formats.writeDoc(m, name, os)

/** paragraph-based rich editor for .docx / .md / .txt with PDF export. */
@Composable
fun WordScreen(uri: Uri?, onBack: () -> Unit, onOpenSaved: (Uri) -> Unit, closeIcon: Boolean = false, template: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    val snack = remember { SnackbarHostState() }
    // A light confirm tap when the file is saved (no other change on screen but the snackbar).
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var model by remember(uri) { mutableStateOf<DocModel?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var docUri by remember(uri) { mutableStateOf(uri) }
    var suggested by remember(uri) { mutableStateOf<String?>(null) }
    var dirty by remember(uri) { mutableStateOf(false) }
    // Markdown, plain text and EPUB books have no printed page: they fit the screen width (readable text) instead of an A4 sheet.
    var pageless by remember(uri) { mutableStateOf(false) }
    // Counts edits: undo history and the word count follow it, so a keystroke does not copy or read the whole document.
    var edits by remember(uri) { mutableIntStateOf(0) }
    fun changed() { dirty = true; edits++ }
    // Unsaved changes are written to a draft when the app goes to the background (Android may then close it to free memory) and offered back on the next open.
    val draftKey = remember(uri) { Drafts.key(uri, "docx") }
    var draft by remember(uri) { mutableStateOf<java.io.File?>(null) }
    val macros = rememberMacros(uri, model != null)
    DraftOnStop(draftKey, dirty, model?.let { m -> macros.into("draft.docm", macros.toSave(docUri == null), { null }) { os -> Formats.writeDoc(m, "draft.docx", os) } },
        autoUri = docUri, autoWrite = model?.let { m -> { os -> writeDoc(m, docUri?.let { ctx.queryMeta(it).name } ?: "draft.docx", os) } },
        macros = macros.toSave(false), onAutoSaved = { dirty = false; macros.changed = false })
    var focused by remember { mutableIntStateOf(0) }
    // Pictures and tables show as selected, and an empty paragraph shows its hint, only once the user has picked a block: a file
    // that starts with a picture should not open with it selected.
    var touched by remember { mutableStateOf(false) }
    // Paragraphs with keyboard focus right now: the formatting toolbar is shown only while typing (reading shows just the page).
    var typing by remember { mutableIntStateOf(0) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var focusPara by remember { mutableStateOf<Para?>(null) }
    var styleMenu by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showName by remember { mutableStateOf(false) }
    var nameAfter by remember { mutableStateOf<(() -> Unit)?>(null) }
    var askRejectReload by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    // The grammar problems to ignore while this document is open.
    val grammarIgnored = remember(uri) { mutableSetOf<String>() }
    var reader by remember { mutableStateOf<ReadAloud?>(null) }
    DisposableEffect(Unit) { onDispose { reader?.shutdown() } }
    var showDiscard by remember { mutableStateOf(false) }
    var showOutline by remember { mutableStateOf(false) }
    var insertMenu by remember { mutableStateOf(false) }
    var showHF by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var changesSeen by remember(uri) { mutableStateOf(false) }
    /** List item of paragraph [i] (the header, when there is one, is item 0). */
    /** The list item of paragraph [i]: the items above the paragraphs (the tracked-changes banner, the header strip) are counted with
     *  the same conditions that show them, or every jump (Find, Outline, Comments, Read aloud) landed one paragraph early. */
    fun itemOf(i: Int): Int {
        val m = model ?: return i
        val banner = m.trackedChanges > 0 && !changesSeen
        val art = if (m.firstPage) `in`.visheshraghuvanshi.voffice.office.HfArt() else m.headerArt
        val header = m.headerOn(1).isNotBlank() || art.pic != null || art.rule.isNotEmpty()
        return i + (if (banner) 1 else 0) + (if (header) 1 else 0)
    }
    var showTable by remember { mutableStateOf(false) }
    var showFormat by remember { mutableStateOf(false) }
    var showLink by remember { mutableStateOf(false) }
    var showPageSetup by remember { mutableStateOf(false) }
    var showWordCount by remember { mutableStateOf(false) }
    var showSymbols by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showMerge by remember { mutableStateOf(false) }
    var showWatermark by remember { mutableStateOf(false) }
    var showSpelling by remember { mutableStateOf(false) }
    var showGrammar by remember { mutableStateOf(false) }
    var showThesaurus by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showAddBookmark by remember { mutableStateOf(false) }
    var showCaption by remember { mutableStateOf(false) }
    var showCrossRef by remember { mutableStateOf(false) }
    var showEquation by remember { mutableStateOf(false) }
    var showTextBox by remember { mutableStateOf(false) }
    var showThumbs by remember { mutableStateOf(false) }
    var showSpread by remember { mutableStateOf(false) }
    var showCustomStyle by remember { mutableStateOf(false) }
    var readingMode by rememberSaveable { mutableIntStateOf(0) } // 0 paper, 1 sepia, 2 dark (view only)
    var rulerOn by rememberSaveable { mutableStateOf(false) }
    var gridOn by rememberSaveable { mutableStateOf(false) }
    // Web layout: no page frame; the text fills the window width, as a pageless file (Markdown, text) always does.
    var webLayout by rememberSaveable { mutableStateOf(false) }
    // Spelling as you type, with the device's spell checker; red wavy lines under words it does not know.
    val speller = remember { Speller(ctx) }
    DisposableEffect(speller) { onDispose { speller.close() } }
    var spellOn by rememberSaveable { mutableStateOf(true) }
    var spellRound by remember { mutableIntStateOf(0) }
    var mergeData by remember { mutableStateOf<MergeData?>(null) }
    var sourceName by remember { mutableStateOf<String?>(null) }
    val title = remember(docUri, sourceName) { docUri?.let { ctx.queryMeta(it).name } ?: sourceName ?: ctx.getString(R.string.name_untitled) + ".docx" }

    // A password-protected .docx: the password the user typed (null until then), and whether the dialog asks (false) or asks again (true).
    var password by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(uri, password) {
        if (uri == null) {
            model = if (template != null && template != "blank") Templates.doc(template) else DocModel(listOf(Para(PStyle.TITLE, ""), Para()))
            if (template != null && template != "blank") { suggested = templateName(ctx, Kind.DOC, template); sourceName = "$suggested.docx" }
            else draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
            return@LaunchedEffect
        }
        try {
            // The name is read off the main thread too: a cloud provider can take a while to answer.
            val nm = withContext(Dispatchers.IO) { ctx.queryMeta(uri).name }
            val format = withContext(Dispatchers.IO) { Formats.detect(ctx, uri, nm) }
            pageless = format in PAGELESS || nm.substringAfterLast('.', "").lowercase() in PAGELESS
            model = withContext(Dispatchers.IO) {
                val m = password?.let { p -> OfficePassword.open(ctx, uri, p).inputStream().use { Formats.readDoc(it, format, keepChanges = true) } }
                    ?: Formats.readDoc(ctx, uri, nm, format, keepChanges = true)
                newDates(m, nm)
            }
            // Legacy .doc, .docm / .dotx and files whose content is not what the name says are opened as a copy: the first Save asks
            // for a modern name instead of overwriting the original with something else.
            ctx.recordOpened(uri)
            if (Formats.opensAsCopy(nm, format)) { docUri = null; sourceName = nm; suggested = nm.substringBeforeLast('.') }
            // A damaged file shows what could be read. It opens as a copy, so that Save never writes that part over the whole file.
            if (model?.damaged == true) {
                docUri = null; sourceName = nm; suggested = nm.substringBeforeLast('.')
                scope.launch { snack.showSnackbar(ctx.getString(R.string.opened_damaged), withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long) }
            }
            draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
        } catch (e: Throwable) {
            if (withContext(Dispatchers.IO) { OfficePassword.shouldAsk(ctx, uri, e, password) }) askPassword = password != null
            else error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_open_document_msg))
        }
    }

    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }
    /** Reject all tracked changes of a file that has no revision marks in the model: read the file again without them. */
    fun rejectByReload() {
        val u = uri ?: return
        scope.launch {
            val nm = ctx.queryMeta(u).name
            val again = withContext(Dispatchers.IO) { runCatching { Formats.readDoc(ctx, u, nm, Formats.detect(ctx, u, nm), rejectChanges = true) }.getOrNull() }
            if (again != null) { model = again; changed(); toast(ctx.getString(R.string.changes_rejected)) }
        }
    }
    // Undo / redo: the document's state is recorded when edits pause (and right before an undo).
    // (And the fonts that the file carries are ready before its text is drawn.)
    val history = remember(model) { model?.let { `in`.visheshraghuvanshi.voffice.office.DocFonts.use(it.fonts); DocHistory(it) } }
    LaunchedEffect(history) {
        val m = model ?: return@LaunchedEffect; val h = history ?: return@LaunchedEffect
        @OptIn(kotlinx.coroutines.FlowPreview::class)
        snapshotFlow { edits to m.looks }.debounce(600).collect { h.record() }
    }
    // The word count, counted off the main thread a moment after typing stops (a long document has millions of words).
    var words by remember(model) { mutableIntStateOf(-1) }
    LaunchedEffect(model) {
        val m = model ?: return@LaunchedEffect
        snapshotFlow { edits }.collectLatest { if (words >= 0) kotlinx.coroutines.delay(500); words = withContext(Dispatchers.Default) { m.wordCount } }
    }
    /** After undo / redo the paragraphs are new objects: put the cursor back in the paragraph that had it, so typing and keys go on. */
    fun afterHistory() {
        val m = model ?: return
        changed(); focused = focused.coerceIn(0, m.paras.size - 1)
        m.paras.getOrNull(focused)?.takeIf { !it.isBlock }?.let { focusPara = it }
    }
    fun undoStep() { if (history?.undo() == true) afterHistory() }
    fun redoStep() { if (history?.redo() == true) afterHistory() }
    fun printDoc() {
        val m = model ?: return
        toast(ctx.getString(R.string.print_preparing))
        scope.launch {
            quietly { refreshToc(m) }
            val f = withContext(Dispatchers.IO) { runCatching { Printing.render(ctx, title) { Docx.exportPdf(m, it) } }.getOrNull() }
            if (f != null) Printing.pdf(ctx, f, title) else toast(ctx.getString(R.string.cant_print))
        }
    }
    /** Inserts a block after the focused paragraph and keeps an empty paragraph after it so typing can continue. */
    fun insertBlock(block: Para) {
        val m = model ?: return
        val at = (focused + 1).coerceIn(0, m.paras.size)
        m.paras.add(at, block)
        if (at + 1 >= m.paras.size || m.paras[at + 1].isBlock) m.paras.add(at + 1, Para())
        focused = at; changed()
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val img = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)!!.use { ImageBlock.from(it.readBytes()) } }.getOrNull() }
            if (img == null) toast(ctx.getString(R.string.cant_read_image)) else insertBlock(Para().also { it.image = img; it.align = 1 })
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX)) { dst ->
        val m = model; if (dst != null && m != null) { quietly { refreshToc(m) }; scope.exportFile(ctx, dst, ctx.getString(R.string.saved), ::toast) { Docx.write(m, it) } }
    }
    val exportPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        val m = model; if (dst != null && m != null) { quietly { refreshToc(m) }; scope.exportFile(ctx, dst, ctx.getString(R.string.pdf_exported), ::toast) { Docx.exportPdf(m, it) } }
    }
    // Save a copy as any format Word and Writer offer: the format picked decides the file type and how it is written.
    var copyFormat by remember { mutableStateOf<CopyFormat?>(null) }
    var showSaveAs by remember { mutableStateOf(false) }
    val saveCopy = rememberLauncherForActivityResult(CreateTypedDocument) { dst ->
        val m = model; val f = copyFormat
        if (dst != null && m != null && f != null) { quietly { refreshToc(m) }; val name = title.substringBeforeLast('.')
            scope.exportFile(ctx, dst, ctx.getString(R.string.saved), ::toast) { f.write(m, name, it) }
        }
    }

    // Compare with an earlier version: the picked file is the original, this document the revision. The Rust core marks the
    // differences as tracked changes; the result is saved as a new .docx and opened, so the file here stays as it is.
    var comparison by remember { mutableStateOf<RustDoc.Comparison?>(null) }
    val saveComparison = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DOCX)) { dst ->
        val c = comparison; comparison = null
        if (dst != null && c != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(dst)!!.use { Docx.write(c.doc, it) } }.isSuccess }
            if (!ok) toast(ctx.getString(R.string.couldnt_save_reason, "docx"))
            else { toast(ctx.getString(R.string.compare_result, c.insertions, c.deletions, c.changedParagraphs)); onOpenSaved(dst) }
        }
    }
    val pickOriginal = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        val m = model
        if (u != null && m != null) scope.launch {
            val c = withContext(Dispatchers.IO) { runCatching {
                val original = Formats.readDoc(ctx, u, ctx.queryMeta(u).name)
                RustDoc.compare(original, m, m.revAuthor.ifBlank { "Author" })
            }.getOrNull() }
            if (c == null) toast(ctx.getString(R.string.cant_open_document_msg))
            else if (c.insertions == 0 && c.deletions == 0) toast(ctx.getString(R.string.compare_same))
            else { comparison = c; saveComparison.launch(ctx.getString(R.string.compare_file_name, title.substringBeforeLast('.'))) }
        }
    }

    // A save over the file that would drop content (pivot tables, macros ...) asks first; after "Save anyway" it does not ask again.
    var lossWarning by remember { mutableStateOf<List<documents.core.SaveLoss>?>(null) }
    var lossAccepted by remember(uri) { mutableStateOf(false) }
    var lossAfter by remember { mutableStateOf<() -> Unit>({}) }
    fun save(after: () -> Unit = {}) {
        val m = model ?: return
        val t = docUri
        if (t == null) { nameAfter = after; showName = true; return }   // the step after Save (leave) waits for the name
        quietly { refreshToc(m) }   // the contents follow the headings and pages as they are now
        scope.launch {
            val mac = macros.toSave(false); val name = ctx.queryMeta(t).name
            // This kind of file holds no macros: they go with the text into a new one.
            if (mac != null && !documents.core.canHoldMacros(name, mac)) { suggested = name.substringBeforeLast('.'); nameAfter = after; showName = true; return@launch }
            val r = withContext(Dispatchers.IO) { ctx.writeBackChecked(t, allowLoss = lossAccepted, macros = mac) { writeDoc(m, name, it) } }
            if (r is WriteBack.NoMacros) { toast(macros.why(r.why)); return@launch }
            if (r is WriteBack.WouldLose) { lossAfter = after; lossWarning = r.losses; return@launch }
            val ok = r == WriteBack.Saved
            val ext = ctx.queryMeta(t).name.substringAfterLast('.', "").lowercase()
            val note = when {
                ext in setOf("txt", "text") && m.paras.any { it.image != null } -> ctx.getString(R.string.saved_no_pictures)
                ext in setOf("txt", "text") && m.paras.any { it.table != null } -> ctx.getString(R.string.saved_tables_text)
                else -> ctx.getString(R.string.saved)
            }
            if (ok) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); dirty = false; macros.changed = false; Drafts.clear(ctx, draftKey); toast(note); after() } else { toast(ctx.getString(R.string.read_only_choose_copy)); export.launch(title.substringBeforeLast('.') + ".docx") }
        }
    }
    fun attemptBack() { if (dirty) showDiscard = true else onBack() }
    BackHandler(enabled = dirty) { showDiscard = true }
    BackHandler(enabled = typing > 0) { focusManager.clearFocus(); typing = 0 }   // first Back stops typing, the next one leaves

    /** A macro works on a copy of the document; what it did is one step for undo. */
    fun macro(start: documents.core.MacroStart) = macros.start(start, scope, { run, project, policy, s ->
        val m = model; val h = history
        if (m == null || h == null) return@start MacroEnd(null, false)
        focusManager.clearFocus(); typing = 0
        val before = RustDoc.data(m)
        val end = withContext(Dispatchers.IO) { run.onDoc(project, policy, s, title, before) }
        end.doc?.let { d -> val new = withContext(Dispatchers.Default) { RustDoc.model(d) }; h.replace(new); afterHistory() }
        MacroEnd(end.failure, end.save)
    }, ::toast) { save() }

    /** The dates, pages, references, numbers of figures and calculations of now; one step for undo. */
    fun newFields() {
        val m = model ?: return; val h = history ?: return
        focusManager.clearFocus(); typing = 0
        scope.launch {
            val end = withContext(Dispatchers.Default) { updateFields(m, title) }
            end.doc?.let { d -> val new = withContext(Dispatchers.Default) { RustDoc.model(d) }; h.replace(new); afterHistory() }
            val n = end.changed.toInt()
            toast(when { !end.found -> ctx.getString(R.string.fields_none); n == 0 -> ctx.getString(R.string.fields_same); else -> ctx.resources.getQuantityString(R.plurals.fields_new, n, n) })
        }
    }

    val cur = model?.paras?.getOrNull(focused)
    HandoffEffect(docUri, Kind.DOC, focused)
    val listState = rememberLazyListState()
    val zoom = remember(uri) { ViewZoom(0.5f, 3f) }
    KeepScreenOn()
    // The format panel covers the lower part of the screen: bring the paragraph being formatted up to the top.
    val readingAt = reader?.at ?: -1
    LaunchedEffect(readingAt) { if (readingAt >= 0) { focused = readingAt; quietly { listState.animateScrollToItem(itemOf(readingAt)) } } }
    LaunchedEffect(showFormat) { if (showFormat && model != null) quietly { listState.animateScrollToItem(itemOf(focused)) } }
    // On a phone the format panel takes the keyboard's place (as in Google Docs): keyboard, toolbar and panel together covered the
    // whole page. Tapping the text brings the keyboard back and closes the panel.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    LaunchedEffect(showFormat) { if (showFormat && win.compact) keyboard?.hide() }
    LaunchedEffect(imeOpen) { if (imeOpen && showFormat && win.compact) showFormat = false }
    LaunchedEffect(model) { if (model != null) Handoff.takePending()?.let { quietly { listState.scrollToItem(it.first) } } }
    fun fmt(attr: Int) { cur?.let { it.toggle(attr, model?.looks?.of(it)); changed() } }

    // The screen itself takes keyboard focus, so Ctrl+S / Ctrl+P / zoom keys work before any paragraph is tapped.
    val aboveToolbar = keepClearOf(80.dp)   // the text cursor stays above the floating toolbar, not only above the keyboard
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(model != null) { quietly { rootFocus.requestFocus() } }
    androidx.compose.runtime.CompositionLocalProvider(LocalMacroPress provides { p -> macros.press(p, ::toast)?.let(::macro) }) { Scaffold(
        modifier = Modifier.focusRequester(rootFocus).focusTarget().onPreviewKeyEvent { e ->
            if (zoomKey(e, zoom)) true
            else if (e.type == KeyEventType.KeyDown && e.isCtrlPressed) when (e.key) {
                Key.S -> { save(); true }; Key.B -> { fmt(0); true }
                Key.I -> { fmt(1); true }; Key.U -> { fmt(2); true }
                Key.K -> { if (cur?.isBlock == false) showLink = true; true }
                Key.F, Key.H -> { showFind = true; true }
                Key.P -> { printDoc(); true }
                // Undo / redo of the whole document (a text field's own undo only knows its paragraph).
                Key.Z -> { if (e.isShiftPressed) redoStep() else undoStep(); true }
                Key.Y -> { redoStep(); true }
                else -> false
            } else false
        },
        snackbarHost = { SnackbarHost(snack) },
        topBar = { Column {
            TopAppBar(
                navigationIcon = { ExIconButton(onClick = { attemptBack() }) { Icon(if (closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon) R.string.close else R.string.back)) } },
                title = { Column {
                    Text((if (dirty) "● " else "") + title, Modifier.unsavedTitle(title, dirty), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName())
                    // On a phone the title needs the room (it showed as "Ani…"); the count is in More > Word count there.
                    if (!win.compact) words.takeIf { model != null && it >= 0 }?.let { Text(pluralStringResource(R.plurals.words, it, it), maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                } },
                actions = {
                    if (!win.sidePanels && !win.compact) ExIconButton(onClick = { showOutline = true }, enabled = model != null) { Icon(Icons.Rounded.FormatListNumbered, stringResource(R.string.outline)) }
                    if (!win.compact || history?.canUndo == true) ExIconButton(onClick = { undoStep() }, enabled = history?.canUndo == true) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                    if (!win.compact || history?.canRedo == true) ExIconButton(onClick = { redoStep() }, enabled = history?.canRedo == true) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.redo)) }
                    ExIconButton(onClick = { showFind = true }) { Icon(Icons.Rounded.FindReplace, stringResource(R.string.find_and_replace)) }
                    model?.let { mm -> if (mm.comments.isNotEmpty() || !win.compact) ExIconButton(onClick = { showComments = true }) {
                        BadgedBox(badge = { if (mm.comments.isNotEmpty()) Badge { Text("${mm.comments.size}") } }) { Icon(Icons.AutoMirrored.Rounded.Comment, stringResource(R.string.comments)) }
                    } }
                    SaveAction(dirty || docUri == null, model != null) { save() }
                    Box {
                        ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(menu, { menu = false }) {
                            MenuHeader(stringResource(R.string.menu_view))
                            DropdownMenuItem(text = { Text(stringResource(R.string.reading_mode, stringResource(
                                listOf(R.string.reading_paper, R.string.reading_sepia, R.string.reading_dark)[readingMode]))) },
                                leadingIcon = { Icon(Icons.Rounded.DarkMode, null) },
                                onClick = { menu = false; readingMode = (readingMode + 1) % 3 })
                            DropdownMenuItem(text = { Text(stringResource(R.string.page_thumbnails)) }, leadingIcon = { Icon(Icons.Rounded.GridView, null) }, onClick = { menu = false; showThumbs = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.pages_side_by_side)) }, leadingIcon = { Icon(Icons.Rounded.AutoStories, null) }, enabled = model != null, onClick = { menu = false; showSpread = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.bookmarks_list)) }, leadingIcon = { Icon(Icons.Rounded.Bookmark, null) }, onClick = { menu = false; showBookmarks = true })
                            // On a phone the Outline button is in this menu, so the file name has room in the bar.
                            if (win.compact) DropdownMenuItem(text = { Text(stringResource(R.string.outline)) }, leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, null) }, enabled = model != null, onClick = { menu = false; showOutline = true })
                            DropdownMenuItem(modifier = Modifier.toggleState(rulerOn), text = { Text(stringResource(R.string.ruler)) }, leadingIcon = { Icon(Icons.Rounded.Straighten, null) },
                                trailingIcon = { if (rulerOn) Icon(Icons.Rounded.Check, stringResource(R.string.on)) }, onClick = { menu = false; rulerOn = !rulerOn })
                            DropdownMenuItem(modifier = Modifier.toggleState(gridOn), text = { Text(stringResource(R.string.gridlines)) }, leadingIcon = { Icon(Icons.Rounded.GridOn, null) },
                                trailingIcon = { if (gridOn) Icon(Icons.Rounded.Check, stringResource(R.string.on)) }, onClick = { menu = false; gridOn = !gridOn })
                            if (!pageless) DropdownMenuItem(modifier = Modifier.toggleState(webLayout), text = { Text(stringResource(R.string.web_layout)) }, leadingIcon = { Icon(Icons.Rounded.Web, null) },
                                trailingIcon = { if (webLayout) Icon(Icons.Rounded.Check, stringResource(R.string.on)) }, onClick = { menu = false; webLayout = !webLayout })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.menu_review))
                            // On a phone the Comments button shows only once there is a comment, so the first one is added from here.
                            if (win.compact && model?.comments?.isEmpty() == true)
                                DropdownMenuItem(text = { Text(stringResource(R.string.add_comment)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Comment, null) }, onClick = { menu = false; showComments = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.word_count)) }, leadingIcon = { Icon(Icons.Rounded.Numbers, null) }, onClick = { menu = false; showWordCount = true })
                            model?.let { mm ->
                                DropdownMenuItem(modifier = Modifier.toggleState(mm.trackChanges), text = { Text(stringResource(R.string.track_changes)) }, leadingIcon = { Icon(Icons.Rounded.RateReview, null) },
                                    trailingIcon = { if (mm.trackChanges) Icon(Icons.Rounded.Check, stringResource(R.string.on)) },
                                    onClick = { menu = false; mm.trackChanges = !mm.trackChanges; toast(ctx.getString(if (mm.trackChanges) R.string.tracking_on else R.string.tracking_off)) })
                                if (mm.hasRevisions) {
                                    val here = cur?.takeIf { p -> p.runs.any { it.rev != 0 } }
                                    if (here != null) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.accept_change_here)) }, leadingIcon = { Icon(Icons.Rounded.Done, null) }, onClick = { menu = false; mm.resolveChanges(true, here); changed() })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.reject_change_here)) }, leadingIcon = { Icon(Icons.Rounded.Close, null) }, onClick = { menu = false; mm.resolveChanges(false, here); changed() })
                                    }
                                    DropdownMenuItem(text = { Text(stringResource(R.string.accept_all_changes)) }, leadingIcon = { Icon(Icons.Rounded.DoneAll, null) }, onClick = { menu = false; mm.resolveChanges(true); changed(); toast(ctx.getString(R.string.changes_accepted)) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.reject_all_changes)) }, leadingIcon = { Icon(Icons.Rounded.RemoveDone, null) }, onClick = { menu = false; mm.resolveChanges(false); changed(); toast(ctx.getString(R.string.changes_rejected)) })
                                }
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.compare_documents)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, null) },
                                enabled = model != null, onClick = { menu = false; pickOriginal.launch(arrayOf("*/*")) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.spelling)) }, leadingIcon = { Icon(Icons.Rounded.Spellcheck, null) }, onClick = { menu = false; showSpelling = true })
                            // "Spelling" (above) opens the checker; this one only turns the red underlines on or off. Both were named "spelling".
                            DropdownMenuItem(modifier = Modifier.toggleState(spellOn), text = { Text(stringResource(R.string.mark_spelling_mistakes)) }, leadingIcon = { Icon(Icons.Rounded.FormatUnderlined, null) },
                                trailingIcon = { BoxSwitch(spellOn, null) }, onClick = { menu = false; spellOn = !spellOn })
                            DropdownMenuItem(text = { Text(stringResource(R.string.grammar)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FactCheck, null) }, onClick = { menu = false; showGrammar = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.thesaurus)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null) }, enabled = cur?.isBlock == false, onClick = { menu = false; showThesaurus = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.look_up)) }, leadingIcon = { Icon(Icons.Rounded.Translate, null) }, enabled = cur?.isBlock == false, onClick = {
                                menu = false
                                val p = cur
                                if (p != null && !p.isBlock) {
                                    val range = TextCase.wordAt(p.text, minOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length))
                                    val word = if (range.isEmpty()) "" else p.text.substring(range)
                                    if (word.isBlank()) toast(ctx.getString(R.string.look_up_no_word)) else if (!ctx.lookUp(word)) toast(ctx.getString(R.string.look_up_none))
                                }
                            })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.menu_page))
                            DropdownMenuItem(text = { Text(stringResource(R.string.header_footer)) }, leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) }, onClick = { menu = false; showHF = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.page_setup)) }, leadingIcon = { Icon(Icons.Rounded.CropPortrait, null) }, onClick = { menu = false; showPageSetup = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.watermark)) }, leadingIcon = { Icon(Icons.Rounded.WaterDrop, null) }, onClick = { menu = false; showWatermark = true })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.tools))
                            DropdownMenuItem(text = { Text(stringResource(R.string.read_aloud)) }, leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, null) }, onClick = {
                                menu = false
                                val m = model
                                if (m != null) (reader ?: ReadAloud(ctx).also { reader = it }).start(m.paras.mapIndexed { i, p -> i to (p.table?.cells?.joinToString(". ") { it.joinToString(", ") } ?: p.text) }, focused) { reader?.shutdown(); reader = null }
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.mail_merge)) }, leadingIcon = { Icon(Icons.Rounded.Contacts, null) }, onClick = { menu = false; showMerge = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.update_fields)) }, leadingIcon = { Icon(Icons.Rounded.Autorenew, null) }, enabled = model != null, onClick = { menu = false; newFields() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.macros_dots)) }, leadingIcon = { Icon(Icons.Rounded.Code, null) }, enabled = model != null, onClick = { menu = false; macros.open = true })
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            MenuHeader(stringResource(R.string.menu_file))
                            DropdownMenuItem(text = { Text(stringResource(R.string.print)) }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = { menu = false; printDoc() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_as_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; exportPdf.launch(title.substringBeforeLast('.') + ".pdf") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_a_copy_as)) }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { menu = false; showSaveAs = true })
                            docUri?.let { u -> DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(u) }) }
                        }
                    }
                })
            val fm = model
            if (showFind && fm != null) FindBar(fm, onJump = { pi, a, b ->
                val p = fm.paras.getOrNull(pi) ?: return@FindBar
                focused = pi; scope.launch { quietly { listState.animateScrollToItem(itemOf(pi)) }; p.jump = TextRange(a, b) }
            }, onChanged = { changed() }, onClose = { showFind = false }, edits = edits)
            reader?.let { r -> ReadAloudBar(r, onClose = { r.shutdown(); reader = null }) }
            MacroNote(macros)
        } },
    ) { pad ->
        // The desk behind the pages (shows at the sides on wide windows and between pages everywhere).
        Box(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.TopCenter) {
            val m = model
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_open_document), error!!, Modifier.align(Alignment.Center),
                    action = uri?.let { u -> { ExTextButton(onClick = { quietly { ctx.openElsewhere(u) } }) { Text(stringResource(R.string.open_in_another_app)) } } })
                m == null -> LoadingWithText(stringResource(R.string.opening_ellipsis), Modifier.align(Alignment.Center))
                else -> {
                    if (win.sidePanels) Surface(Modifier.align(Alignment.CenterStart).width(248.dp).fillMaxHeight().padding(12.dp), shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { OutlineList(m) { idx -> scope.launch { listState.animateScrollToItem(itemOf(idx)) } } }
                    // The document as it looks on a computer (Word, LibreOffice): white pages at the document's own page size, margins,
                    // fonts, sizes, colours and spacing, all to one scale, with a gap where a new page starts. The page opens with its whole
                    // width in the window (never larger than about its printed size on wide windows), so the lines break where they break
                    // on paper. Pinch, Ctrl + wheel or Ctrl +/- zoom from there; zoomed in past the window, the page scrolls sideways.
                    BoxWithConstraints(Modifier.fillMaxSize().padding(start = if (win.sidePanels) 260.dp else 0.dp).clipToBounds().zoomGestures(zoom, deferred = true), contentAlignment = Alignment.TopCenter) {
                        val gutter = if (win.compact) 10.dp else 24.dp
                        // A pageless file gets a "screen page": as wide as the window at 1.25 dp per point (11 pt text is about 14 dp),
                        // never wider than A4, with small margins.
                        // One long page (no page gaps to work out while typing in a 100,000-line text file). Web layout uses it for any document.
                        val screenPage = pageless || webLayout
                        // The file's page setup can be hostile (RTF writes it raw): sane() bounds size and margins.
                        val page = if (!screenPage) m.looks.page.sane() else m.looks.page.copy(wPt = ((maxWidth - gutter * 2).value / 1.25f).coerceIn(200f, 595.3f),
                            hPt = 50_000f, left = 16f, right = 16f, top = 24f, bottom = 24f, cols = 1)
                        val looks = `in`.visheshraghuvanshi.voffice.office.DocLooks(m.looks.byStyle, m.looks.byId, page, m.looks.bullets)
                        val fit = ((maxWidth - gutter * 2) / page.wPt.dp).let { if (it.isFinite()) it.coerceIn(0.05f, 1.6f) else 1f }   // dp per point for the real page width
                        val scale = fit * zoom.value
                        val paperW = (page.wPt * scale).dp
                        val render = DocRender(looks, scale, (page.left * scale).dp.coerceAtLeast(0.dp), (page.right * scale).dp.coerceAtLeast(0.dp),
                            (page.top * scale).dp.coerceAtLeast(0.dp), (page.bottom * scale).dp.coerceAtLeast(0.dp), mode = readingMode, kept = m.kept)
                        val sheets = rememberDocSheets(m, { edits }, pages = !screenPage)
                        sheets.open = if (touched) m.paras.getOrNull(focused)?.piece?.of ?: -1 else -1
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        fun pt(px: Int) = px / density.density / scale
                        val head = m.headerOn(1); val headArt = if (m.firstPage) `in`.visheshraghuvanshi.voffice.office.HfArt() else m.headerArt
                        val hasHead = head.isNotBlank() || headArt.pic != null || headArt.rule.isNotEmpty()
                        val hasFoot = m.footer.isNotBlank() || m.footerArt.pic != null || m.footerArt.rule.isNotEmpty()
                        fun partHeight(part: SheetPart, on: Boolean) = if (on) sheets.height(part) else 0f
                        // The header and the footer lie in the margins of the page, as in print, so they do not make the sheet longer.
                        fun marginOver() = (page.top - partHeight(SheetPart.HEADER, hasHead)).coerceAtLeast(if (hasHead) 6f else 0f)
                        fun marginUnder() = (page.bottom - partHeight(SheetPart.FOOTER, hasFoot)).coerceAtLeast(if (hasFoot) 6f else 0f)
                        /** The paper under the text of the sheet that starts at paragraph [from] and ends at [to], margin included. */
                        fun restOf(from: Int, to: Int, last: Boolean): Float {
                            val over = if (from == sheets.plan.first) partHeight(SheetPart.HEADER, hasHead) + marginOver() else page.top
                            val under = if (last) marginUnder() + partHeight(SheetPart.FOOTER, hasFoot) else page.bottom
                            val notes = if (last) partHeight(SheetPart.NOTES, m.footnotes.isNotEmpty()) + partHeight(SheetPart.ENDNOTES, m.endnotes.isNotEmpty()) else 0f
                            val rest = if (screenPage) 0f else sheets.rest(from, to, page.hPt - over - under - notes)
                            return rest + if (last) marginUnder() else page.bottom
                        }
                        val hScroll = androidx.compose.foundation.rememberScrollState()
                        // A pinch scales the pages as drawn (around the top middle, where the page stays) and lays them out once at the end.
                        Box(Modifier.fillMaxSize().liveZoom(zoom, androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)).horizontalScroll(hScroll), contentAlignment = Alignment.TopCenter) {
                        // The page keeps the document's own direction: an English document stays left to right when the phone is set to Arabic or
                        // Hebrew (each paragraph still takes its direction from its own text).
                        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr, LocalDocRender provides render,
                            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides pageSelection(render.mode), LocalSpeller provides speller.takeIf { spellOn && it.available }, LocalSpellRound provides spellRound, androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides aboveToolbar) {
                        LazyColumn(state = listState, modifier = Modifier.padding(horizontal = gutter).width(paperW), contentPadding = PaddingValues(top = gutter, bottom = if (showFormat) 460.dp else 140.dp)) {
                            // Header, as on every printed page (tap to edit)
                            if (m.trackedChanges > 0 && !changesSeen) item(key = "changes") {
                                Surface(Modifier.fillMaxWidth().padding(bottom = 8.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Column {
                                    Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Info, null, Modifier.size(20.dp))
                                        Text(pluralStringResource(R.plurals.tracked_changes_notice, m.trackedChanges, m.trackedChanges), Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodySmall)
                                        ExIconButton(onClick = { changesSeen = true }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                                    }
                                    Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExTextButton(onClick = { changesSeen = true; m.resolveChanges(true); changed(); toast(ctx.getString(R.string.changes_accepted)) }) { Text(stringResource(R.string.accept_all)) }
                                        ExTextButton(onClick = {
                                            if (m.hasRevisions) { changesSeen = true; m.resolveChanges(false); changed(); toast(ctx.getString(R.string.changes_rejected)); return@ExTextButton }
                                            // Without revision marks the file is read again, which drops the edits made since it was opened: ask first then.
                                            if (dirty) askRejectReload = true else { changesSeen = true; rejectByReload() }
                                        }) { Text(stringResource(R.string.reject_all)) }
                                    }
                                    }
                                }
                            }
                            if (hasHead) item(key = "header") { SheetPartBox(sheets, SheetPart.HEADER, ::pt) { HeaderFooterStrip(head, headArt, header = true, ink = sheets.arts?.from(sheets.plan.first, 0f)) { showHF = true } } }
                            val labels = DocLists.labels(m.paras, m.looks, m.kept)
                            val openPiece = { q: Para -> focused = m.paras.indexOfFirst { it === q }.coerceAtLeast(0); touched = true }
                            val plan = sheets.plan
                            val lineNos = if (page.lineNumbers) { var n = 0; m.paras.map { p -> if (p.newPage) n = 0; ++n } } else null
                            itemsIndexed(m.paras, key = { _, p -> p.id }) { i, p ->
                              // Hidden text stays in the document, and takes no place on the page.
                              if (!p.vanishes) Box {
                              // The object of the file shows in place of its pictures and texts until a tap opens them.
                              val hidden = sheets.hides(p); val drawn = sheets.drawings(p)
                              val bare = hidden && (screenPage && drawn.isEmpty() || !screenPage && drawn.none { it.place == null })
                              val place = p.place(m.kept)
                              PaperRow(newSheet = if (screenPage) p.newPage && i > 0 else plan.starts.getOrElse(i) { -1 } >= 0,
                                restBefore = { ((if (screenPage) page.bottom else restOf(plan.starts[i], i - 1, last = false)) * scale).dp },
                                top = if (i == plan.first) (marginOver() * scale).dp else 0.dp, onHeight = { sheets.measured(p, pt(it)) },
                                spaceTop = if (bare) 0.dp else spacing(m, i, top = true), spaceBottom = if (bare) 0.dp else spacing(m, i, top = false), indent = place?.let { if (it.rtl == true) it.right else it.start } ?: p.indent,
                                indentEnd = place?.let { if (it.rtl == true) it.start else it.right } ?: 0f, frame = if (bare) null else paraFrame(m, i),
                                onOpen = openPiece,
                                lineNo = lineNos?.getOrNull(i), ink = sheets.arts?.at(i),
                                inkTop = if (i == plan.first) sheets.arts?.at(i, -marginOver()) else if (plan.starts.getOrElse(i) { -1 } >= 0) sheets.arts?.from(i, 0f) else null,
                                inkRest = if (plan.starts.getOrElse(i) { -1 } >= 0) sheets.arts?.at(i - 1, sheets.heightOf(i - 1)) else null) {
                                if (hidden) {
                                    val open = { focused = i; touched = true }
                                    if (!screenPage) SheetArtWords(p, drawn, open)
                                    if (!bare) DrawingsView(drawn, screenPage, p.indent, onSelect = open)
                                    return@PaperRow
                                }
                                if (p.drawings.isNotEmpty()) {
                                    if (!screenPage) SheetArtWords(p, drawn)
                                    if (p.drawnAlone && p.text.isEmpty()) {
                                        DrawingsView(drawn, screenPage, p.indent, touched && focused == i, { focused = i; touched = true }, { m.paras.removeAt(i); if (m.paras.isEmpty()) m.paras.add(Para()); changed() })
                                        return@PaperRow
                                    }
                                }
                                if (p.image != null) { ImageBlockView(p, touched && focused == i, { focused = i; touched = true }, { changed() }, { m.paras.removeAt(i); if (m.paras.isEmpty()) m.paras.add(Para()); changed() }); return@PaperRow }
                                if (p.table != null) { TableBlockView(p, touched && focused == i, { focused = i; touched = true }, { changed() }, { m.paras.removeAt(i); if (m.paras.isEmpty()) m.paras.add(Para()); changed() }); return@PaperRow }
                                if (p.textBox != null) { TextBoxBlockView(p, touched && focused == i, { focused = i; touched = true }, { changed() }, { m.paras.removeAt(i); if (m.paras.isEmpty()) m.paras.add(Para()); changed() }); return@PaperRow }
                                                                val field = @Composable {
                                ParaField(p, labels.getOrElse(i) { "" }, requestFocus = focusPara === p, onFocused = { focused = i; touched = true }, hint = m.paras.size == 1 || (touched && focused == i), onTyping = { on -> typing = (typing + if (on) 1 else -1).coerceAtLeast(0) }, onFocusHandled = { focusPara = null }, onEdited = { changed() },
                                    onSplit = { after ->
                                        if (p.style in listOf(PStyle.BULLET, PStyle.NUMBER) && p.text.isEmpty() && after.isEmpty()) { if (p.level > 0) p.level-- else p.style = PStyle.BODY }
                                        else { val np = Para(if (p.style in listOf(PStyle.BULLET, PStyle.NUMBER)) p.style else PStyle.BODY, after).also { it.copyFmtFrom(p); if (it.style == p.style) { it.styleId = p.styleId; it.level = p.level; it.indent = p.indent; it.firstLine = p.firstLine; it.before = p.before; it.after = p.after; it.line = p.line; it.kept = p.kept } }
                                            m.paras.add(i + 1, np); focusPara = np }
                                        changed()
                                    },
                                    onBackspaceAtStart = {
                                        if (DocLists.isList(p) && p.level > 0) { p.level--; changed() }
                                        else if (p.style != PStyle.BODY) { p.style = PStyle.BODY; changed() }
                                        else if (i > 0 && !m.paras[i - 1].isBlock && p.drawings.isNotEmpty()) {
                                            // The drawings belong to this paragraph, so it stays; an empty one before it goes.
                                            val prev = m.paras[i - 1]
                                            if (prev.text.isEmpty() && prev.drawings.isEmpty()) { m.paras.removeAt(i - 1); changed() } else focusPara = prev
                                        }
                                        else if (i > 0 && !m.paras[i - 1].isBlock) { val prev = m.paras[i - 1]; prev.runs = Runs.norm(prev.runs + p.runs); m.paras.removeAt(i); focusPara = prev; changed() }
                                    }, track = m.trackChanges, onComment = if (p.isBlock) null else ({ focused = i; showComments = true }))
                                }
                                if (p.drawings.any { screenPage || it.place == null }) Column { DrawingsView(drawn, screenPage, p.indent); Spacer(Modifier.height(6.dp)); field() } else field()
                              }
                              // A comment marker in the right margin of a commented paragraph.
                              val cs = m.comments.count { it.para === p }
                              if (cs > 0) ExIconButton(onClick = { showComments = true }, modifier = Modifier.align(Alignment.TopEnd)) {   // full touch size (36dp was small)
                                  Icon(Icons.AutoMirrored.Rounded.Comment, stringResource(R.string.comments), Modifier.size(18.dp), tint = Color(0xFFB8860B))
                              }
                              }
                            }
                            if (m.footnotes.isNotEmpty()) item(key = "notes") { SheetPartBox(sheets, SheetPart.NOTES, ::pt) { FootnotesBlock(m) { changed() } } }
                            if (m.endnotes.isNotEmpty()) item(key = "endnotes") { SheetPartBox(sheets, SheetPart.ENDNOTES, ::pt) { EndnotesBlock(m) { changed() } } }
                            item(key = "sheet-end") {
                                SheetEnd({ (restOf(plan.lastSheet, plan.last, last = true) * scale).dp }, ink = sheets.arts?.at(plan.last, sheets.heightOf(plan.last)), onOpen = openPiece) { m.paras.getOrNull(plan.last)?.takeIf { !it.isBlock }?.let { focusPara = it } }
                            }
                            if (hasFoot) item(key = "footer") { SheetPartBox(sheets, SheetPart.FOOTER, ::pt) { HeaderFooterStrip(m.footer, m.footerArt, header = false, ink = sheets.arts?.from(sheets.plan.last, page.hPt - sheets.height(SheetPart.FOOTER))) { showHF = true } } }
                        }
                        }
                        if (gridOn) DocGridlines(scale, Modifier.padding(horizontal = gutter).width(paperW).fillMaxHeight())
                        if (rulerOn) DocRuler(page.wPt, page.left, page.right, scale, Modifier.padding(horizontal = gutter).width(paperW).align(Alignment.TopCenter))
                        // The watermark, faint and diagonal over the page as it prints (it takes no touches).
                        if (m.watermark.isNotBlank()) {
                            // Only over the paper: down to the document's end when that is on screen.
                            val paperEnd by remember { derivedStateOf { listState.layoutInfo.let { li -> li.visibleItemsInfo.lastOrNull()?.takeIf { it.index == li.totalItemsCount - 1 }?.let { it.offset + it.size } } } }
                            WatermarkOverlay(m.watermark, Modifier.padding(horizontal = gutter).width(paperW).then(paperEnd?.let { e -> Modifier.height(with(density) { e.toDp() }) } ?: Modifier.fillMaxHeight()))
                        }
                        }
                        ZoomBar(zoom, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                    }
                    // Formatting toolbar (expressive floating toolbar): only while typing, or in a new empty document.
                    androidx.compose.animation.AnimatedVisibility(typing > 0 || uri == null, Modifier.align(Alignment.BottomCenter),
                        enter = androidx.compose.animation.slideInVertically(Motion.enter()) { it } + androidx.compose.animation.fadeIn(Motion.enter()),
                        exit = androidx.compose.animation.slideOutVertically(Motion.exit()) { it } + androidx.compose.animation.fadeOut(Motion.exit())) {
                    Column(Modifier.padding(bottom = 16.dp).imePadding().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val fp = cur
                    androidx.compose.animation.AnimatedVisibility(showFormat && fp != null && !fp.isBlock,
                        enter = androidx.compose.animation.expandVertically(Motion.enter(), expandFrom = Alignment.Bottom) + androidx.compose.animation.fadeIn(Motion.enter()),
                        exit = androidx.compose.animation.shrinkVertically(Motion.exit(), shrinkTowards = Alignment.Bottom) + androidx.compose.animation.fadeOut(Motion.exit())) {
                        // At most 45 % of the window, and it scrolls, so a phone held sideways shows the page and the whole panel.
                        if (fp != null) FormatPanel(fp, (model?.looks ?: DocLooks.Default).of(fp), onChange = { changed() }, onLink = { showLink = true },
                            modifier = Modifier.heightIn(max = (win.heightDp * 0.45f).dp).verticalScroll(androidx.compose.foundation.rememberScrollState()))
                    }
                    HorizontalFloatingToolbar(expanded = true, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
                        leadingContent = {
                            Box {
                                ExTextButton(onClick = { styleMenu = true }) {
                                    Text(cur?.styleId?.takeIf { it.startsWith(DocModel.CUSTOM_PREFIX) }?.removePrefix(DocModel.CUSTOM_PREFIX)
                                        ?: cur?.style?.localLabel() ?: stringResource(R.string.style_body))
                                    Icon(Icons.Rounded.ArrowDropDown, null) }
                                DropdownMenu(styleMenu, { styleMenu = false }) {
                                    PStyle.menuOrder.forEach { s -> DropdownMenuItem(text = { Text(s.localLabel()) },
                                        trailingIcon = { if (cur?.style == s && cur.styleId == null) Icon(Icons.Rounded.Check, null) },
                                        onClick = { styleMenu = false; cur?.style = s; cur?.styleId = null; changed() }) }
                                    val mm = model
                                    if (mm != null) {
                                        HorizontalDivider()
                                        Text(stringResource(R.string.custom_styles), style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                                        mm.customStyles().forEach { name ->
                                            DropdownMenuItem(text = { Text(name) },
                                                trailingIcon = { ExIconButton(onClick = { mm.deleteCustomStyle(name); changed() }) {
                                                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete_style, name), Modifier.size(18.dp)) } },
                                                onClick = { styleMenu = false; cur?.let { mm.applyCustomStyle(it, name) }; changed() })
                                        }
                                        DropdownMenuItem(text = { Text(stringResource(R.string.create_style_from_current)) },
                                            leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                            onClick = { styleMenu = false; showCustomStyle = true })
                                    }
                                }
                            }
                        },
                        trailingContent = {
                            // The wide bar has the lists and the alignment too; on a phone they are in the format panel only, so Insert always fits.
                            if (!win.compact) {
                                fun list(s: PStyle) { cur?.let { it.style = if (it.style == s) PStyle.BODY else s; changed() } }
                                ToggleIcon(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.bulleted_list), cur?.style == PStyle.BULLET) { list(PStyle.BULLET) }
                                ToggleIcon(Icons.Rounded.FormatListNumbered, stringResource(R.string.numbered_list), cur?.style == PStyle.NUMBER) { list(PStyle.NUMBER) }
                                ExIconButton(onClick = { cur?.let { it.align = (it.align + 1) % 4; changed() } }) {
                                    Icon(when (cur?.align) { 1 -> Icons.Rounded.FormatAlignCenter; 2 -> Icons.AutoMirrored.Rounded.FormatAlignRight; 3 -> Icons.Rounded.FormatAlignJustify; else -> Icons.AutoMirrored.Rounded.FormatAlignLeft }, stringResource(R.string.alignment)) }
                            }
                            Box {
                                ExIconButton(onClick = { insertMenu = true }) { Icon(Icons.Rounded.AddCircleOutline, stringResource(R.string.insert)) }
                                DropdownMenu(insertMenu, { insertMenu = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.picture)) }, leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, null) }, onClick = { insertMenu = false; pickImage.launch(arrayOf("image/*")) })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.table)) }, leadingIcon = { Icon(Icons.Rounded.TableChart, null) }, onClick = { insertMenu = false; showTable = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.link)) }, leadingIcon = { Icon(Icons.Rounded.InsertLink, null) }, enabled = cur?.isBlock == false, onClick = { insertMenu = false; showLink = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.page_break)) }, leadingIcon = { Icon(Icons.Rounded.InsertPageBreak, null) }, onClick = {
                                        insertMenu = false
                                        val mm = model; val p = cur
                                        if (mm != null) {
                                            // The text after the cursor moves to a new paragraph that starts on a new page.
                                            val at = if (p != null && !p.isBlock) maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length) else 0
                                            val rest = if (p != null && !p.isBlock) Runs.slice(p.runs, at, p.text.length) else emptyList()
                                            if (p != null && !p.isBlock) p.runs = Runs.norm(Runs.slice(p.runs, 0, at))
                                            val np = Para(PStyle.BODY, Runs.norm(rest)).also { it.pageBreak = true }
                                            mm.paras.add((focused + 1).coerceIn(0, mm.paras.size), np); focusPara = np; changed()
                                        }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.table_of_contents)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) }, onClick = {
                                        insertMenu = false
                                        model?.let { mm -> val at = (focused + 1).coerceIn(0, mm.paras.size); mm.paras.addAll(at, tocParas(mm, ctx.getString(R.string.contents))); quietly { fillTocPages(mm, at) }; changed() }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.footnote)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Notes, null) }, onClick = {
                                        insertMenu = false
                                        val mm = model; val p = cur
                                        if (mm != null && p != null && !p.isBlock) {
                                            val at = maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
                                            val mark = mm.addFootnote()
                                            p.runs = Runs.edit(p.runs, p.text.substring(0, at) + mark + p.text.substring(at), null)
                                            changed()
                                        }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.endnote)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Notes, null) }, enabled = cur?.isBlock == false, onClick = {
                                        insertMenu = false
                                        val mm = model; val p = cur
                                        if (mm != null && p != null && !p.isBlock) {
                                            // The mark goes where the cursor is; the endnote's text is typed at the end of the document.
                                            val at = maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
                                            val mark = mm.addEndnote()
                                            p.runs = Runs.edit(p.runs, p.text.substring(0, at) + mark + p.text.substring(at), null)
                                            changed()
                                        }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.symbol)) }, leadingIcon = { Icon(Icons.Rounded.EmojiSymbols, null) }, enabled = cur?.isBlock == false, onClick = { insertMenu = false; showSymbols = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.date_and_time)) }, leadingIcon = { Icon(Icons.Rounded.Event, null) }, enabled = cur?.isBlock == false, onClick = { insertMenu = false; showDate = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.add_bookmark_here)) }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) }, onClick = { insertMenu = false; showAddBookmark = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_caption)) }, leadingIcon = { Icon(Icons.Rounded.Subtitles, null) }, onClick = { insertMenu = false; showCaption = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_cross_reference)) }, leadingIcon = { Icon(Icons.Rounded.Link, null) }, enabled = cur?.isBlock == false, onClick = { insertMenu = false; showCrossRef = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_equation)) }, leadingIcon = { Icon(Icons.Rounded.Functions, null) }, onClick = { insertMenu = false; showEquation = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_text_box)) }, leadingIcon = { Icon(Icons.Rounded.CropSquare, null) }, onClick = { insertMenu = false; showTextBox = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_section_break)) }, leadingIcon = { Icon(Icons.Rounded.HorizontalRule, null) }, onClick = {
                                        insertMenu = false
                                        val mm = model; val p = cur
                                        if (mm != null && p != null) { p.sectionBreak = true; mm.syncSections(); changed() }
                                    })
                                    DropdownMenuItem(modifier = Modifier.toggleState(cur?.dropCap == true), text = { Text(stringResource(R.string.drop_cap)) }, leadingIcon = { Icon(Icons.Rounded.TextFormat, null) },
                                        trailingIcon = { if (cur?.dropCap == true) Icon(Icons.Rounded.Check, stringResource(R.string.on)) },
                                        enabled = cur?.isBlock == false,
                                        onClick = { insertMenu = false; cur?.let { it.dropCap = !it.dropCap }; changed() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_merge_field)) }, leadingIcon = { Icon(Icons.Rounded.Contacts, null) }, onClick = { insertMenu = false; showMerge = true })
                                }
                            }
                        },
                        content = {
                            ToggleIcon(Icons.Rounded.FormatBold, stringResource(R.string.bold), cur?.isOn(0, model?.looks?.of(cur)) == true) { fmt(0) }
                            ToggleIcon(Icons.Rounded.FormatItalic, stringResource(R.string.italic), cur?.isOn(1, model?.looks?.of(cur)) == true) { fmt(1) }
                            ToggleIcon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline), cur?.isOn(2) == true) { fmt(2) }
                            ToggleIcon(Icons.Rounded.TextFormat, stringResource(R.string.text_format), showFormat) { showFormat = !showFormat }
                        })
                    }
                    }
                }
            }
        }
    } }

    if (showLink) cur?.takeIf { !it.isBlock }?.let { p -> LinkDialog(p, onDone = { showLink = false; changed() }, onDismiss = { showLink = false }) }
    if (showPageSetup) model?.let { mm -> PageSetupDialog(mm, onDone = { showPageSetup = false; changed() }, onDismiss = { showPageSetup = false }) }
    if (showWordCount) model?.let { mm -> WordCountDialog(mm) { showWordCount = false } }
    fun insertText(t: String) { cur?.takeIf { !it.isBlock }?.let { p ->
        val a = minOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length); val b = maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
        p.runs = Runs.edit(p.runs, p.text.substring(0, a) + t + p.text.substring(b), p.pending); p.pending = null
        p.jump = TextRange(a + t.length); changed() } }
    if (showSaveAs) SaveAsDialog(onPick = { f -> showSaveAs = false; copyFormat = f; saveCopy.launch(f.mime to title.substringBeforeLast('.') + "." + f.ext) }, onDismiss = { showSaveAs = false })
    if (showSymbols) SymbolDialog(onPick = { showSymbols = false; insertText(it) }, onDismiss = { showSymbols = false })
    if (showSpelling) model?.let { mm -> SpellingDialog(mm, speller, onChange = { changed(); spellRound++ }, onDismiss = { showSpelling = false; spellRound++ }) }
    if (showGrammar) model?.let { mm -> GrammarDialog(mm, grammarIgnored, onChange = { changed(); history?.record() }, onJump = { showGrammar = false; scope.launch { listState.animateScrollToItem(itemOf(it)) } }, onDismiss = { showGrammar = false }) }
    if (showThesaurus) cur?.takeIf { !it.isBlock }?.let { p ->
        val range = remember(p) { RustDoc.wordAt(p.text, p.sel.start, p.sel.end) }
        ThesaurusDialog(p.text.substring(range), onPick = { s ->
            showThesaurus = false
            model?.let { mm -> p.jump = TextRange(mm.putSynonym(p, range, s)); p.pending = null; changed() }
        }, onDismiss = { showThesaurus = false })
    }
    MacroLayer(macros, title, { changed() }, ::macro)
    if (showWatermark) model?.let { mm -> WatermarkDialog(mm.watermark, onDone = { mm.watermark = it; changed(); showWatermark = false }, onDismiss = { showWatermark = false }) }
    if (showMerge) model?.let { mm -> MailMergeDialog(mm, title.substringBeforeLast('.'), mergeData, onData = { mergeData = it }, onInsert = { insertText(it) }, onDismiss = { showMerge = false }) }
    if (showDate) DateTimeDialog(onPick = { showDate = false; insertText(it) }, onDismiss = { showDate = false })
    if (showAddBookmark) NameDialog(R.string.add_bookmark_here, R.string.bookmark_name, "",
        onDone = { name -> showAddBookmark = false; val mm = model; val p = cur
            if (mm != null && p != null) { mm.setBookmark(name, p); changed() } },
        onDismiss = { showAddBookmark = false })
    if (showBookmarks) model?.let { mm -> BookmarksDialog(mm,
        onGo = { i -> showBookmarks = false; focused = i; scope.launch { listState.animateScrollToItem(itemOf(i)) } },
        onChanged = { changed() }, onDismiss = { showBookmarks = false }) }
    if (showCaption) model?.let { mm -> CaptionDialog(
        onInsert = { kind, text -> showCaption = false; mm.addCaption(kind, text, focused); changed() },
        onDismiss = { showCaption = false }) }
    if (showCrossRef) model?.let { mm -> CrossRefDialog(mm, onPick = { name ->
        showCrossRef = false
        cur?.takeIf { !it.isBlock }?.let { p ->
            val a = minOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
            val b = maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
            val label = mm.crossRefText(name)
            p.runs = Runs.edit(p.runs, p.text.substring(0, a) + label + p.text.substring(b),
                Runs.formatAt(p.runs, a).copy(link = "#" + name))
            p.jump = TextRange(a + label.length); changed()
        }
    }, onDismiss = { showCrossRef = false }) }
    if (showEquation) EquationDialog(
        onInsert = { preview -> showEquation = false; insertBlock(Para(PStyle.BODY, preview).also { it.align = 1 }) },
        onDismiss = { showEquation = false })
    if (showTextBox) TextBoxDialog(
        onInsert = { shape, text, fill -> showTextBox = false
            insertBlock(Para().also { it.textBox = TextBoxBlock(text, shape, fill) }) },
        onDismiss = { showTextBox = false })
    if (showCustomStyle) NameDialog(R.string.create_style_from_current, R.string.style_name, "",
        onDone = { name -> showCustomStyle = false; val mm = model; val p = cur
            if (mm != null && p != null) {
                val here = p.formatHere(); val base = mm.looks.of(p)
                val look = base.copy(font = here.font ?: base.font,
                    sizePt = if (here.size > 0f) here.size else base.sizePt,
                    color = if (here.color != 0) here.color else base.color,
                    bold = base.bold || here.b, italic = base.italic || here.i)
                mm.createCustomStyle(name, look); mm.applyCustomStyle(p, name); changed()
            } },
        onDismiss = { showCustomStyle = false })
    if (showSpread) model?.let { mm ->
        PageSpread(mm, twoUp = !win.compact, onGo = { idx -> showSpread = false; focused = idx; scope.launch { listState.animateScrollToItem(itemOf(idx)) } },
            onClose = { showSpread = false })
    }
    if (showThumbs && model != null) ModalBottomSheet(onDismissRequest = { showThumbs = false }) {
        val mm = model!!
        val probe = DocRender(mm.looks, 1f, 24.dp, 24.dp, 24.dp, 24.dp, mode = readingMode, kept = mm.kept)
        Box(Modifier.heightIn(max = 640.dp).padding(bottom = 16.dp)) {
            PageThumbs(mm, probe.paper, probe.ink) { idx ->
                showThumbs = false; focused = idx; scope.launch { listState.animateScrollToItem(itemOf(idx)) } }
        }
    }
    if (showTable) {
        var rows by remember { mutableIntStateOf(3) }; var cols by remember { mutableIntStateOf(3) }
        // Minus / plus steppers for exact counts (sliders were slow and hard with TalkBack), up to 100 rows and 20 columns (was 12 x 6).
        @Composable fun stepper(label: String, value: Int, range: IntRange, less: String, more: String, set: (Int) -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                ExIconButton(onClick = { set((value - 1).coerceIn(range)) }, enabled = value > range.first) { Icon(Icons.Rounded.Remove, less) }
                ExIconButton(onClick = { set((value + 1).coerceIn(range)) }, enabled = value < range.last) { Icon(Icons.Rounded.Add, more) }
            }
        }
        AlertDialog(onDismissRequest = { showTable = false }, title = { Text(stringResource(R.string.insert_table)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stepper(stringResource(R.string.rows_n, rows), rows, 1..100, stringResource(R.string.fewer_rows), stringResource(R.string.more_rows)) { rows = it }
                stepper(stringResource(R.string.columns_n, cols), cols, 1..20, stringResource(R.string.fewer_columns), stringResource(R.string.more_columns)) { cols = it }
            } },
            confirmButton = { ExTextButton(onClick = { showTable = false; insertBlock(Para().also { it.table = TableData.blank(rows, cols) }) }) { Text(stringResource(R.string.insert)) } },
            dismissButton = { ExTextButton(onClick = { showTable = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showOutline && model != null) ModalBottomSheet(onDismissRequest = { showOutline = false }) {
        Box(Modifier.heightIn(max = 520.dp).padding(bottom = 16.dp)) { OutlineList(model!!) { idx -> showOutline = false; scope.launch { listState.animateScrollToItem(itemOf(idx)) } } }
    }
    if (askRejectReload) AlertDialog(onDismissRequest = { askRejectReload = false },
        title = { Text(stringResource(R.string.reject_reload_title)) }, text = { Text(stringResource(R.string.reject_reload_body)) },
        confirmButton = { ExTextButton(onClick = { askRejectReload = false; changesSeen = true; rejectByReload() }) { Text(stringResource(R.string.reject_all), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { ExTextButton(onClick = { askRejectReload = false }) { Text(stringResource(R.string.cancel)) } })
    if (showName) {
        var name by remember { mutableStateOf(suggested ?: model?.paras?.firstOrNull()?.text?.take(40)?.trim().orEmpty().ifBlank { ctx.getString(R.string.name_untitled) }) }
        var ext by remember { mutableIntStateOf(0) }
        val mac = remember { macros.toSave(docUri == null) }
        val kinds = remember { mac?.let { documents.core.macroFormat(title.substringAfterLast('.', "").lowercase()) }?.let { listOf(".$it") } ?: listOf(".docx", ".odt", ".rtf", ".md", ".txt") }
        AlertDialog(onDismissRequest = { showName = false; nameAfter = null }, title = { Text(stringResource(R.string.save_document)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // A typed ending (".odt") picks that type and is not added twice ("report.docx.docx").
                OutlinedTextField(name, { v ->
                    val k = kinds.indexOfFirst { v.trim().endsWith(it, ignoreCase = true) }
                    if (k >= 0) { ext = k; name = v.trim().dropLast(kinds[k].length) } else name = v
                }, singleLine = true, label = { Text(stringResource(R.string.file_name)) })
                ConnectedChoice(kinds, ext, { ext = it })
            } },
            confirmButton = { ExTextButton(enabled = name.isNotBlank(), onClick = {
                val fname = name.trim().replace('/', '-') + kinds[ext]
                showName = false
                scope.launch {
                    // A failed write (full storage, a name the folder refuses) keeps the work and says so; it must not stop the app.
                    val saved = withContext(Dispatchers.IO) { runCatching { ctx.saveToLibrary(fname, macros.into(fname, mac, { uri?.let { u -> OfficePassword.plain(ctx, u) } }) { writeDoc(model!!, fname, it) }) } }
                    saved.onSuccess { Stamps.land(ctx, R.string.stamp_saved); docUri = it; macros.changed = false; dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(R.string.saved_to_folder, APP_FOLDER)); nameAfter?.invoke(); nameAfter = null }
                        .onFailure { toast(ctx.getString(R.string.save_failed_try_again)) }
                }
            }) { Text(stringResource(R.string.save)) } },
            dismissButton = { ExTextButton(onClick = { showName = false; nameAfter = null }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showComments) model?.let { mm ->
        CommentsSheet(mm, focused, onGo = { i -> showComments = false; scope.launch { listState.animateScrollToItem(itemOf(i)) }; focused = i }, onChange = { changed() }) { showComments = false }
    }
    if (showHF) model?.let { mm ->
        // The header/footer of the section the cursor is in (section 0 is the document's own).
        val sec = mm.sectionOf(focused)
        var h by remember { mutableStateOf(mm.headerOfSection(sec)) }; var f by remember { mutableStateOf(mm.footerOfSection(sec)) }
        var first by remember { mutableStateOf(mm.firstPage) }; var fh by remember { mutableStateOf(mm.firstHeader) }; var ff by remember { mutableStateOf(mm.firstFooter) }
        var evenOdd by remember { mutableStateOf(mm.evenOdd) }; var eh by remember { mutableStateOf(mm.evenHeader) }; var ef by remember { mutableStateOf(mm.evenFooter) }
        // Page number and count go into the field last in focus (they always went into the footer).
        var target by remember { mutableIntStateOf(1) }
        fun addCode(c: String) { when (target) { 0 -> h = (h + c).trim(); 2 -> fh = (fh + c).trim(); 3 -> ff = (ff + c).trim(); 4 -> eh = (eh + c).trim(); 5 -> ef = (ef + c).trim(); else -> f = (f + c).trim() } }
        AlertDialog(onDismissRequest = { showHF = false },
            title = { Text(if (sec == 0) stringResource(R.string.header_footer) else stringResource(R.string.section_n_header_footer, sec + 1)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.header_footer_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(h, { h = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 0 }, label = { Text(stringResource(R.string.header_label)) })
                OutlinedTextField(f, { f = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 1 }, label = { Text(stringResource(R.string.footer_label)) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { addCode(" " + DocNotes.PAGE) }, label = { Text(stringResource(R.string.page_number)) })
                    AssistChip(onClick = { addCode(" / " + DocNotes.PAGES) }, label = { Text(stringResource(R.string.page_count)) })
                }
                if (sec == 0) Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.different_first_page), Modifier.weight(1f)); BoxSwitch(first, { first = it }) }
                if (sec == 0 && first) {
                    OutlinedTextField(fh, { fh = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 2 }, label = { Text(stringResource(R.string.first_page_header)) })
                    OutlinedTextField(ff, { ff = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 3 }, label = { Text(stringResource(R.string.first_page_footer)) })
                }
                if (sec == 0) Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.different_odd_even), Modifier.weight(1f)); BoxSwitch(evenOdd, { evenOdd = it }) }
                if (sec == 0 && evenOdd) {
                    OutlinedTextField(eh, { eh = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 4 }, label = { Text(stringResource(R.string.even_page_header)) })
                    OutlinedTextField(ef, { ef = it }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) target = 5 }, label = { Text(stringResource(R.string.even_page_footer)) })
                }
            } },
            confirmButton = { ExTextButton(onClick = {
                if (sec == 0) { mm.header = DocNotes.trimLines(h); mm.footer = DocNotes.trimLines(f); mm.firstPage = first; mm.firstHeader = DocNotes.trimLines(fh); mm.firstFooter = DocNotes.trimLines(ff)
                    mm.evenOdd = evenOdd; mm.evenHeader = DocNotes.trimLines(eh); mm.evenFooter = DocNotes.trimLines(ef) }
                else { mm.syncSections(); if (sec - 1 in mm.sections.indices) mm.sections[sec - 1] = SectionProps(DocNotes.trimLines(h), DocNotes.trimLines(f)) }
                changed(); showHF = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { ExTextButton(onClick = { showHF = false }) { Text(stringResource(R.string.cancel)) } })
    }
    lossWarning?.let { l ->
        SaveLossDialog(l,
            onSaveCopy = { lossWarning = null; export.launch(title.substringBeforeLast('.') + ".docx") },
            onSaveAnyway = { lossWarning = null; lossAccepted = true; save(lossAfter) },
            onDismiss = { lossWarning = null })
    }
    askPassword?.let { wrong ->
        PasswordDialog(wrong, onCancel = { askPassword = null; onBack() }, title = stringResource(R.string.this_file_is_protected)) { askPassword = null; password = it }
    }
    if (showDiscard) AlertDialog(onDismissRequest = { showDiscard = false }, title = { Text(stringResource(R.string.unsaved_changes)) }, text = { Text(stringResource(R.string.save_before_leaving)) },
        confirmButton = { ExTextButton(onClick = { showDiscard = false; save { onBack() } }) { Text(stringResource(R.string.save)) } },
        dismissButton = { FlowRow { ExTextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.keep_editing)) }; ExTextButton(onClick = { showDiscard = false; dirty = false; Drafts.clear(ctx, draftKey); onBack() }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } } })
    draft?.let { f ->
        RestoreDraftDialog(f, onRestore = {
            draft = null
            scope.launch { runCatching { withContext(Dispatchers.IO) { f.inputStream().use { Formats.readDoc(it, "docx", keepChanges = true) } } }.onSuccess { model = it; changed(); macros.restore(f) } }
        }, onDiscard = { draft = null; Drafts.clear(ctx, draftKey) })
    }
}

/** Formats with no printed page (see `pageless` in [WordScreen]). */
private val PAGELESS = setOf("md", "markdown", "txt", "text", "epub")
