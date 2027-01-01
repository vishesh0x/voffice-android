package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import kotlinx.coroutines.flow.first
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.derivedStateOf
import `in`.visheshraghuvanshi.voffice.core.Drafts
import `in`.visheshraghuvanshi.voffice.office.AutoFilter
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import `in`.visheshraghuvanshi.voffice.office.Templates
import androidx.compose.material.icons.automirrored.rounded.*
import `in`.visheshraghuvanshi.voffice.office.SheetRender
import `in`.visheshraghuvanshi.voffice.office.SheetClip
import `in`.visheshraghuvanshi.voffice.core.Printing
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.theme.Mono
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.readSheet

/** .xlsx / .csv grid with a formula bar, SUM/AVERAGE/IF… and sorting. */
@Composable
fun SheetScreen(uri: Uri?, onBack: () -> Unit, closeIcon: Boolean = false, template: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    var deletingSheet by remember { mutableIntStateOf(-1) }
    val snack = remember { SnackbarHostState() }
    val st = remember(uri) { SheetState(uri, ctx) }
    var wb by st::wb
    var error by st::error
    var si by st::si
    var selR by st::selR
    var selC by st::selC
    var edit by st::edit
    var editing by st::editing
    var docUri by st::docUri
    var suggested by st::suggested
    var dirty by st::dirty
    val draftKey = st.draftKey
    var draft by st::draft
    var header by st::header
    var menu by st::menu
    var showName by st::showName
    var showDiscard by st::showDiscard
    var showCharts by st::showCharts
    var showCond by st::showCond
    var showValid by st::showValid
    var showGoTo by st::showGoTo
    var showFormulaBar by st::showFormulaBar
    var showTextCols by st::showTextCols
    var showMultiSort by st::showMultiSort
    var showPivot by st::showPivot
    var showRowHeight by st::showRowHeight
    var customFmtText by st::customFmtText
    var borderMenu by st::borderMenu
    var borderStyle by st::borderStyle
    var rotateMenu by st::rotateMenu
    var valignMenu by st::valignMenu
    // Fill-handle drag: the preview corner (row, col) while dragging, and the drag distance in pixels.
    var fillPreview by st::fillPreview
    var fillDragX by st::fillDragX
    var fillDragY by st::fillDragY
    var commentCell by st::commentCell
    var painter by st::painter   // format painter: the look waiting for a cell to land on
    var fmtScope by st::fmtScope
    var numMenu by st::numMenu
    var fillMenu by st::fillMenu
    var inkMenu by st::inkMenu
    val zoom = st.zoom
    KeepScreenOn()
    var showFind by st::showFind
    var tabMenu by st::tabMenu
    var renaming by st::renaming
    val undo = st.undo
    val redo = st.redo
    // Range selection: the anchor is the other corner (-1 = just the selected cell). Shift + arrows or Shift + click extend it.
    var ancR by st::ancR
    var ancC by st::ancC
    var shiftHeld by st::shiftHeld
    var clip by st::clip
    var editSel by st::editSel
    val fbr = remember { FocusRequester() }
    var filterCol by st::filterCol
    val selectCellFmt = stringResource(R.string.select_cell)
    val selectRowFmt = stringResource(R.string.select_row)
    val extendLabel = stringResource(R.string.extend_selection)
    val selectAllLabel = stringResource(R.string.select_all)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var sourceName by st::sourceName
    val title = remember(docUri, sourceName) { docUri?.let { ctx.queryMeta(it).name } ?: sourceName ?: ctx.getString(R.string.name_untitled) + ".xlsx" }
    val fr = remember { FocusRequester() }
    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }
    SideEffect { st.toast = ::toast; st.title = title }

    // A password-protected .xlsx: the password the user typed (null until then), and whether the dialog asks (false) or asks again (true).
    var password by st::password
    var askPassword by st::askPassword
    LaunchedEffect(uri, password) {
        if (uri == null) {
            wb = Templates.sheet(template ?: "blank")
            if (template != null && template != "blank") { suggested = templateName(ctx, Kind.SHEET, template); sourceName = "$suggested.xlsx" }
            else draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
            return@LaunchedEffect
        }
        try {
            val nm = ctx.queryMeta(uri).name
            val format = withContext(Dispatchers.IO) { Formats.detect(ctx, uri, nm) }
            wb = withContext(Dispatchers.IO) {
                password?.let { p -> OfficePassword.open(ctx, uri, p).inputStream().use { Formats.readSheet(it, format) } } ?: Formats.readSheet(ctx, uri, nm, format)
            }.also { w -> si = w.active.takeIf { w.sheets.getOrNull(it)?.hidden == false } ?: w.sheets.indexOfFirst { !it.hidden }.coerceAtLeast(0) }
            ctx.recordOpened(uri)
            if (Formats.opensAsCopy(nm, format)) { docUri = null; sourceName = nm; suggested = nm.substringBeforeLast('.') }
            draft = withContext(Dispatchers.IO) { Drafts.find(ctx, draftKey) }
        } catch (e: Throwable) {
            if (withContext(Dispatchers.IO) { OfficePassword.shouldAsk(ctx, uri, e, password) }) askPassword = password != null
            else error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_open_spreadsheet_msg))
        }
    }
    DraftOnStop(draftKey, dirty, wb?.let { b -> { os -> Formats.writeSheet(b, "draft.xlsx", os) } },
        autoUri = docUri, autoWrite = wb?.let { b -> { os -> Formats.writeSheet(b, docUri?.let { ctx.queryMeta(it).name } ?: "draft.xlsx", os) } },
        onAutoSaved = { dirty = false })
    val sheet = wb?.sheets?.getOrNull(si)
    HandoffEffect(docUri, Kind.SHEET, selR, selC)
    LaunchedEffect(wb) { if (wb != null) Handoff.takePending()?.let { selR = it.first; selC = it.second } }
    // Also keyed on the cell's content, so paste, undo and redo refresh the formula bar.
    LaunchedEffect(selR, selC, si, sheet, sheet?.raw(selR, selC)) { if (!editing) { edit = sheet?.editable(selR, selC) ?: ""; editSel = TextRange(edit.length) } }
    val r1 = if (ancR < 0) selR else minOf(selR, ancR); val r2 = if (ancR < 0) selR else maxOf(selR, ancR)
    val c1 = if (ancC < 0) selC else minOf(selC, ancC); val c2 = if (ancC < 0) selC else maxOf(selC, ancC)
    // Whole rows / columns: a range that spans every used column (or row) of the sheet, picked with the row or column headers.
    val lastRow = maxOf(1, sheet?.rows ?: 1) - 1; val lastCol = maxOf(1, sheet?.cols ?: 1) - 1
    val wholeCols = ancR >= 0 && r1 == 0 && r2 >= lastRow && !(c1 == 0 && c2 >= lastCol && lastRow == 0)
    val wholeRows = ancC >= 0 && c1 == 0 && c2 >= lastCol && !wholeCols
    fun selectCols(a: Int, b: Int) = st.selectCols(a, b)
    fun selectRows(a: Int, b: Int) = st.selectRows(a, b)
    fun push() = st.push()
    fun undoStep() = st.undoStep()
    fun redoStep() = st.redoStep()
    fun blocked(): Boolean = st.blocked()
    fun blockedEdit(r: Int, c: Int): Boolean = st.blockedEdit(r, c)
    fun blockedRect(ra: Int, ca: Int, rb: Int, cb: Int): Boolean = st.blockedRect(ra, ca, rb, cb)
    fun blockedRange(): Boolean = st.blockedRange()
    fun copyCells(): Boolean = st.copyCells()
    fun pasteCells() = st.pasteCells()
    fun clearCells() = st.clearCells()
    fun cutCells() = st.cutCells()
    fun pasteSpecial(mode: Int) = st.pasteSpecial(mode)
    fun flashFill() = st.flashFill()
    fun insertSparkline(kind: Int) = st.insertSparkline(kind)
    fun groupSelection(rows: Boolean, ungroup: Boolean) = st.groupSelection(rows, ungroup)
    fun toggleGroup(rows: Boolean, start: Int, end: Int) = st.toggleGroup(rows, start, end)
    // The cell menu (cut, copy, paste, clear, rows and columns): a right-click, or a long press on a cell that is already selected.
    var cellMenu by st::cellMenu
    fun printSheet() {
        val s = sheet ?: return
        toast(ctx.getString(R.string.print_preparing))
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { Printing.render(ctx, title) { SheetRender.exportPdf(s, it) } }.getOrNull() }
            if (f != null) Printing.pdf(ctx, f, title) else toast(ctx.getString(R.string.cant_print))
        }
    }
    fun commit(moveDown: Boolean = true) = st.commit(moveDown)
    // A save over the file that would drop content (pivot tables, macros ...) asks first; after "Save anyway" it does not ask again.
    var lossWarning by st::lossWarning
    var lossAccepted by st::lossAccepted
    var lossAfter by st::lossAfter
    // The step after Save (leave, from the unsaved-changes dialog) waits for the name of a new file; it was lost before.
    var nameAfter by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun save(after: () -> Unit = {}) {
        val w = wb ?: return; val t = docUri
        if (t == null) { nameAfter = after; showName = true; return }
        scope.launch {
            w.active = si   // the file opens at this sheet again
            // A CSV file holds one sheet: the others would be gone.
            val name = ctx.queryMeta(t).name
            if (!lossAccepted && w.sheets.size > 1 && documents.core.writeSheetKind(name) == 0) {
                lossAfter = after; lossWarning = listOf(documents.core.SaveLoss("sheets", w.sheets.size.toUInt(), 1u)); return@launch
            }
            val r = withContext(Dispatchers.IO) { ctx.writeBackChecked(t, allowLoss = lossAccepted) { os -> Formats.writeSheet(w, ctx.queryMeta(t).name, os) } }
            if (r is WriteBack.WouldLose) { lossAfter = after; lossWarning = r.losses; return@launch }
            val ok = r == WriteBack.Saved
            val extras = w.sheets.any { it.charts.isNotEmpty() || it.fmts.isNotEmpty() }
            if (ok) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(if (extras && documents.core.writeSheetKind(name) == 0) R.string.saved_csv_values else R.string.saved)); after() } else toast(ctx.getString(R.string.read_only_use_copy))
        }
    }
    val xlsxOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { dst ->
        val w = wb; if (dst != null && w != null) scope.exportFile(ctx, dst, ctx.getString(R.string.saved), ::toast) { Formats.writeSheet(w, "export.xlsx", it) }
    }
    val csvOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { dst ->
        val w = wb; val i = si; if (dst != null && w != null) scope.exportFile(ctx, dst, ctx.getString(R.string.csv_exported), ::toast) { it.write(`in`.visheshraghuvanshi.voffice.office.RustCore.writeCsv(w, i)) }
    }
    val pdfOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        val s = sheet; if (dst != null && s != null) scope.exportFile(ctx, dst, ctx.getString(R.string.pdf_exported), ::toast) { SheetRender.exportPdf(s, it) }
    }
    BackHandler(enabled = dirty) { showDiscard = true }

    Scaffold(
        modifier = Modifier.focusRequester(fr).focusTarget().onPreviewKeyEvent { e ->
            if (e.key == Key.ShiftLeft || e.key == Key.ShiftRight) { shiftHeld = e.type == KeyEventType.KeyDown; return@onPreviewKeyEvent false }
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (zoomKey(e, zoom)) return@onPreviewKeyEvent true
            if (e.isCtrlPressed) when (e.key) {
                Key.S -> { save(); return@onPreviewKeyEvent true }
                Key.Z -> { if (e.isShiftPressed) redoStep() else undoStep(); return@onPreviewKeyEvent true }
                Key.Y -> { redoStep(); return@onPreviewKeyEvent true }
                Key.P -> { printSheet(); return@onPreviewKeyEvent true }
                else -> {}
            }
            if (editing) {
                if (e.key == Key.Escape) { editing = false; edit = sheet?.editable(selR, selC) ?: ""; quietly { fr.requestFocus() }; return@onPreviewKeyEvent true }
                return@onPreviewKeyEvent false
            }
            if (st.finding) return@onPreviewKeyEvent false
            if (e.isCtrlPressed) return@onPreviewKeyEvent when (e.key) {
                Key.C -> copyCells()
                Key.X -> { if (copyCells()) clearCells(); true }
                Key.V -> { pasteCells(); true }
                Key.F, Key.H -> { showFind = true; true }
                Key.G -> { showGoTo = true; true }
                Key.A -> { selR = 0; selC = 0; ancR = maxOf(0, (sheet?.rows ?: 1) - 1); ancC = maxOf(0, (sheet?.cols ?: 1) - 1); true }
                else -> false
            }
            fun move(dr: Int, dc: Int, extend: Boolean): Boolean {
                if (extend) { if (ancR < 0) { ancR = selR; ancC = selC } } else { ancR = -1; ancC = -1 }
                selR = (selR + dr).coerceAtLeast(0)
                // Left / right (and Tab) step over hidden columns.
                var c = (selC + dc).coerceAtLeast(0); val s0 = sheet
                if (s0 != null && dc != 0) { var guard = 0; while (!s0.colVisible(c) && guard++ < 100_000) c = (c + if (dc > 0) 1 else -1).coerceAtLeast(0) }
                selC = c; return true
            }
            when (e.key) {
                // Up / Down skip rows a filter hides.
                Key.DirectionDown -> { val s0 = sheet; var d = 1; if (s0 != null) while (!s0.rowVisible(selR + d) && d < 100_000) d++; move(d, 0, e.isShiftPressed) }
                Key.DirectionUp -> { val s0 = sheet; var d = 1; if (s0 != null) while (selR - d > 0 && !s0.rowVisible(selR - d)) d++; move(-d, 0, e.isShiftPressed) }
                Key.DirectionRight -> move(0, 1, e.isShiftPressed); Key.DirectionLeft -> move(0, -1, e.isShiftPressed)
                Key.Tab -> move(0, if (e.isShiftPressed) -1 else 1, false)
                Key.Enter, Key.NumPadEnter, Key.F2 -> { editing = true; editSel = TextRange(edit.length); quietly { fbr.requestFocus() }; true }
                Key.Delete, Key.Backspace -> { clearCells(); true }
                else -> {
                    // Typing on a selected cell starts editing it with that character, as in desktop spreadsheets.
                    val cp = e.utf16CodePoint
                    if (cp >= 32 && !e.isAltPressed && !e.isMetaPressed) {
                        edit = String(Character.toChars(cp)); editSel = TextRange(edit.length); editing = true; quietly { fbr.requestFocus() }; true
                    } else false
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            // A phone held sideways: no system bars and a 48dp app bar, so the grid shows more rows.
            HideSystemBarsWhen(win.shortH)
            Column { TopAppBar(
                expandedHeight = if (win.shortH) 48.dp else TopAppBarDefaults.TopAppBarExpandedHeight,
                navigationIcon = { ExIconButton(onClick = { if (dirty) showDiscard = true else onBack() }) { Icon(if (closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon) R.string.close else R.string.back)) } },
                title = { Text((if (dirty) "● " else "") + title, Modifier.unsavedTitle(title, dirty), maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName()) },
                actions = {
                    ExIconButton(onClick = { undoStep() }, enabled = undo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                    if (!win.compact || redo.isNotEmpty()) ExIconButton(onClick = { redoStep() }, enabled = redo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.redo)) }
                    // On a phone Find is in More, so the file name has room.
                    if (!win.compact && wb != null) ExIconButton(onClick = { showFind = true }) { Icon(Icons.Rounded.FindReplace, stringResource(R.string.find_and_replace)) }
                    SaveAction(dirty || docUri == null, wb != null) { save() }
                    Box {
                        ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(menu, { menu = false }) {
                            SheetMoreMenuItems(st, onPrint = { printSheet() },
                                onExportPdf = { pdfOut.launch(title.substringBeforeLast('.') + ".pdf") },
                                onExportCsv = { csvOut.launch(title.substringBeforeLast('.') + ".csv") },
                                onSaveCopy = { xlsxOut.launch(title.substringBeforeLast('.') + ".xlsx") })
                        }
                    }
                })
            if (showFind) sheet?.let { SheetFindBar(st, it, onClose = { showFind = false; quietly { fr.requestFocus() } }) } }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val s = sheet
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_open_spreadsheet), error!!, Modifier.weight(1f))
                s == null -> Box(Modifier.weight(1f).fillMaxWidth()) { LoadingWithText(stringResource(R.string.opening_ellipsis), Modifier.align(Alignment.Center)) }
                else -> {
                    // Formula bar, with the Name Box on its left: tapping the reference opens go-to (a cell, a range,
                    // Sheet!A1, or a named range). The bar itself can be hidden from the overflow menu.
                    val formulaBar: @Composable (Modifier) -> Unit = { m -> Row(m.padding(horizontal = 12.dp, vertical = if (win.shortH) 2.dp else 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.go_to_cell), role = androidx.compose.ui.semantics.Role.Button) { showGoTo = true }) {
                            Text(refName(selR, selC) + if (s.sheetProtected) " 🔒" else "", Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge.copy(fontFamily = Mono))
                        }
                        OutlinedTextField(TextFieldValue(edit, editSel), { edit = it.text; editSel = it.selection; editing = true }, Modifier.weight(1f).focusRequester(fbr).onFocusChanged { if (it.isFocused) editing = true }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.value_or_formula)) }, textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { commit(); quietly { fr.requestFocus() } }),
                            trailingIcon = { if (editing) ExIconButton(onClick = { commit() }) { Icon(Icons.Rounded.Check, stringResource(R.string.apply)) } })
                        s.validationFor(selR, selC)?.takeIf { it.kind == `in`.visheshraghuvanshi.voffice.office.Validation.LIST }?.let { v ->
                            ListPickButton(s.choices(v)) { pick -> if (!blockedEdit(selR, selC)) { push(); s.set(selR, selC, pick); edit = pick; editing = false; dirty = true } }
                        }
                        ExIconButton(onClick = { if (selR > 0 && !blockedEdit(selR, selC)) { push(); s.set(selR, selC, "=SUM(${refName(0, selC)}:${refName(selR - 1, selC)})"); dirty = true; edit = s.raw(selR, selC) } }, enabled = selR > 0) { Icon(Icons.Rounded.Functions, stringResource(R.string.sum_the_column_above)) }   // row 1 has no column above to sum
                    } }
                    // Format bar: applies to the selected cell, its whole column, or its whole row
                    val formatBar: @Composable (Modifier) -> Unit = { m -> SheetFormatBar(st, s, m) }
                    // A short window (a phone held sideways) puts the formula bar and the format bar in one row, so the grid keeps its height
                    // (two rows of bars, the sheet tabs and the app bar left about three rows of cells).
                    val oneRow = win.shortH && showFormulaBar
                    if (oneRow) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { formulaBar(Modifier.weight(0.45f)); formatBar(Modifier.weight(0.55f)) }
                    else if (showFormulaBar) formulaBar(Modifier.fillMaxWidth())
                    if (editing) FormulaHelp(edit, editSel) { text, sel -> edit = text; editSel = sel; quietly { fbr.requestFocus() } }
                    if (editing && edit.isNotEmpty() && !edit.startsWith("=")) {
                        val suggestions = remember(edit, selC, s) {
                            val seen = LinkedHashSet<String>()
                            for (r in 0 until s.rows) { if (r == selR) continue; val v = s.raw(r, selC)
                                if (v.length > edit.length && v.startsWith(edit, ignoreCase = true) && !v.startsWith("=")) seen += v
                                if (seen.size >= 6) break }
                            seen.toList()
                        }
                        if (suggestions.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suggestions.forEach { v -> SuggestionChip(onClick = { edit = v; editSel = TextRange(v.length) }, label = { Text(v, maxLines = 1) }) }
                        }
                    }
                    if (!oneRow) formatBar(Modifier.fillMaxWidth())
                    // Grid. Row numbers always stay in view; frozen rows / columns too. All scrollable rows share one horizontal scroll.
                    // Zoom (pinch, Ctrl + wheel, Ctrl +/-) scales cells, headers and text together.
                    val zf = zoom.value
                    val rowH = 40.dp * zf; val headH = 36.dp * zf; val hdrW = 48.dp * zf
                    val defW = if (win.compact) 104.dp else 124.dp
                    fun colW(c: Int): Dp = if (!s.colVisible(c)) 0.dp else ((s.colWidths[c] ?: s.usualCol)?.takeIf { it.isFinite() }?.let { (it * CHAR_DP).dp.coerceIn(24.dp, 640.dp) } ?: defW) * zf
                    val rows = maxOf(100, s.rows + 30); val cols = maxOf(14, s.cols + 4)
                    // Cap composed frozen cells: 1000 by 1000 from a file is a million composables. The model keeps its value for save.
                    val fRows = s.freezeRows.coerceIn(0, minOf(rows, 100)); val fCols = s.freezeCols.coerceIn(0, minOf(cols, 50))
                    // Horizontal position of the scrolling columns, in pixels. Kept here rather than in a horizontalScroll: a wide sheet is far
                    // wider than a layout may be (about 262,000 px, so roughly 960 columns), and only the columns in view are composed anyway.
                    val hPos = remember { mutableFloatStateOf(0f) }
                    val line = if (s.showGridlines) MaterialTheme.colorScheme.outlineVariant else Color.Transparent
                    val density = LocalDensity.current
                    val frozenEdge = MaterialTheme.colorScheme.outline
                    val borderInk = MaterialTheme.colorScheme.onSurfaceVariant
                    val fillHandleLabel = stringResource(R.string.sheet_fill_handle)
                    /** Row height: the sheet's own height in points (160/72 dp per point), else the default, scaled by zoom. */
                    // A row with no height of its own grows to show its wrapped text, as Excel does when it opens the file.
                    val measurer = rememberTextMeasurer()
                    val cellStyle = MaterialTheme.typography.bodyMedium
                    val wrapCache = remember(s) { HashMap<String, Int>() }
                    fun wrapPx(c: Int, t: String, bold: Boolean, scale: Float = 1f): Float {
                        val wPx = with(density) { (colW(c) - 16.dp).toPx() }.toInt().coerceAtLeast(1)
                        return wrapCache.getOrPut("$wPx|$zf|$bold|$scale|$t") {
                            measurer.measure(t, cellStyle.copy(fontSize = cellStyle.fontSize * zf * scale,
                                fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null),
                                constraints = Constraints(maxWidth = wPx)).size.height
                        }.toFloat()
                    }
                    fun rowHFor(r: Int): Dp = s.rowHeights[r]?.takeIf { it.isFinite() }?.let { ((it * 160f / 72f).dp * zf).coerceIn(10.dp, 420.dp) } ?: run {
                        val px = wrapRowHeight(s, r, cols, { c -> s.value(r, c).let { v -> if (v is Double) s.shown(r, c) else fmt(v) } }) { c, t -> s.lookOf(r, c).let { f -> wrapPx(c, t, f.bold, f.sizeScale) } }
                        // A larger font (a 20 pt title) needs a taller row too.
                        val big = (0 until cols).maxOfOrNull { c -> s.fmtOf(r, c).let { f -> if (f.size > 0 && s.raw(r, c).isNotEmpty()) f.sizeScale else 1f } } ?: 1f
                        val base = if (big > 1f) rowH * big else rowH
                        if (px <= 0f) base else maxOf(base, (with(density) { px.toDp() } + 10.dp * zf)).coerceAtMost(420.dp * zf)
                    }
                    val rowGroups = outlineRuns(s.rowOutline)
                    val colGroups = outlineRuns(s.colOutline)
                    val gutterW = if (rowGroups.isEmpty()) 0.dp else 22.dp * zf
                    val darkGrid = onDarkPage()
                    // One cell, or the part of a merged range on row r from column c to column `to` (the value and format are the anchor's,
                    // shown on the range's first row; lines inside the range are not drawn).
                    @Composable fun cell(r: Int, c: Int, m: Merge? = null, to: Int = c) {
                        if (m == null && !s.colVisible(c)) return
                        val ar = m?.r1 ?: r; val ac = m?.c1 ?: c
                        val v = if (m == null || (r == ar && c <= ac)) s.value(ar, ac) else ""
                        val sel = if (m == null) r == selR && c == selC else s.mergeCovering(selR, selC) == m
                        // The conditional formats: fill and text come through lookOf; the bar and the icon are drawn below.
                        val rule = s.condLook(ar, ac)
                        val cf = s.lookOf(ar, ac)
                        val inRange = ancR >= 0 && (r in r1..r2 || wholeCols) && (c in c1..c2 || wholeRows)
                        val w = if (to > c) (c..to).fold(0.dp) { a, k -> a + colW(k) } else colW(c)
                        val numV = v as? Double
                        val icon = rule?.icon?.takeIf { it in 0..2 }
                        val spark = if (m == null) s.sparklines.firstOrNull { it.r == r && it.c == c } else null
                        val shownText = if (rule?.alone == true) "" else if (numV != null) s.shown(ar, ac) else fmt(v)
                        // The cell's own fill stays visible under the selection tint, and its text is drawn in a colour that reads on
                        // what is actually behind it (a file's black text on the dark theme's grid, dark ink on a selected light fill).
                        val base = if (cf.fill != 0) Color(cf.fill) else if (header && r == 0) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
                        val inPreview = fillPreview?.let { (pr, pc) -> r in r1..pr && c in c1..pc && !(r in r1..r2 && c in c1..c2) } == true
                        // On a cell with a light fill the outline, the filter arrow and an error take the light theme's colours, in dark mode too.
                        val on = if (base.luminance() > 0.4f) `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current else MaterialTheme.colorScheme
                        // Selected cells: a light one gets darker and a dark one lighter, in both themes. The range had almost the colour of
                        // the grid (1.1:1), and the dark theme's tint made a yellow cell brown, with white text at 2.4:1.
                        val tint = when {
                            !sel && !inPreview && !inRange -> null
                            base.luminance() > 0.4f -> on.primary.copy(alpha = if (sel) 0.10f else if (inPreview) 0.22f else 0.16f)
                            else -> (if (darkGrid) on.primary else Color.White).copy(alpha = if (sel) 0.12f else if (inPreview) 0.26f else 0.18f)
                        }
                        val behind = tint?.compositeOver(base) ?: base
                        val ink = cellInk(cf.color, behind, cf.fill == 0, MaterialTheme.colorScheme.onSurface)
                        val selInk = on.primary
                        val alignIdx = when (cf.align) { 1 -> 0; 2 -> 1; 3 -> 2; else -> if (numV != null) 2 else 0 }
                        // valign: 1 top, 2 middle, 3 bottom, 0 default (middle, as the grid has always drawn).
                        val contentAlign = listOf(
                            listOf(Alignment.TopStart, Alignment.TopCenter, Alignment.TopEnd),
                            listOf(Alignment.CenterStart, Alignment.Center, Alignment.CenterEnd),
                            listOf(Alignment.BottomStart, Alignment.BottomCenter, Alignment.BottomEnd),
                        )[when (cf.valign) { 1 -> 0; 3 -> 2; else -> 1 }][alignIdx]
                        // Text wider than its cell shows over the empty cells after it, as in Excel, instead of stopping with "…".
                        val spillTo = if (m == null && numV == null && v !is SheetErr && !cf.wrap && !cf.shrink && cf.rotation == 0 && alignIdx == 0
                            && spark == null && icon == null && shownText.isNotEmpty()) textSpill(s, r, c, cols) else c
                        val spillW = if (spillTo > c) (c + 1..spillTo).fold(0.dp) { a, k -> a + colW(k) } else 0.dp
                        // The fill handle sits half outside the cell, as in Excel, so this cell and its row are drawn over the next ones.
                        val handle = m == null && r == r2 && c == c2 && !(s.sheetProtected && s.isLocked(r, c))
                        Box(Modifier.size(w, rowHFor(r)).then(if (spillW > 0.dp || handle) Modifier.zIndex(1f) else if (cf.wrap) Modifier.clipToBounds() else Modifier)
                            .background(base).then(if (tint != null) Modifier.background(tint) else Modifier)
                            .drawBehind {
                                // Data bar behind the value.
                                if (rule != null && rule.barColor != 0u && rule.barTo > rule.barFrom)
                                    drawRect(Color(rule.barColor.toInt()).copy(alpha = 0.55f),
                                        topLeft = androidx.compose.ui.geometry.Offset(size.width * rule.barFrom, size.height * 0.16f),
                                        size = androidx.compose.ui.geometry.Size(size.width * (rule.barTo - rule.barFrom), size.height * 0.68f))
                                // Grid line / selection outline (merged ranges: outer edges only; gridlines off = no line).
                                val gt = (if (sel) 2.dp else 0.5.dp).toPx()
                                val gCol = if (sel) selInk else line
                                if (sel || line != Color.Transparent) {
                                    if (m == null) drawRect(gCol, topLeft = androidx.compose.ui.geometry.Offset(gt / 2, gt / 2),
                                        size = androidx.compose.ui.geometry.Size(size.width - gt, size.height - gt), style = Stroke(gt))
                                    else {
                                        drawRect(gCol, size = androidx.compose.ui.geometry.Size(gt, size.height))
                                        drawRect(gCol, topLeft = androidx.compose.ui.geometry.Offset(size.width - gt, 0f), size = androidx.compose.ui.geometry.Size(gt, size.height))
                                        if (r == m.r1) drawRect(gCol, size = androidx.compose.ui.geometry.Size(size.width, gt))
                                        if (r == m.r2) drawRect(gCol, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - gt), size = androidx.compose.ui.geometry.Size(size.width, gt))
                                    }
                                }
                                // The cell's own borders, per side: 1 thin, 2 medium, 3 thick, 4 double, 5 dashed, 6 dotted, 7 hair.
                                fun side(b: BorderFmt, horizontal: Boolean, start: Boolean) {
                                    if (b.style == 0) return
                                    val col = cellLine(b.color, behind, borderInk)
                                    val wd = when (b.style) { 2 -> 2.dp; 3 -> 3.5.dp; else -> 1.dp }.toPx()
                                    val effect = when (b.style) {
                                        5 -> PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                        6 -> PathEffect.dashPathEffect(floatArrayOf(1.5f, 3f))
                                        else -> null
                                    }
                                    fun lineAt(off: Float) {
                                        if (horizontal) drawLine(col, androidx.compose.ui.geometry.Offset(0f, off), androidx.compose.ui.geometry.Offset(size.width, off), wd, pathEffect = effect)
                                        else drawLine(col, androidx.compose.ui.geometry.Offset(off, 0f), androidx.compose.ui.geometry.Offset(off, size.height), wd, pathEffect = effect)
                                    }
                                    val span = if (horizontal) size.height else size.width
                                    val edge = if (start) wd / 2 else span - wd / 2
                                    if (b.style == 4) { val d = 1.8.dp.toPx(); lineAt(edge); lineAt(if (start) edge + d else edge - d) } else lineAt(edge)
                                }
                                if (m == null || c == m.c1) side(cf.borderLeft, horizontal = false, start = true)
                                if (m == null || to == m.c2) side(cf.borderRight, horizontal = false, start = false)
                                if (m == null || r == m.r1) side(cf.borderTop, horizontal = true, start = true)
                                if (m == null || r == m.r2) side(cf.borderBottom, horizontal = true, start = false)
                            }
                            // A right-click selects the cell (unless it is in the selection) and opens the cell menu.
                            .onRightClick {
                                if (editing) commit(false)
                                if (!sel && !inRange) { ancR = -1; ancC = -1; selR = ar; selC = ac }
                                cellMenu = ar to ac; quietly { fr.requestFocus() }
                            }
                            // Tap selects the cell (Shift + click extends); a long press on another cell extends the selection to it, so a
                            // range can be picked by touch (tap one corner, long-press the other), and on a selected cell opens the cell menu.
                            .combinedClickable(onClickLabel = selectCellFmt.format(refName(ar, ac)), onLongClickLabel = extendLabel, onLongClick = {
                                if (editing) commit(false)
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                if (sel || inRange) cellMenu = ar to ac
                                else { if (ancR < 0 || wholeCols || wholeRows) { ancR = selR; ancC = selC }; selR = ar; selC = ac }
                                quietly { fr.requestFocus() }
                            }) {
                                if (editing) commit(false)
                                if (shiftHeld) { if (ancR < 0) { ancR = selR; ancC = selC } } else { ancR = -1; ancC = -1 }
                                selR = ar; selC = ac; quietly { fr.requestFocus() }
                                painter?.let { look -> painter = null; if (!blocked()) { push(); s.setFmt(ar, ac, look); dirty = true } }
                            }, contentAlignment = contentAlign) {
                            if (spark != null) {
                                val vals = ArrayList<Double>()
                                // Stop at 500 values: the range can name billions of cells.
                                sparkLoop@ for (rr in spark.r1..spark.r2) for (cc in spark.c1..spark.c2) {
                                    if (vals.size >= 500) break@sparkLoop
                                    vals += (s.value(rr, cc) as? Double) ?: Double.NaN
                                }
                                SparklineCanvas(spark.kind, vals, spark.color, spark.markers, Modifier.fillMaxSize().padding(2.dp))
                            }
                            if (icon != null) {
                                // Each level has its own shape, not only its own colour, and a spoken level.
                                val glyph = when (rule.iconSet.toInt()) { 1 -> listOf("○", "◐", "●")[icon]; 2 -> listOf("⚐", "⚑", "⚑")[icon]; else -> listOf("▼", "●", "▲")[icon] }
                                val gCol = readable(listOf(Color(0xFFC00000), Color(0xFFBF8F00), Color(0xFF2E7D32))[icon], behind)
                                val level = stringResource(listOf(R.string.level_low, R.string.level_middle, R.string.level_high)[icon])
                                Text(glyph, Modifier.align(Alignment.CenterStart).padding(start = 3.dp).semantics { contentDescription = level }, color = gCol,
                                    style = MaterialTheme.typography.labelMedium.let { it.copy(fontSize = it.fontSize * zf) })
                            }
                            // Shrink-to-fit: scale the font down until the text fits the column (estimated from its length).
                            val shrinkF = if (cf.shrink && shownText.isNotEmpty())
                                ((w.value - 16f) / (shownText.length * 7.2f * zf)).coerceIn(0.45f, 1f) else 1f
                            Text(shownText, Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                .then(if (spillW > 0.dp) Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(w + spillW - 16.dp) else Modifier)
                                .then(if (icon != null) Modifier.padding(start = 16.dp) else Modifier)
                                // Excel rotation is counter-clockwise; 255 is vertical text.
                                .then(if (cf.rotation != 0) Modifier.rotate(if (cf.rotation == 255) -90f else -cf.rotation.toFloat()) else Modifier),
                                maxLines = if (cf.wrap) Int.MAX_VALUE else 1, softWrap = cf.wrap,
                                overflow = if (cf.wrap) TextOverflow.Clip else TextOverflow.Ellipsis,
                                textAlign = when (alignIdx) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start },
                                color = when {
                                    v is SheetErr -> on.error
                                    cf.num == 15 && numV != null && numV < 0 -> readable(Color(0xFFC00000), behind)
                                    else -> ink
                                },
                                style = MaterialTheme.typography.bodyMedium.let { it.copy(fontSize = it.fontSize * zf * shrinkF * cf.sizeScale) }.copy(
                                    fontWeight = if (cf.bold) androidx.compose.ui.text.font.FontWeight.Bold
                                        else if (header && r == 0) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                                    fontStyle = if (cf.italic) androidx.compose.ui.text.font.FontStyle.Italic else null,
                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.let { d -> d.combine(listOfNotNull(d.Underline.takeIf { cf.underline }, d.LineThrough.takeIf { rule?.strike == true })) }))
                            if (cellMenu == ar to ac && r == ar && c == ac) DropdownMenu(true, { cellMenu = null }) {
                                fun go(a: () -> Unit) { cellMenu = null; a() }
                                val canEdit = !(s.sheetProtected && s.isLocked(ar, ac))
                                val canStructure = !s.sheetProtected
                                MenuRow(R.string.cut, Icons.Rounded.ContentCut, canEdit) { go(::cutCells) }
                                MenuRow(R.string.copy, Icons.Rounded.ContentCopy) { go { copyCells() } }
                                MenuRow(R.string.paste, Icons.Rounded.ContentPaste, canEdit) { go(::pasteCells) }
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.paste_values)) }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) }, onClick = { go { pasteSpecial(0) } })
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.paste_transposed)) }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) }, onClick = { go { pasteSpecial(1) } })
                                MenuRow(R.string.paste_formatting, Icons.Rounded.FormatPaint, canEdit) { go { pasteSpecial(2) } }
                                MenuRow(R.string.clear, Icons.AutoMirrored.Rounded.Backspace, canEdit) { go(::clearCells) }
                                MenuRow(if (s.commentAt(ar, ac).isEmpty()) R.string.add_comment else R.string.edit_comment, Icons.Rounded.AddComment) { go { commentCell = ar to ac } }
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.sheet_flash_fill)) }, leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null) },
                                    onClick = { go { flashFill() } })
                                if (spark != null) DropdownMenuItem(enabled = canStructure, text = { Text(stringResource(R.string.sheet_spark_remove)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                    onClick = { go { push(); s.sparklines.remove(spark); dirty = true } })
                                if (ancR >= 0 && r2 > r1) DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.fill_down)) }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                    onClick = { go { if (!blockedRange()) { push(); if (fillDown(s, r1, c1, r2, c2) > 0) dirty = true } } })
                                if (ancR >= 0 && c2 > c1) DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.fill_right)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) },
                                    onClick = { go { if (!blockedRange()) { push(); if (fillRight(s, r1, c1, r2, c2) > 0) dirty = true } } })
                                HorizontalDivider()
                                MenuRow(R.string.insert_row_above, Icons.Rounded.TableRows, canStructure) { go { push(); s.insertRow(selR); dirty = true } }
                                MenuRow(R.string.delete_row, Icons.Rounded.Delete, canStructure) { go { push(); if (wholeRows) { for (k in r2 downTo r1) s.deleteRow(k); selR = r1; ancR = -1; ancC = -1 } else s.deleteRow(selR); dirty = true } }
                                MenuRow(R.string.insert_column_left, Icons.Rounded.ViewColumn, canStructure) { go { push(); s.insertCol(selC); dirty = true } }
                                MenuRow(R.string.delete_column, Icons.Rounded.Delete, canStructure) { go { push(); if (wholeCols) { for (k in c2 downTo c1) s.deleteCol(k); selC = c1; ancR = -1; ancC = -1 } else s.deleteCol(selC); dirty = true } }
                                DropdownMenuItem(text = { Text(stringResource(R.string.hide_rows_x, "${r1 + 1}" + if (r2 > r1) "–${r2 + 1}" else "")) }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                    onClick = { go { push(); s.setRowsHidden(r1, r2, true); var nr = r2 + 1; while (!s.rowVisible(nr)) nr++; selR = nr; ancR = -1; ancC = -1; dirty = true } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.hide_cols_x, colName(c1) + if (c2 > c1) "–" + colName(c2) else "")) }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                    onClick = { go { push(); s.setColsHidden(c1, c2, true); var nc = c2 + 1; while (!s.colVisible(nc)) nc++; selC = nc; ancR = -1; ancC = -1; dirty = true } })
                            }
                            // A note on the cell: the usual corner marker; tapping it views / edits the comment.
                            if (m == null && s.commentAt(r, c).isNotEmpty())
                                Box(Modifier.align(Alignment.TopEnd).size(28.dp)   // touch area; the red mark stays 8dp
                                    .semantics { contentDescription = refName(r, c) }
                                    .clickable(onClickLabel = stringResource(R.string.edit_comment)) { commentCell = r to c },
                                    contentAlignment = Alignment.TopEnd) {
                                    Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error))
                                }
                            val f = s.filter
                            if (m == null && f != null && r == f.row && c in f.c1..f.c2) {
                                val filtered = c in f.cols || c in f.otherCols || f.colorCols.any { it.col == c }
                                ExIconButton(onClick = { filterCol = c }, modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)) {
                                    Icon(if (filtered) Icons.Rounded.FilterAlt else Icons.Rounded.ArrowDropDown, stringResource(R.string.filter_column, colName(c)), Modifier.size(18.dp),
                                        tint = if (filtered) on.primary else on.onSurfaceVariant)
                                }
                            }
                            // Fill handle on the selection's bottom-right corner: drag down / right to fill, with a live preview.
                            if (handle)
                                // A 28dp touch area with the square on its corner: the bare square was hard to hit with a finger.
                                // (16dp when the cell also has a filter arrow, which the larger area covered)
                                Box(Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(if (f != null && r == f.row && c in f.c1..f.c2) 16.dp else 28.dp)
                                    .semantics { contentDescription = fillHandleLabel }
                                    .pointerInput(r, c, s, zf, r1, c1, r2, c2) {
                                        detectDragGestures(
                                            onDragStart = { fillDragX = 0f; fillDragY = 0f; fillPreview = r2 to c2 },
                                            onDragEnd = {
                                                val t = fillPreview; fillPreview = null
                                                if (t != null && (t.first > r2 || t.second > c2)) {
                                                    if (t.first > r2 && (t.second == c2 || t.first - r2 >= t.second - c2)) {
                                                        if (!blockedRect(r1, c1, t.first, c2)) { push(); if (fillDown(s, r1, c1, t.first, c2) > 0) dirty = true; ancR = r1; ancC = c1; selR = t.first; selC = c2 }
                                                    } else if (!blockedRect(r1, c1, r2, t.second)) {
                                                        push(); if (fillRight(s, r1, c1, r2, t.second) > 0) dirty = true; ancR = r1; ancC = c1; selR = r2; selC = t.second
                                                    }
                                                }
                                            },
                                            onDragCancel = { fillPreview = null },
                                        ) { ch, drag ->
                                            ch.consume(); fillDragX += drag.x; fillDragY += drag.y
                                            val dR = (fillDragY / rowHFor(r2).toPx()).roundToInt().coerceAtLeast(0)
                                            val dC = (fillDragX / colW(c2).toPx()).roundToInt().coerceAtLeast(0)
                                            fillPreview = (r2 + dR) to (c2 + dC)
                                        }
                                    }, contentAlignment = Alignment.BottomEnd) {
                                    Box(Modifier.size(12.dp).background(MaterialTheme.colorScheme.primary).border(1.5.dp, MaterialTheme.colorScheme.surface))   // inside, a 16dp one hid the last digit
                                }
                        }
                    }
                    @Composable fun colHead(c: Int) {
                        if (!s.colVisible(c)) return
                        // Tap selects the whole column; Shift + click or a long press extends to several columns.
                        val on = if (wholeCols) c in c1..c2 else c == selC
                        Box(Modifier.size(colW(c), headH).border(0.5.dp, line).background(if (wholeCols && on) MaterialTheme.colorScheme.primary else if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .combinedClickable(onClickLabel = stringResource(R.string.select_column, colName(c)), onLongClickLabel = extendLabel,
                                onLongClick = { if (editing) commit(false); selectCols(if (wholeCols) ancC else selC, c); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) }) {
                                if (editing) commit(false); selectCols(if (shiftHeld) (if (wholeCols) ancC else selC) else c, c); quietly { fr.requestFocus() }
                            }, contentAlignment = Alignment.Center) {
                            Text(colName(c), style = MaterialTheme.typography.labelMedium.let { it.copy(fontSize = it.fontSize * zf.coerceAtMost(1.6f)) }.copy(fontFamily = Mono), color = if (wholeCols && on) MaterialTheme.colorScheme.onPrimary else Color.Unspecified)
                            val resizeLabel = stringResource(R.string.resize_column, colName(c))
                            // Drag the right edge to resize the column (a resize pointer with a mouse).
                            Box(Modifier.align(Alignment.CenterEnd).width(20.dp).fillMaxHeight()   // was 12dp, hard to catch with a finger
                                .pointerHoverIcon(PointerIcon(android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW))
                                .semantics { contentDescription = resizeLabel }
                                // Keyed on the sheet and the zoom too: a handler kept from another sheet tab would resize that sheet's column.
                                .pointerInput(c, s, zf) { detectHorizontalDragGestures(onDragEnd = { dirty = true }) { ch, dx ->
                                    ch.consume(); val now = colW(c).value / zf + dx / density.density / zf
                                    s.colWidths[c] = (now / CHAR_DP).coerceIn(2f, 53f)
                                } })
                        }
                    }
                    // Only the scrolling columns in view are composed (a sheet can be 16,384 columns wide): xs holds each column's left edge
                    // in pixels, and the visible window is found by binary search on the scroll position.
                    val xs = FloatArray(cols - fCols + 1).also { a -> for (i in 0 until cols - fCols) a[i + 1] = a[i] + with(density) { colW(fCols + i).toPx() } }
                    val xsNow = rememberUpdatedState(xs)
                    var viewW by remember { mutableIntStateOf(0) }
                    val shown by remember(fCols) { derivedStateOf {
                        val a = xsNow.value; val n = a.size - 1; val left = hPos.floatValue; val right = left + (if (viewW > 0) viewW else 4000).toFloat()
                        var i = java.util.Arrays.binarySearch(a, left).let { if (it < 0) -it - 2 else it }.coerceIn(0, n)
                        var j = java.util.Arrays.binarySearch(a, right).let { if (it < 0) -it - 1 else it + 1 }.coerceIn(0, n)
                        i = (i - 2).coerceAtLeast(0); j = (j + 2).coerceAtMost(n)
                        (fCols + i) to (fCols + j)
                    } }
                    val maxX = (xs.last() - viewW).coerceAtLeast(0f)
                    val maxXNow = rememberUpdatedState(maxX)
                    if (hPos.floatValue > maxX) hPos.floatValue = maxX
                    val hState = androidx.compose.foundation.gestures.rememberScrollableState { d ->
                        val old = hPos.floatValue; val now = (old - d).coerceIn(0f, maxXNow.value); hPos.floatValue = now; old - now
                    }
                    // Keyboard and taps move the selection; keep its column in view.
                    LaunchedEffect(selC, viewW) {
                        val i = selC - fCols
                        if (i in 0 until xs.size - 1 && viewW > 0) {
                            val l = xs[i]; val r = xs[i + 1]; val x = hPos.floatValue
                            val to = if (l < x) l else if (r > x + viewW) r - viewW else x
                            if (to != x) androidx.compose.animation.core.animate(x, to.coerceIn(0f, maxXNow.value)) { v, _ -> hPos.floatValue = v }
                        }
                    }
                    /** The scrolling part of a row: only the columns in view, moved by the scroll position. */
                    @Composable fun scrolled(modifier: Modifier = Modifier, below: Boolean = false, content: @Composable (Int, Int) -> Unit) {
                        val (a, b) = shown
                        Box(modifier.then(if (below) Modifier.clip(HandleRoom) else Modifier.clipToBounds())) {
                            Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset { IntOffset((xs[a - fCols] - hPos.floatValue).roundToInt(), 0) }) { content(a, b) }
                        }
                    }
                    // Cells from..until-1 of row r; a merged range is one wide cell (split at the frozen edge if it crosses it).
                    @Composable fun cells(r: Int, from: Int, until: Int) {
                        var c = from
                        while (c < until) {
                            val m = s.mergeCovering(r, c)
                            if (m == null) { cell(r, c); c++ } else { val end = minOf(m.c2, until - 1); cell(r, c, m, end); c = end + 1 }
                        }
                    }
                    @Composable fun gridRow(r: Int) {
                        Row(Modifier.fillMaxWidth().then(if (r == r2) Modifier.zIndex(1f) else Modifier)) {
                            val on = if (wholeRows) r in r1..r2 else r == selR
                            // Outline gutter: a bracket along grouped rows and a +/− button on the summary row after each group.
                            if (gutterW > 0.dp) {
                                val grp = rowGroups.firstOrNull { r in it[0]..it[1] }
                                val summary = rowGroups.firstOrNull { it[1] + 1 == r }
                                Box(Modifier.size(gutterW, rowHFor(r)).border(0.5.dp, line).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center) {
                                    if (grp != null) Box(Modifier.width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
                                    if (summary != null) {
                                        val collapsed = (summary[0]..summary[1]).all { it in s.hiddenRows }
                                        Box(Modifier.size(18.dp).border(1.dp, MaterialTheme.colorScheme.outline)
                                            .clickable(onClickLabel = stringResource(if (collapsed) R.string.sheet_expand_group else R.string.sheet_collapse_group)) {
                                                toggleGroup(rows = true, summary[0], summary[1])
                                            }, contentAlignment = Alignment.Center) {
                                            Text(if (collapsed) "+" else "−", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                            Box(Modifier.size(hdrW, rowHFor(r)).border(0.5.dp, line).background(if (wholeRows && on) MaterialTheme.colorScheme.primary else if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .combinedClickable(onClickLabel = selectRowFmt.format((r + 1).toString()), onLongClickLabel = extendLabel,
                                    onLongClick = { if (editing) commit(false); selectRows(if (wholeRows) ancR else selR, r); haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress) }) {
                                    if (editing) commit(false); selectRows(if (shiftHeld) (if (wholeRows) ancR else selR) else r, r); quietly { fr.requestFocus() }
                                }, contentAlignment = Alignment.Center) {
                                Text("${r + 1}", style = MaterialTheme.typography.labelSmall.let { it.copy(fontSize = it.fontSize * zf.coerceAtMost(1.6f)) }, color = if (wholeRows && on) MaterialTheme.colorScheme.onPrimary else Color.Unspecified)
                            }
                            cells(r, 0, fCols)
                            if (fCols > 0) Box(Modifier.width(2.dp).height(rowHFor(r)).background(frozenEdge))
                            scrolled(Modifier.weight(1f), below = r == r2) { a, b -> cells(r, a, b) }
                        }
                    }
                    val gridList = rememberLazyListState()
                    // The selected row stays in view too (Find, Go to, the arrow keys and Enter), under the headers and the frozen rows.
                    LaunchedEffect(selR, s) {
                        if (selR < fRows || !s.rowVisible(selR) || st.wholeCols) return@LaunchedEffect
                        androidx.compose.runtime.snapshotFlow { gridList.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
                        val info = gridList.layoutInfo; val head = info.visibleItemsInfo.firstOrNull { it.key !is Int }?.size ?: 0
                        val first = info.visibleItemsInfo.firstOrNull { it.key is Int }?.key as Int?
                        val row = info.visibleItemsInfo.firstOrNull { it.key == selR }
                        when {
                            row != null && row.offset < head -> gridList.scrollBy((row.offset - head).toFloat())
                            row != null -> (row.offset + row.size - info.viewportEndOffset).let { if (it > 0) gridList.scrollBy(it.toFloat()) }
                            else -> {
                                val at = 1 + (fRows until selR).count { s.rowVisible(it) }   // the headers are item 0
                                val room = if (first != null && selR < first) head else info.viewportEndOffset - with(density) { rowHFor(selR).roundToPx() }
                                gridList.scrollToItem(at, -room)
                            }
                        }
                    }
                    // The grid runs left to right (column A at the left, as in the file), also when the phone is set to a right-to-left
                    // language: it was drawn mirrored, with column A at the right.
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().zoomGestures(zoom, deferred = true).scrollable(hState, androidx.compose.foundation.gestures.Orientation.Horizontal)) {
                    // While the fingers pinch, the grid as drawn is scaled (no cell is laid out again); the sheet is laid out at the
                    // new zoom once, when they lift. Laying out every cell, header and wrapped text at every pinch step lagged on slow phones.
                    LazyColumn(Modifier.fillMaxSize().liveZoom(zoom), state = gridList) {
                        stickyHeader {
                            Column(Modifier.zIndex(2f).background(MaterialTheme.colorScheme.surface)) {
                                // Column outline gutter: +/− on the summary column after each group.
                                if (colGroups.isNotEmpty()) {
                                    @Composable fun colGutter(c: Int) {
                                        if (!s.colVisible(c)) return
                                        val grp = colGroups.firstOrNull { c in it[0]..it[1] }
                                        val summary = colGroups.firstOrNull { it[1] + 1 == c }
                                        Box(Modifier.size(colW(c), 22.dp * zf).border(0.5.dp, line).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center) {
                                            if (grp != null) Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outline))
                                            if (summary != null) {
                                                val collapsed = (summary[0]..summary[1]).all { it in s.hiddenCols }
                                                Box(Modifier.size(18.dp).border(1.dp, MaterialTheme.colorScheme.outline)
                                                    .clickable(onClickLabel = stringResource(if (collapsed) R.string.sheet_expand_group else R.string.sheet_collapse_group)) {
                                                        toggleGroup(rows = false, summary[0], summary[1])
                                                    }, contentAlignment = Alignment.Center) {
                                                    Text(if (collapsed) "+" else "−", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth()) {
                                        Box(Modifier.size(hdrW + gutterW, 22.dp * zf).border(0.5.dp, line).background(MaterialTheme.colorScheme.surfaceContainerHigh))
                                        for (c in 0 until fCols) colGutter(c)
                                        if (fCols > 0) Box(Modifier.width(2.dp).height(22.dp * zf).background(frozenEdge))
                                        scrolled(Modifier.weight(1f)) { a, b -> for (c in a until b) colGutter(c) }
                                    }
                                }
                                Row(Modifier.fillMaxWidth()) {
                                    // The corner selects the whole sheet.
                                    Box(Modifier.size(hdrW + gutterW, headH).border(0.5.dp, line).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable(onClickLabel = selectAllLabel) { if (editing) commit(false); selR = 0; selC = 0; ancR = lastRow; ancC = lastCol; quietly { fr.requestFocus() } }, contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.SelectAll, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    for (c in 0 until fCols) colHead(c)
                                    if (fCols > 0) Box(Modifier.width(2.dp).height(headH).background(frozenEdge))
                                    scrolled(Modifier.weight(1f).onSizeChanged { viewW = it.width }) { a, b -> for (c in a until b) colHead(c) }
                                }
                                for (r in 0 until fRows) if (s.rowVisible(r)) gridRow(r)
                                if (fRows > 0) HorizontalDivider(thickness = 2.dp, color = frozenEdge)
                            }
                        }
                        val bodyRows = (fRows until rows).filter { s.rowVisible(it) }   // rows a filter hides are left out
                        items(bodyRows, key = { it }) { r -> gridRow(r) }
                    }
                    // Pictures (a logo and the like) float over the cells at their anchor cell. They move with the grid and stay
                    // below the column headers and right of the row numbers.
                    if (s.pictures.isNotEmpty()) {
                        val topH = headH + (if (colGroups.isNotEmpty()) 22.dp * zf else 0.dp) +
                            (0 until fRows).filter { s.rowVisible(it) }.fold(0.dp) { a, r -> a + rowHFor(r) } + (if (fRows > 0) 2.dp else 0.dp)
                        val frozenW = (0 until fCols).fold(0.dp) { a, c -> a + colW(c) } + (if (fCols > 0) 2.dp else 0.dp)
                        val leftW = hdrW + gutterW
                        fun rowPx(r: Int) = if (s.rowVisible(r)) with(density) { rowHFor(r).toPx() } else 0f
                        val colPx = (0 until fCols).map { c -> with(density) { colW(c).toPx() } }
                        Box(Modifier.matchParentSize().padding(start = leftW, top = topH).clipToBounds()) {
                            for (p in s.pictures) {
                                // A picture anchored far outside the sheet (row 2 billion) is skipped, not walked to.
                                if (p.row < 0 || p.col < 0 || p.row > s.rows + 1000 || p.col > s.cols + 100) continue
                                val bmp = remember(p) { runCatching { `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(p.bytes, 2400)?.asImageBitmap() }.getOrNull() } ?: continue
                                val emuDp = 160f / 72f / 12700f * zf
                                androidx.compose.foundation.Image(bmp, null, Modifier.size((p.cx.coerceIn(0L, 20_000_000L) * emuDp).dp.safePad(4096.dp), (p.cy.coerceIn(0L, 20_000_000L) * emuDp).dp.safePad(4096.dp)).offset {
                                    val x = if (p.col < fCols) (0 until p.col).sumOf { colPx[it].toDouble() }.toFloat()
                                        else with(density) { frozenW.toPx() } + (xs.getOrElse(p.col - fCols) { xs.last() } - hPos.floatValue)
                                    // Rows scroll in the list: measure from the first body row in view.
                                    // A picture in the frozen rows sits partly under the header strip (a known limit).
                                    val y = if (p.row < fRows) (0 until p.row).sumOf { rowPx(it).toDouble() }.toFloat() - (0 until fRows).sumOf { rowPx(it).toDouble() }.toFloat()
                                    else {
                                        val first = gridList.layoutInfo.visibleItemsInfo.firstOrNull { it.key is Int }
                                        if (first == null) -1e6f else {
                                            val k = first.key as Int
                                            var yy = first.offset.toFloat() - with(density) { topH.toPx() }
                                            // Far from the view: off screen, without walking every row between.
                                            if (kotlin.math.abs(p.row - k) > 2000) -1e6f else {
                                                if (p.row >= k) for (i in k until p.row) yy += rowPx(i) else for (i in p.row until k) yy -= rowPx(i)
                                                yy
                                            }
                                        }
                                    }
                                    IntOffset((x + p.dx.coerceIn(-20_000_000L, 20_000_000L) * emuDp * density.density).coerceIn(-1e6f, 1e6f).roundToInt(), (y + p.dy.coerceIn(-20_000_000L, 20_000_000L) * emuDp * density.density).coerceIn(-1e6f, 1e6f).roundToInt())
                                })
                            }
                        }
                    }
                    ZoomBar(zoom, Modifier.align(Alignment.BottomEnd).padding(12.dp))
                    }
                    }
                    // Deleting a sheet cannot be undone (it also clears the undo history), so it asks first.
                    deletingSheet.takeIf { it >= 0 && it < wb!!.sheets.size }?.let { i ->
                        AlertDialog(onDismissRequest = { deletingSheet = -1 },
                            title = { Text(stringResource(R.string.delete_sheet_title, wb!!.sheets[i].name)) },
                            text = { Text(stringResource(R.string.delete_sheet_body)) },
                            confirmButton = { TextButton(onClick = {
                                deletingSheet = -1
                                if (wb!!.removeSheet(i)) { undo.clear(); redo.clear()
                                    si = wb!!.sheets.indexOfFirst { !it.hidden }.let { if (it >= 0) it else 0 }
                                    wb!!.sheets.getOrNull(si)?.hidden = false; selR = 0; selC = 0; dirty = true }
                            }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.delete)) } },
                            dismissButton = { TextButton(onClick = { deletingSheet = -1 }) { Text(stringResource(R.string.cancel)) } })
                    }
                    // Status: column stats + sheet tabs
                    val nums = if (ancR >= 0) (r1..r2).flatMap { r -> (c1..c2).mapNotNull { c -> s.value(r, c) as? Double } } else (0 until s.rows).mapNotNull { r -> s.value(r, selC) as? Double }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (win.shortH) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Tapping the current sheet's tab opens its menu: rename, duplicate, move, hide, tab colour, delete.
                            // Hidden sheets are left out of the bar; the menu of any visible tab can bring them back.
                            wb!!.sheets.withIndex().filter { !it.value.hidden }.forEach { (i, sh) -> Box {
                                FilterChip(selected = i == si, onClick = { if (i == si) tabMenu = i else { si = i; selR = 0; selC = 0; ancR = -1; ancC = -1 } }, label = { Text(sh.name) },
                                    leadingIcon = if (sh.tabColor != 0) ({ Box(Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(Color(sh.tabColor)).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)) }) else null,
                                    trailingIcon = if (i == si) ({ Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.sheet_options), Modifier.size(18.dp)) }) else null)
                                DropdownMenu(tabMenu == i, { tabMenu = -1 }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { tabMenu = -1; renaming = i })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { tabMenu = -1; if (wb!!.duplicateSheet(i) != null) { si = i + 1; dirty = true } })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_earlier)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) }, enabled = i > 0,
                                        onClick = { tabMenu = -1; if (wb!!.moveSheet(i, -1)) { si = i - 1; dirty = true } })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_later)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, enabled = i < wb!!.sheets.lastIndex,
                                        onClick = { tabMenu = -1; if (wb!!.moveSheet(i, 1)) { si = i + 1; dirty = true } })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.hide_sheet)) }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                        enabled = wb!!.sheets.count { !it.hidden } > 1, onClick = {
                                            tabMenu = -1; sh.hidden = true; dirty = true
                                            si = wb!!.sheets.indexOfFirst { !it.hidden }.coerceAtLeast(0); selR = 0; selC = 0; ancR = -1; ancC = -1 })
                                    wb!!.sheets.withIndex().filter { it.value.hidden }.forEach { (j, hs) ->
                                        DropdownMenuItem(text = { Text(stringResource(R.string.unhide_x, hs.name)) }, leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                                            onClick = { tabMenu = -1; hs.hidden = false; si = j; selR = 0; selC = 0; ancR = -1; ancC = -1; dirty = true })
                                    }
                                    FlowRow(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), maxItemsInEachRow = 5) {   // 48dp each; one line of nine did not fit a phone
                                        (listOf(0) + TextColors).forEach { argb ->
                                            ColourSwatch(argb, if (argb == 0) stringResource(R.string.auto) else colourName(argb), sh.tabColor == argb, stringResource(R.string.fill_colour),
                                                { sh.tabColor = argb; dirty = true }, size = 32.dp) {
                                                if (argb == 0) Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, enabled = wb!!.sheets.size > 1, onClick = {
                                        tabMenu = -1; deletingSheet = i })
                                }
                            } }
                            ExIconButton(onClick = {
                                var k = wb!!.sheets.size + 1; while (!wb!!.nameOk("Sheet$k")) k++
                                wb!!.addSheet(Sheet("Sheet$k")); si = wb!!.sheets.lastIndex; dirty = true
                            }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_sheet)) }
                        }
                        // A line and a gap after the tabs: a tab cut at the edge ran into the text ("Running totalA3:C7").
                        if (nums.isNotEmpty() || s.filter != null) VerticalDivider(Modifier.padding(horizontal = 10.dp).height(24.dp))
                        s.filter?.let { f -> val total = (f.row + 1 until s.rows).count(); val shownN = (f.row + 1 until s.rows).count { s.rowVisible(it) }
                            if (shownN < total) Text(stringResource(R.string.rows_shown, shownN, total), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                        if (nums.isNotEmpty()) Text(if (ancR >= 0) stringResource(R.string.range_stats, refName(r1, c1) + ":" + refName(r2, c2), nums.size, fmt(nums.sum()), fmt(nums.average())) else stringResource(R.string.col_stats, colName(selC), nums.size, fmt(nums.sum()), fmt(nums.average())), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)   // ends in … so the tabs keep room
                    }
                }
            }
        }
    }

    if (showCharts) sheet?.let { sh -> ChartsSheet(sh, { dirty = true }, { showCharts = false }) }
    if (showCond) sheet?.let { sh ->
        // A range selection is used as is; a single cell suggests its column's data (below the header row).
        val start = if (header && sh.rows > 1) 1 else 0
        val initial = if (ancR >= 0 && (r1 != r2 || c1 != c2)) refName(r1, c1) + ":" + refName(r2, c2)
            else refName(start, selC) + ":" + refName(maxOf(start, sh.rows - 1), selC)
        CondFormatSheet(sh, initial, beforeChange = { push() }, onChanged = { dirty = true }, onDismiss = { showCond = false })
    }
    if (showValid) sheet?.let { sh ->
        val start = if (header && sh.rows > 1) 1 else 0
        val initial = if (ancR >= 0 && (r1 != r2 || c1 != c2)) refName(r1, c1) + ":" + refName(r2, c2)
            else refName(start, selC) + ":" + refName(maxOf(start, sh.rows - 1, start + 99), selC)
        ValidationSheet(sh, initial, beforeChange = { push() }, onChanged = { dirty = true }, onDismiss = { showValid = false })
    }
    filterCol?.let { c -> sheet?.let { sh -> FilterSheet(sh, c, { dirty = true }) { filterCol = null } } }
    if (showGoTo) sheet?.let { sh ->
        GoToDialog(sh.name, refName(selR, selC), wb?.names ?: emptyMap(), onDismiss = { showGoTo = false },
            onGo = { q ->
                val target = resolveGoTo(q, wb?.names ?: emptyMap())
                val idx = if (target?.sheet == null) si else wb?.sheets?.indexOfFirst { it.name.equals(target.sheet, ignoreCase = true) } ?: -1
                if (target == null || idx < 0) false else {
                    wb!!.sheets[idx].hidden = false   // going to a hidden sheet brings its tab back
                    si = idx; selR = target.r1; selC = target.c1
                    if (target.r1 != target.r2 || target.c1 != target.c2) { ancR = target.r2; ancC = target.c2 } else { ancR = -1; ancC = -1 }
                    showGoTo = false; quietly { fr.requestFocus() }
                    true
                }
            },
            onName = { q ->
                val range = if (ancR >= 0) refName(r1, c1) + ":" + refName(r2, c2) else refName(selR, selC)
                wb?.names?.put(q.trim(), sheetRefName(sh.name) + "!" + range); dirty = true; showGoTo = false
            })
    }
    commentCell?.let { (cr, cc) -> sheet?.let { sh -> CommentDialog(st, sh, cr, cc) } }
    customFmtText?.let { initial -> sheet?.let { sh -> CustomFormatDialog(st, sh, initial) } }
    if (showRowHeight) sheet?.let { sh -> RowHeightDialog(st, sh) }
    if (showPivot) sheet?.let { sh ->
        // Fields from the selection's header row (or the used range's first row); result goes to a new sheet.
        val pr1 = if (ancR >= 0) r1 else 0; val pc1 = if (ancR >= 0) c1 else 0
        val pr2 = if (ancR >= 0) r2 else maxOf(0, sh.rows - 1); val pc2 = if (ancR >= 0) c2 else maxOf(0, sh.cols - 1)
        PivotDialog(sh, pr1, pc1, pr2, pc2, nameOk = { wb?.nameOk(it) == true }, onDismiss = { showPivot = false }) { out ->
            val w = wb ?: return@PivotDialog
            w.addSheet(out); si = w.sheets.lastIndex; selR = 0; selC = 0; ancR = -1; ancC = -1; dirty = true
        }
    }
    if (showTextCols) sheet?.let { sh ->
        TextToColumnsDialog(colName(c1), onDismiss = { showTextCols = false }) { delim ->
            if (!blocked()) { push(); val from = if (ancR >= 0) r1 else 0; val to = if (ancR >= 0) r2 else maxOf(0, sh.rows - 1)
                if (textToColumns(sh, from, c1, to, delim) > 1) dirty = true }
        }
    }
    if (showMultiSort) sheet?.let { sh ->
        val headerRow = if (header) 0 else -1
        MultiSortDialog(selC, colCount = maxOf(sh.cols, selC + 1), labelOf = { c -> val h = if (headerRow == 0) sh.display(0, c) else ""; if (h.isBlank()) colName(c) else colName(c) + " · " + h },
            onDismiss = { showMultiSort = false }) { keys ->
            if (keys.isNotEmpty() && !blocked()) { push(); if (sortRowsBy(sh, keys, header)) dirty = true }
        }
    }
    if (renaming >= 0) wb?.sheets?.getOrNull(renaming)?.let { sh -> RenameSheetDialog(st, sh) }
    if (showName) {
        var name by remember { mutableStateOf(suggested ?: ctx.getString(R.string.name_spreadsheet)) }; var ext by remember { mutableIntStateOf(0) }
        AlertDialog(onDismissRequest = { showName = false; nameAfter = null }, title = { Text(stringResource(R.string.save_spreadsheet)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.file_name)) }); ConnectedChoice(listOf(".xlsx", ".ods", ".csv"), ext, { ext = it }); if (ext == 2) Text(stringResource(R.string.csv_keeps_values), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } },   // .csv said nothing of what it drops
            confirmButton = { ExTextButton(enabled = name.isNotBlank(), onClick = {
                val fname = name.trim().replace('/', '-') + listOf(".xlsx", ".ods", ".csv")[ext]; showName = false
                wb!!.active = si
                scope.launch {
                    // A failed write (full storage, a name the folder refuses) keeps the work and says so; it stopped the app.
                    withContext(Dispatchers.IO) { runCatching { ctx.saveToLibrary(fname) { Formats.writeSheet(wb!!, fname, it) } } }
                        .onSuccess { docUri = it; Stamps.land(ctx, R.string.stamp_saved); dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(R.string.saved_to_folder, APP_FOLDER)); nameAfter?.invoke(); nameAfter = null }
                        .onFailure { toast(ctx.getString(R.string.save_failed_try_again)) }
                }
            }) { Text(stringResource(R.string.save)) } }, dismissButton = { ExTextButton(onClick = { showName = false; nameAfter = null }) { Text(stringResource(R.string.cancel)) } })
    }
    lossWarning?.let { l ->
        SaveLossDialog(l,
            onSaveCopy = { lossWarning = null; xlsxOut.launch(title.substringBeforeLast('.') + ".xlsx") },
            onSaveAnyway = { lossWarning = null; lossAccepted = true; save(lossAfter) },
            onDismiss = { lossWarning = null })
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
            scope.launch { runCatching { withContext(Dispatchers.IO) { f.inputStream().use { Formats.readSheet(it, "xlsx") } } }.onSuccess { wb = it; si = 0; dirty = true } }
        }, onDiscard = { draft = null; Drafts.clear(ctx, draftKey) })
    }
}

/** WCAG contrast ratio of two colours (1 to 21). */
internal fun contrast(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) }

/**
 * A cell's text colour: the file's own colour where it reads on [behind], else dark or light ink by the background's lightness
 * ([theme] on the plain grid, so it follows light and dark mode).
 */
internal fun cellInk(argb: Int, behind: Color, plainGrid: Boolean, theme: Color): Color {
    val auto = if (plainGrid && contrast(theme, behind) >= 3f) theme else if (behind.luminance() > 0.4f) Color(0xFF1B1B1F) else Color.White
    if (argb == 0) return auto
    val own = Color(argb)
    return if (contrast(own, behind) >= 2.2f) own else auto
}

/**
 * A cell border's colour on [behind]: the file's own where it shows (2:1), else a lighter tone of it on a dark cell, so a dark blue line
 * stays blue. Automatic and black borders take [auto] on the dark grid (black could not be seen there) and black on a light fill.
 */
internal fun cellLine(argb: Int, behind: Color, auto: Color): Color {
    val own = Color(argb)
    return when {
        argb != 0 && (behind.luminance() > 0.4f || contrast(own, behind) >= 2f) -> own
        argb != 0 && maxOf(own.red, own.green, own.blue) >= 0.2f -> androidx.compose.ui.graphics.lerp(own, Color.White, 0.45f)
        contrast(auto, behind) >= 2f -> auto
        else -> if (behind.luminance() > 0.4f) Color(0xFF1B1B1F) else Color.White
    }
}

/** [c] where it reads on [behind] (3:1), else a lighter tone of it for a dark cell: Excel's dark red was 2.7:1 on the dark grid. */
internal fun readable(c: Color, behind: Color): Color =
    if (contrast(c, behind) >= 3f) c else androidx.compose.ui.graphics.lerp(c, Color.White, 0.45f)

/** The clip of a grid row whose last selected cell has the fill handle: open below, where half of the handle is. */
private val HandleRoom = object : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height + with(density) { 8.dp.toPx() }))
}

/** Dp per character of column width (Excel's default 8.43 characters is about the default 104 dp column). */
private const val CHAR_DP = 12.3f

/**
 * The last column that a text in ([r], [c]) may show over: the run of empty cells after it (no value, not merged), as Excel
 * lets a long text continue over its empty neighbours. [c] itself when the next cell has a value. Looks at most 30 columns on.
 */
/** The tallest wrapped text in row [r], in pixels, as [heightOf] measures it; 0 when the row has its own height or no wrapped text.
 *  Merged cells and turned text do not count, as in Excel's auto-fit. */
internal fun wrapRowHeight(s: Sheet, r: Int, cols: Int, textOf: (Int) -> String, heightOf: (Int, String) -> Float): Float {
    if (s.rowHeights[r] != null) return 0f
    var h = 0f
    for (c in 0 until cols) {
        if (s.raw(r, c).isEmpty() || !s.colVisible(c) || s.mergeCovering(r, c) != null) continue
        val f = s.lookOf(r, c)
        if (!f.wrap || f.rotation != 0) continue
        val t = textOf(c)
        if (t.isNotEmpty()) h = maxOf(h, heightOf(c, t))
    }
    return h
}

internal fun textSpill(s: Sheet, r: Int, c: Int, cols: Int): Int {
    var k = c + 1
    while (k < cols && k <= c + 30 && s.raw(r, k).isEmpty() && s.mergeCovering(r, k) == null) k++
    return k - 1
}

/** Contiguous outline groups in [map] (index → level, level > 0) as [start, end, maxLevel] runs. */
internal fun outlineRuns(map: Map<Int, Int>): List<IntArray> {
    val idx = map.entries.filter { it.value > 0 }.map { it.key }.sorted()
    if (idx.isEmpty()) return emptyList()
    val out = ArrayList<IntArray>()
    var start = idx.first(); var prev = idx.first(); var level = map[prev] ?: 1
    for (i in idx.drop(1)) {
        if (i == prev + 1) { prev = i; level = maxOf(level, map[i] ?: 1) }
        else { out += intArrayOf(start, prev, level); start = i; prev = i; level = map[i] ?: 1 }
    }
    out += intArrayOf(start, prev, level)
    return out
}
