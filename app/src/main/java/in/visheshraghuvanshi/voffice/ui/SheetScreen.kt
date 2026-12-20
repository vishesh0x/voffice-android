package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.scrollable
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
    val snack = remember { SnackbarHostState() }
    var wb by remember(uri) { mutableStateOf<Workbook?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var si by remember(uri) { mutableIntStateOf(0) }
    var selR by remember(uri) { mutableIntStateOf(0) }
    var selC by remember(uri) { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var docUri by remember(uri) { mutableStateOf(uri) }
    var suggested by remember(uri) { mutableStateOf<String?>(null) }
    var dirty by remember(uri) { mutableStateOf(false) }
    val draftKey = remember(uri) { Drafts.key(uri, "xlsx") }
    var draft by remember(uri) { mutableStateOf<java.io.File?>(null) }
    var header by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var showName by remember { mutableStateOf(false) }
    var showDiscard by remember { mutableStateOf(false) }
    var showCharts by remember { mutableStateOf(false) }
    var showCond by remember { mutableStateOf(false) }
    var showValid by remember { mutableStateOf(false) }
    var showGoTo by remember { mutableStateOf(false) }
    var showFormulaBar by remember { mutableStateOf(true) }
    var showTextCols by remember { mutableStateOf(false) }
    var showMultiSort by remember { mutableStateOf(false) }
    var showPivot by remember { mutableStateOf(false) }
    var showRowHeight by remember { mutableStateOf(false) }
    var customFmtText by remember { mutableStateOf<String?>(null) }
    var borderMenu by remember { mutableStateOf(false) }
    var borderStyle by remember { mutableIntStateOf(1) }
    var rotateMenu by remember { mutableStateOf(false) }
    var valignMenu by remember { mutableStateOf(false) }
    // Fill-handle drag: the preview corner (row, col) while dragging, and the drag distance in pixels.
    var fillPreview by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var fillDragX by remember { mutableFloatStateOf(0f) }
    var fillDragY by remember { mutableFloatStateOf(0f) }
    var commentCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var painter by remember { mutableStateOf<CellFmt?>(null) }   // format painter: the look waiting for a cell to land on
    var fmtScope by remember { mutableIntStateOf(0) }
    var numMenu by remember { mutableStateOf(false) }
    var fillMenu by remember { mutableStateOf(false) }
    var inkMenu by remember { mutableStateOf(false) }
    val zoom = remember(uri) { ViewZoom(0.5f, 2.5f) }
    KeepScreenOn()
    var showFind by remember { mutableStateOf(false) }
    var tabMenu by remember { mutableIntStateOf(-1) }
    var renaming by remember { mutableIntStateOf(-1) }
    val undo = remember(uri) { mutableStateListOf<Pair<Int, SheetSnap>>() }
    val redo = remember(uri) { mutableStateListOf<Pair<Int, SheetSnap>>() }
    // Range selection: the anchor is the other corner (-1 = just the selected cell). Shift + arrows or Shift + click extend it.
    var ancR by remember(uri) { mutableIntStateOf(-1) }
    var ancC by remember(uri) { mutableIntStateOf(-1) }
    var shiftHeld by remember { mutableStateOf(false) }
    var clip by remember { mutableStateOf<SheetClip.Block?>(null) }
    var editSel by remember { mutableStateOf(TextRange(0)) }
    val fbr = remember { FocusRequester() }
    var filterCol by remember { mutableStateOf<Int?>(null) }
    val selectCellFmt = stringResource(R.string.select_cell)
    val selectRowFmt = stringResource(R.string.select_row)
    val extendLabel = stringResource(R.string.extend_selection)
    val selectAllLabel = stringResource(R.string.select_all)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var sourceName by remember { mutableStateOf<String?>(null) }
    val title = remember(docUri, sourceName) { docUri?.let { ctx.queryMeta(it).name } ?: sourceName ?: ctx.getString(R.string.name_untitled) + ".xlsx" }
    val fr = remember { FocusRequester() }
    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }

    // A password-protected .xlsx: the password the user typed (null until then), and whether the dialog asks (false) or asks again (true).
    var password by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf<Boolean?>(null) }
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
            }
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
    LaunchedEffect(selR, selC, si, sheet, sheet?.raw(selR, selC)) { if (!editing) { edit = sheet?.raw(selR, selC) ?: ""; editSel = TextRange(edit.length) } }
    val r1 = if (ancR < 0) selR else minOf(selR, ancR); val r2 = if (ancR < 0) selR else maxOf(selR, ancR)
    val c1 = if (ancC < 0) selC else minOf(selC, ancC); val c2 = if (ancC < 0) selC else maxOf(selC, ancC)
    // Whole rows / columns: a range that spans every used column (or row) of the sheet, picked with the row or column headers.
    val lastRow = maxOf(1, sheet?.rows ?: 1) - 1; val lastCol = maxOf(1, sheet?.cols ?: 1) - 1
    val wholeCols = ancR >= 0 && r1 == 0 && r2 >= lastRow && !(c1 == 0 && c2 >= lastCol && lastRow == 0)
    val wholeRows = ancC >= 0 && c1 == 0 && c2 >= lastCol && !wholeCols
    /** Selects columns [a]..[b] (b = the active one) top to bottom. */
    fun selectCols(a: Int, b: Int) { selR = 0; selC = b; ancR = lastRow; ancC = a }
    fun selectRows(a: Int, b: Int) { selC = 0; selR = b; ancC = lastCol; ancR = a }

    fun push() { sheet?.let { undo.add(si to it.snapshot()); SheetSnap.trim(undo); redo.clear() } }
    fun undoStep() { undo.removeLastOrNull()?.let { (i, snap) -> wb?.sheets?.getOrNull(i)?.let { sh -> redo.add(i to sh.snapshot()); SheetSnap.trim(redo); sh.restore(snap); dirty = true } } }
    fun redoStep() { redo.removeLastOrNull()?.let { (i, snap) -> wb?.sheets?.getOrNull(i)?.let { sh -> undo.add(i to sh.snapshot()); SheetSnap.trim(undo); sh.restore(snap); dirty = true } } }
    /** A protected sheet refuses edits (the toggle is in the overflow menu); true when the edit must not go ahead. */
    fun blocked(): Boolean {
        if (sheet?.sheetProtected != true) return false
        toast(ctx.getString(R.string.protect) + " ✓"); editing = false; return true
    }
    /** A locked cell on a protected sheet refuses edits; unlocked cells on it stay editable. True = refused. */
    fun blockedEdit(r: Int, c: Int): Boolean {
        if (sheet?.sheetProtected != true || !sheet.isLocked(r, c)) return false
        toast(ctx.getString(R.string.sheet_cell_locked)); editing = false; return true
    }
    fun blockedRect(ra: Int, ca: Int, rb: Int, cb: Int): Boolean {
        val s = sheet ?: return true
        if (!s.sheetProtected) return false
        for (r in ra..rb) for (c in ca..cb) if (s.isLocked(r, c)) return blockedEdit(r, c)
        return false
    }
    fun blockedRange(): Boolean = blockedRect(r1, c1, r2, c2)
    val clipboard = remember { ctx.getSystemService(android.content.ClipboardManager::class.java) }
    fun copyCells(): Boolean {
        val s = sheet ?: return false
        clip = SheetClip.copy(s, r1, c1, r2, c2)
        quietly { clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(title, clip!!.text)) }
        return true
    }
    fun pasteCells() {
        val s = sheet ?: return
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull() ?: clip?.text ?: return
        val lines = text.trimEnd('\n').split('\n')
        if (blockedRect(r1, c1, r1 + lines.size - 1, c1 + (lines.maxOfOrNull { it.count { ch -> ch == '\t' } } ?: 0))) return
        push()
        val (h, w) = SheetClip.paste(s, r1, c1, text, clip)
        if (h > 0 && w > 0) { selR = r1; selC = c1; if (h > 1 || w > 1) { ancR = r1 + h - 1; ancC = c1 + w - 1 } else { ancR = -1; ancC = -1 } }
        dirty = true
    }
    fun clearCells() { if (blockedRange()) return; sheet?.let { push(); SheetClip.clear(it, r1, c1, r2, c2); dirty = true } }
    fun cutCells() { if (copyCells()) clearCells() }
    /** Paste special: 0 values only, 1 transposed, 2 formats only. */
    fun pasteSpecial(mode: Int) {
        val s = sheet ?: return; if (blockedRange()) return
        val text = runCatching { clipboard?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull() ?: clip?.text ?: return
        push()
        val size = when (mode) {
            0 -> SheetClip.pasteValues(s, r1, c1, text, clip)
            1 -> SheetClip.pasteTransposed(s, r1, c1, text, clip)
            else -> if (SheetClip.pasteFormats(s, r1, c1, text, clip)) (clip!!.raw.size to (clip!!.raw.maxOfOrNull { it.size } ?: 0)) else (0 to 0)
        }
        if (size.first > 0 && size.second > 0) {
            selR = r1; selC = c1
            if (size.first > 1 || size.second > 1) { ancR = r1 + size.first - 1; ancC = c1 + size.second - 1 } else { ancR = -1; ancC = -1 }
            dirty = true
        }
    }
    /** Flash fill: infer the pattern from examples typed in the selected column against its neighbour, fill the blanks. */
    fun flashFill() {
        val s = sheet ?: return
        val target = selC
        val firstRow = if (header) 1 else 0
        fun examples(src: Int) = (firstRow until s.rows).filter { s.raw(it, target).isNotEmpty() && !s.raw(it, target).startsWith("=") && s.shown(it, src).isNotEmpty() }
            .map { s.shown(it, src) to s.raw(it, target) }
        val srcCol = listOf(target - 1, target + 1).filter { it >= 0 }.maxByOrNull { examples(it).size } ?: return
        val ex = examples(srcCol)
        val fillRows = (firstRow until s.rows).filter { s.raw(it, target).isEmpty() && s.shown(it, srcCol).isNotEmpty() && !(s.sheetProtected && s.isLocked(it, target)) }
        val filled = if (ex.isEmpty() || fillRows.isEmpty()) null else
            runCatching { documents.core.flashFill(ex.map { listOf(it.first) }, ex.map { it.second }, fillRows.map { listOf(s.shown(it, srcCol)) }) }
                .getOrNull()?.map { it.ifBlank { null } } ?: flashFillInfer(ex, fillRows.map { s.shown(it, srcCol) })
        if (filled == null || filled.all { it == null }) { toast(ctx.getString(R.string.sheet_flash_none)); return }
        push(); var n = 0
        fillRows.forEachIndexed { i, r -> filled[i]?.let { s.set(r, target, it); n++ } }
        if (n > 0) { dirty = true; toast(ctx.getString(R.string.sheet_flash_done, n)) }
    }
    /** Sparkline from the selection: a row of data puts it below, a column to the right, a block one per row at its right. */
    fun insertSparkline(kind: Int) {
        val s = sheet ?: return; if (blocked()) return
        val specs = when {
            ancR < 0 -> if (selC == 0) emptyList() else listOf(SparklineSpec(selR, selC, kind, selR, 0, selR, selC - 1, 0, true))
            r1 == r2 -> listOf(SparklineSpec(r2 + 1, c1, kind, r1, c1, r2, c2, 0, true))
            c1 == c2 -> listOf(SparklineSpec(r1, c2 + 1, kind, r1, c1, r2, c2, 0, true))
            else -> (r1..r2).map { r -> SparklineSpec(r, c2 + 1, kind, r, c1, r, c2, 0, true) }
        }
        if (specs.isEmpty()) return
        push()
        s.sparklines.removeAll { old -> specs.any { it.r == old.r && it.c == old.c } }
        s.sparklines.addAll(specs); dirty = true
    }
    /** Groups / ungroups the selected rows or columns (outline level up / down, capped at 7 as in Excel). */
    fun groupSelection(rows: Boolean, ungroup: Boolean) {
        val s = sheet ?: return; if (blocked()) return
        push()
        val map = if (rows) s.rowOutline else s.colOutline
        for (i in if (rows) r1..r2 else c1..c2) {
            val next = (map[i] ?: 0) + if (ungroup) -1 else 1
            if (next <= 0) map.remove(i) else map[i] = next.coerceAtMost(7)
        }
        dirty = true
    }
    /** Collapses or expands an outline group by hiding / showing its rows (or columns). View state: allowed when protected. */
    fun toggleGroup(rows: Boolean, start: Int, end: Int) {
        val s = sheet ?: return
        val hidden = if (rows) s.hiddenRows else s.hiddenCols
        val collapsed = (start..end).all { it in hidden }
        push()
        if (rows) s.setRowsHidden(start, end, !collapsed) else s.setColsHidden(start, end, !collapsed)
        dirty = true
    }
    // The cell menu (cut, copy, paste, clear, rows and columns): a right-click, or a long press on a cell that is already selected.
    var cellMenu by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    fun printSheet() {
        val s = sheet ?: return
        toast(ctx.getString(R.string.print_preparing))
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { Printing.render(ctx, title) { SheetRender.exportPdf(s, it) } }.getOrNull() }
            if (f != null) Printing.pdf(ctx, f, title) else toast(ctx.getString(R.string.cant_print))
        }
    }
    fun commit(moveDown: Boolean = true) {
        val s = sheet ?: return
        if (s.raw(selR, selC) != edit) {
            if (blockedEdit(selR, selC)) { edit = s.raw(selR, selC); return }
            // An entry the cell's validation refuses is not taken: the message says what the cell accepts and editing goes on.
            s.refusal(selR, selC, edit)?.let { v -> toast(refusalMessage(ctx, s, v)); return }
            // A list choice typed in another case is stored as the list has it.
            val typed = s.validationFor(selR, selC)?.takeIf { it.kind == `in`.visheshraghuvanshi.voffice.office.Validation.LIST }
                ?.let { v -> s.choices(v).firstOrNull { it.equals(edit.trim(), ignoreCase = true) } } ?: edit
            push(); s.set(selR, selC, typed); dirty = true
        }
        editing = false; if (moveDown) { selR += 1; while (!s.rowVisible(selR)) selR += 1 }
    }
    // A save over the file that would drop content (pivot tables, macros ...) asks first; after "Save anyway" it does not ask again.
    var lossWarning by remember { mutableStateOf<List<documents.core.SaveLoss>?>(null) }
    var lossAccepted by remember(uri) { mutableStateOf(false) }
    var lossAfter by remember { mutableStateOf<() -> Unit>({}) }
    fun save(after: () -> Unit = {}) {
        val w = wb ?: return; val t = docUri
        if (t == null) { showName = true; return }
        scope.launch {
            val r = withContext(Dispatchers.IO) { ctx.writeBackChecked(t, allowLoss = lossAccepted) { os -> Formats.writeSheet(w, ctx.queryMeta(t).name, os) } }
            if (r is WriteBack.WouldLose) { lossAfter = after; lossWarning = r.losses; return@launch }
            val ok = r == WriteBack.Saved
            val ext = ctx.queryMeta(t).name.substringAfterLast('.', "").lowercase()
            val extras = w.sheets.any { it.charts.isNotEmpty() || it.fmts.isNotEmpty() }
            if (ok) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm); dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(if (extras && ext != "xlsx") R.string.saved_xlsx_only else R.string.saved)); after() } else toast(ctx.getString(R.string.read_only_use_copy))
        }
    }
    val xlsxOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { dst ->
        val w = wb; if (dst != null && w != null) scope.exportFile(ctx, dst, ctx.getString(R.string.saved), ::toast) { Formats.writeSheet(w, "export.xlsx", it) }
    }
    val csvOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { dst ->
        val s = sheet; if (dst != null && s != null) scope.exportFile(ctx, dst, ctx.getString(R.string.csv_exported), ::toast) { Formats.writeSheet(Workbook(mutableListOf(s)), "export.csv", it) }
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
                if (e.key == Key.Escape) { editing = false; edit = sheet?.raw(selR, selC) ?: ""; quietly { fr.requestFocus() }; return@onPreviewKeyEvent true }
                return@onPreviewKeyEvent false
            }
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
            TopAppBar(
                navigationIcon = { ExIconButton(onClick = { if (dirty) showDiscard = true else onBack() }) { Icon(if (closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon) R.string.close else R.string.back)) } },
                title = { Text((if (dirty) "● " else "") + title, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName()) },
                actions = {
                    ExIconButton(onClick = { undoStep() }, enabled = undo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                    if (!win.compact || redo.isNotEmpty()) ExIconButton(onClick = { redoStep() }, enabled = redo.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.redo)) }
                    SaveAction(dirty || docUri == null, wb != null) { save() }
                    Box {
                        ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.insert_row_above)) }, leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, onClick = { menu = false; sheet?.let { push(); it.insertRow(selR); dirty = true } })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.delete_row)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; sheet?.let { push(); if (wholeRows) { for (r in r2 downTo r1) it.deleteRow(r); selR = r1; ancR = -1; ancC = -1 } else it.deleteRow(selR); dirty = true } })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.insert_column_left)) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; sheet?.let { push(); it.insertCol(selC); dirty = true } })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.delete_column)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; sheet?.let { push(); if (wholeCols) { for (c in c2 downTo c1) it.deleteCol(c); selC = c1; ancR = -1; ancC = -1 } else it.deleteCol(selC); dirty = true } })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sort_column_a_z)) }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) }, onClick = { menu = false; sheet?.let { push(); it.sortBy(selC, true, header); dirty = true } })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sort_column_z_a)) }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) }, onClick = { menu = false; sheet?.let { push(); it.sortBy(selC, false, header); dirty = true } })
                            DropdownMenuItem(text = { Text(stringResource(R.string.row_1_header) + if (header) " ✓" else "") }, leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) }, onClick = { header = !header })
                            DropdownMenuItem(text = { Text(stringResource(R.string.find_replace)) }, leadingIcon = { Icon(Icons.Rounded.FindReplace, null) }, onClick = { menu = false; showFind = true })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.charts_2)) }, leadingIcon = { Icon(Icons.Rounded.BarChart, null) }, onClick = { menu = false; showCharts = true })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.conditional_formatting)) }, leadingIcon = { Icon(Icons.Rounded.FormatColorFill, null) }, onClick = { menu = false; showCond = true })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.data_validation)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Rule, null) }, onClick = { menu = false; showValid = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.sheet_flash_fill)) }, leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null) }, onClick = { menu = false; flashFill() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.sheet_pivot)) }, leadingIcon = { Icon(Icons.Rounded.TableChart, null) }, onClick = { menu = false; showPivot = true })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_spark_line)) }, leadingIcon = { Icon(Icons.Rounded.BarChart, null) }, onClick = { menu = false; insertSparkline(0) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_spark_column)) }, leadingIcon = { Icon(Icons.Rounded.BarChart, null) }, onClick = { menu = false; insertSparkline(1) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_spark_winloss)) }, leadingIcon = { Icon(Icons.Rounded.BarChart, null) }, onClick = { menu = false; insertSparkline(2) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_row_height)) }, leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, onClick = { menu = false; showRowHeight = true })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_group_rows)) }, leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, onClick = { menu = false; groupSelection(rows = true, ungroup = false) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_ungroup_rows)) }, leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, onClick = { menu = false; groupSelection(rows = true, ungroup = true) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_group_cols)) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; groupSelection(rows = false, ungroup = false) })
                            DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sheet_ungroup_cols)) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; groupSelection(rows = false, ungroup = true) })
                            HorizontalDivider()
                            // View and sheet state. Labels without an existing string resource are short literals, noted for the strings owner.
                            sheet?.let { sh ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.table_lines) + if (sh.showGridlines) " ✓" else "") }, leadingIcon = { Icon(Icons.Rounded.GridOn, null) }, onClick = { sh.showGridlines = !sh.showGridlines; dirty = true })
                                DropdownMenuItem(text = { Text(stringResource(R.string.value_or_formula) + if (showFormulaBar) " ✓" else "") }, leadingIcon = { Icon(Icons.Rounded.Functions, null) }, onClick = { showFormulaBar = !showFormulaBar })
                                DropdownMenuItem(text = { Text("Hide row " + (r1 + 1) + if (r2 > r1) "–" + (r2 + 1) else "") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = {
                                    menu = false; push(); sh.setRowsHidden(r1, r2, true)
                                    var nr = r2 + 1; while (!sh.rowVisible(nr)) nr++; selR = nr; ancR = -1; ancC = -1; dirty = true })
                                DropdownMenuItem(text = { Text("Hide column " + colName(c1) + if (c2 > c1) "–" + colName(c2) else "") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = {
                                    menu = false; push(); sh.setColsHidden(c1, c2, true)
                                    var nc = c2 + 1; while (!sh.colVisible(nc)) nc++; selC = nc; ancR = -1; ancC = -1; dirty = true })
                                if (sh.hiddenRows.isNotEmpty() || sh.hiddenCols.isNotEmpty())
                                    DropdownMenuItem(text = { Text("Unhide all rows/columns") }, leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, onClick = { menu = false; push(); sh.hiddenRows.clear(); sh.hiddenCols.clear(); dirty = true })
                                DropdownMenuItem(text = { Text(stringResource(if (sh.sheetProtected) R.string.unlock else R.string.protect)) }, leadingIcon = { Icon(if (sh.sheetProtected) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) }, onClick = { menu = false; sh.sheetProtected = !sh.sheetProtected; dirty = true })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.remove_x, stringResource(R.string.duplicate).lowercase()) + "s") }, leadingIcon = { Icon(Icons.Rounded.FilterAlt, null) }, onClick = {
                                    menu = false; push()
                                    val (dr1, dc1, dr2, dc2) = if (ancR >= 0) listOf(r1, c1, r2, c2) else listOf(0, 0, maxOf(0, sh.rows - 1), maxOf(0, sh.cols - 1))
                                    val n = removeDuplicates(sh, dr1, dc1, dr2, dc2, header)
                                    if (n >= 0) { dirty = true; toast(ctx.resources.getQuantityString(R.plurals.files_removed, n, n)) } else toast(ctx.getString(R.string.unmerge_cells)) })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.split) + " → " + stringResource(R.string.columns).lowercase()) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; showTextCols = true })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.sort_by) + " " + stringResource(R.string.columns).lowercase() + "…") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) }, onClick = { menu = false; showMultiSort = true })
                                DropdownMenuItem(text = { Text(stringResource(if (sh.commentAt(selR, selC).isEmpty()) R.string.add_comment else R.string.edit_comment)) }, leadingIcon = { Icon(Icons.Rounded.AddComment, null) }, onClick = { menu = false; commentCell = selR to selC })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.paste) + " " + stringResource(R.string.cond_value).lowercase()) }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) }, onClick = { menu = false; pasteSpecial(0) })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.paste) + " ⇄") }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) }, onClick = { menu = false; pasteSpecial(1) })
                                DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.paste_formatting)) }, leadingIcon = { Icon(Icons.Rounded.FormatPaint, null) }, onClick = { menu = false; pasteSpecial(2) })
                            }
                            sheet?.let { sh ->
                                if (sh.filter != null) DropdownMenuItem(text = { Text(stringResource(R.string.remove_filter)) }, leadingIcon = { Icon(Icons.Rounded.FilterAltOff, null) }, onClick = { menu = false; sh.filter = null; dirty = true })
                                else DropdownMenuItem(text = { Text(stringResource(R.string.filter)) }, leadingIcon = { Icon(Icons.Rounded.FilterAlt, null) }, onClick = {
                                    menu = false
                                    // Header row: the selected row (or the top of the selected range); columns: the selected range, else every used column.
                                    sh.filter = AutoFilter(r1, if (ancR >= 0) c1 else 0, if (ancR >= 0) c2 else maxOf(0, sh.cols - 1)); dirty = true
                                })
                            }
                            sheet?.let { sh ->
                                if (sh.mergeCovering(selR, selC) != null) DropdownMenuItem(text = { Text(stringResource(R.string.unmerge_cells)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CallSplit, null) }, onClick = { menu = false; push(); sh.unmerge(selR, selC); dirty = true })
                                else if (ancR >= 0 && (r1 != r2 || c1 != c2)) DropdownMenuItem(text = { Text(stringResource(R.string.merge_cells)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CallMerge, null) }, onClick = {
                                    menu = false; push(); sh.merge(r1, c1, r2, c2); selR = r1; selC = c1; ancR = -1; ancC = -1; dirty = true
                                })
                            }
                            sheet?.let { sh ->
                                if (sh.freezeRows > 0 || sh.freezeCols > 0) DropdownMenuItem(text = { Text(stringResource(R.string.unfreeze)) }, leadingIcon = { Icon(Icons.Rounded.LockOpen, null) }, onClick = { menu = false; sh.freezeRows = 0; sh.freezeCols = 0; dirty = true })
                                else {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.freeze_top_row)) }, leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) }, onClick = { menu = false; sh.freezeRows = 1; dirty = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.freeze_first_column)) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; sh.freezeCols = 1; dirty = true })
                                    if (selR > 0 || selC > 0) DropdownMenuItem(text = { Text(stringResource(R.string.freeze_at_cell, refName(selR, selC))) }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, onClick = { menu = false; sh.freezeRows = selR; sh.freezeCols = selC; dirty = true })
                                }
                            }
                            DropdownMenuItem(text = { Text(stringResource(R.string.print)) }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = { menu = false; printSheet() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_as_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; pdfOut.launch(title.substringBeforeLast('.') + ".pdf") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.export_sheet_as_csv)) }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = { menu = false; csvOut.launch(title.substringBeforeLast('.') + ".csv") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_a_copy_xlsx)) }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { menu = false; xlsxOut.launch(title.substringBeforeLast('.') + ".xlsx") })
                            docUri?.let { u -> DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(u) }) }
                        }
                    }
                })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val s = sheet
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_open_spreadsheet), error!!, Modifier.weight(1f))
                s == null -> Box(Modifier.weight(1f).fillMaxWidth()) { LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp)) }
                else -> {
                    // Formula bar, with the Name Box on its left: tapping the reference opens go-to (a cell, a range,
                    // Sheet!A1, or a named range). The bar itself can be hidden from the overflow menu.
                    val formulaBar: @Composable (Modifier) -> Unit = { m -> Row(m.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.go_to_page_2)) { showGoTo = true }) {
                            Text(refName(selR, selC) + if (s.sheetProtected) " 🔒" else "", Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge.copy(fontFamily = Mono))
                        }
                        OutlinedTextField(TextFieldValue(edit, editSel), { edit = it.text; editSel = it.selection; editing = true }, Modifier.weight(1f).focusRequester(fbr).onFocusChanged { if (it.isFocused) editing = true }, singleLine = true,
                            placeholder = { Text(stringResource(R.string.value_or_formula)) }, textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { commit(); quietly { fr.requestFocus() } }),
                            trailingIcon = { if (editing) ExIconButton(onClick = { commit() }) { Icon(Icons.Rounded.Check, stringResource(R.string.apply)) } })
                        s.validationFor(selR, selC)?.takeIf { it.kind == `in`.visheshraghuvanshi.voffice.office.Validation.LIST }?.let { v ->
                            ListPickButton(s.choices(v)) { pick -> if (!blockedEdit(selR, selC)) { push(); s.set(selR, selC, pick); edit = pick; editing = false; dirty = true } }
                        }
                        ExIconButton(onClick = { if (selR > 0 && !blockedEdit(selR, selC)) { push(); s.set(selR, selC, "=SUM(${refName(0, selC)}:${refName(selR - 1, selC)})"); dirty = true; edit = s.raw(selR, selC) } }) { Icon(Icons.Rounded.Functions, stringResource(R.string.sum_the_column_above)) }
                    } }
                    // Format bar: applies to the selected cell, its whole column, or its whole row
                    val cf = s.fmtOf(selR, selC)
                    val fmtTargets = when {
                        ancR >= 0 -> (r1..r2).flatMap { r -> (c1..c2).map { r to it } }   // a selected range wins over the scope chip
                        fmtScope == 0 -> listOf(selR to selC)
                        fmtScope == 1 -> (0 until maxOf(s.rows, selR + 1)).map { it to selC }
                        else -> (0 until maxOf(s.cols, selC + 1)).map { selR to it }
                    }
                    fun applyFmt(allowProtected: Boolean = false, change: (CellFmt) -> CellFmt) {
                        if (!allowProtected && blocked()) return
                        push()
                        fmtTargets.forEach { (r, c) -> s.setFmt(r, c, change(s.fmtOf(r, c))) }
                        dirty = true
                    }
                    /** Borders on the selection: 0 none, 1 all sides of every cell, 2 only the selection's outer edge. */
                    fun applyBorders(mode: Int) {
                        if (blocked()) return
                        push()
                        val b = BorderFmt(if (mode == 0) 0 else borderStyle, 0); val none = BorderFmt(0, 0)
                        fmtTargets.forEach { (r, c) ->
                            val f = s.fmtOf(r, c)
                            s.setFmt(r, c, f.copy(
                                borderLeft = if (mode == 1 || mode == 2 && c == c1) b else none,
                                borderRight = if (mode == 1 || mode == 2 && c == c2) b else none,
                                borderTop = if (mode == 1 || mode == 2 && r == r1) b else none,
                                borderBottom = if (mode == 1 || mode == 2 && r == r2) b else none))
                        }
                        dirty = true
                    }
                    val formatBar: @Composable (Modifier) -> Unit = { m -> Row(m.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = fmtScope != 0, onClick = { fmtScope = (fmtScope + 1) % 3 }, label = { Text(listOf(stringResource(R.string.cell), stringResource(R.string.column), stringResource(R.string.row))[fmtScope]) })
                        ExIconToggle(checked = cf.bold, onCheckedChange = { applyFmt { c -> c.copy(bold = !cf.bold) } }) { Icon(Icons.Rounded.FormatBold, stringResource(R.string.bold)) }
                        ExIconToggle(checked = cf.italic, onCheckedChange = { applyFmt { c -> c.copy(italic = !cf.italic) } }) { Icon(Icons.Rounded.FormatItalic, stringResource(R.string.italic)) }
                        ExIconToggle(checked = cf.underline, onCheckedChange = { applyFmt { c -> c.copy(underline = !cf.underline) } }) { Icon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline)) }
                        Box {
                            ExIconButton(onClick = { inkMenu = true }) { Icon(Icons.Rounded.FormatColorText, stringResource(R.string.text_color), tint = if (cf.color != 0) Color(cf.color) else LocalContentColor.current) }
                            DropdownMenu(inkMenu, { inkMenu = false }) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (listOf(0) + TextColors).forEach { argb ->
                                        Box(Modifier.size(36.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).background(if (argb == 0) Color.Transparent else Color(argb))
                                            .border(if (cf.color == argb) 3.dp else 1.dp, if (cf.color == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch)
                                            .semantics { contentDescription = if (argb == 0) "auto" else "#%06X".format(argb and 0xFFFFFF) }
                                            .clickable(onClickLabel = stringResource(R.string.text_color)) { inkMenu = false; applyFmt { c -> c.copy(color = argb) } }, contentAlignment = Alignment.Center) {
                                            if (argb == 0) Text("A", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                        ExIconToggle(checked = cf.align == 1, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 1) 0 else 1) } }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, stringResource(R.string.align_left)) }
                        ExIconToggle(checked = cf.align == 2, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 2) 0 else 2) } }) { Icon(Icons.Rounded.FormatAlignCenter, stringResource(R.string.align_centre)) }
                        ExIconToggle(checked = cf.align == 3, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 3) 0 else 3) } }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, stringResource(R.string.align_right)) }
                        Box {
                            val numNames = listOf(stringResource(R.string.general), stringResource(R.string.number_0_00), stringResource(R.string.percent),
                                stringResource(R.string.thousands_1234), stringResource(R.string.thousands_1234_00), stringResource(R.string.date_format),
                                stringResource(R.string.sheet_num_rupee), stringResource(R.string.sheet_num_dollar), stringResource(R.string.sheet_num_time),
                                stringResource(R.string.sheet_num_datetime), stringResource(R.string.sheet_num_fraction), stringResource(R.string.sheet_num_scientific),
                                stringResource(R.string.sheet_num_text), stringResource(R.string.sheet_num_percent2), stringResource(R.string.sheet_num_accounting),
                                stringResource(R.string.sheet_num_red_neg), stringResource(R.string.sheet_num_custom))
                            AssistChip(onClick = { numMenu = true }, label = { Text(if (cf.num == 16 && cf.numFmt.isNotBlank()) cf.numFmt else numNames.getOrElse(cf.num) { "" }, maxLines = 1) },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                            DropdownMenu(numMenu, { numMenu = false }) {
                                numNames.forEachIndexed { k, nm -> DropdownMenuItem(text = { Text(nm) }, onClick = {
                                    numMenu = false
                                    if (k == 16) customFmtText = cf.numFmt.ifBlank { "₹#,##0.00" } else applyFmt { c -> c.copy(num = k) }
                                }) }
                            }
                        }
                        Box {
                            ExIconButton(onClick = { fillMenu = true }) { Icon(Icons.Rounded.FormatColorFill, stringResource(R.string.fill_colour)) }
                            DropdownMenu(fillMenu, { fillMenu = false }) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0, 0xFFFFF3C4, 0xFFCDEFD1, 0xFFCFE3FF, 0xFFFFD6D6, 0xFFE8D5FF, 0xFFE0E0E0).forEach { col ->
                                        val argb = col.toInt()
                                        Box(Modifier.size(36.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).background(if (argb == 0) Color.Transparent else Color(argb))
                                            .border(1.dp, MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch)
                                            .clickable(onClickLabel = if (argb == 0) stringResource(R.string.no_fill) else stringResource(R.string.fill_colour)) { fillMenu = false; applyFmt { c -> c.copy(fill = argb) } }, contentAlignment = Alignment.Center) {
                                            if (argb == 0) Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        // Format painter: arm it on the selected cell, then tap the cell that should look the same.
                        ExIconToggle(checked = painter != null, onCheckedChange = { painter = if (painter != null) null else cf }) {
                            Icon(Icons.Rounded.FormatPaint, stringResource(if (painter != null) R.string.paste_formatting else R.string.copy_formatting)) }
                        Box {
                            AssistChip(onClick = { borderMenu = true }, label = { Text(stringResource(R.string.sheet_borders)) },
                                leadingIcon = { Icon(Icons.Rounded.BorderAll, null, Modifier.size(18.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                            DropdownMenu(borderMenu, { borderMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_all)) }, onClick = { borderMenu = false; applyBorders(1) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_outer)) }, onClick = { borderMenu = false; applyBorders(2) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_none)) }, onClick = { borderMenu = false; applyBorders(0) })
                                HorizontalDivider()
                                listOf(1 to R.string.sheet_border_thin, 2 to R.string.sheet_border_medium, 3 to R.string.sheet_border_thick,
                                    5 to R.string.sheet_border_dashed, 6 to R.string.sheet_border_dotted, 4 to R.string.sheet_border_double).forEach { (style, res) ->
                                    DropdownMenuItem(text = { Text(stringResource(res) + if (borderStyle == style) " ✓" else "") },
                                        onClick = { borderStyle = style; borderMenu = false; applyBorders(1) })
                                }
                            }
                        }
                        FilterChip(selected = cf.wrap, onClick = { applyFmt { c -> c.copy(wrap = !cf.wrap, shrink = if (!cf.wrap) false else c.shrink) } },
                            label = { Text(stringResource(R.string.sheet_wrap_text)) })
                        FilterChip(selected = cf.shrink, onClick = { applyFmt { c -> c.copy(shrink = !cf.shrink, wrap = if (!cf.shrink) false else c.wrap) } },
                            label = { Text(stringResource(R.string.sheet_shrink_to_fit)) })
                        Box {
                            AssistChip(onClick = { rotateMenu = true }, label = { Text(stringResource(R.string.sheet_rotation) + if (cf.rotation != 0) " ${cf.rotation}°" else "") },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                            DropdownMenu(rotateMenu, { rotateMenu = false }) {
                                listOf(0, 45, -45, 90, -90, 255).forEach { deg ->
                                    DropdownMenuItem(text = { Text(if (deg == 0) stringResource(R.string.sheet_rotate_none) else if (deg == 255) "255°" else "$deg°") },
                                        onClick = { rotateMenu = false; applyFmt { c -> c.copy(rotation = deg) } })
                                }
                            }
                        }
                        Box {
                            AssistChip(onClick = { valignMenu = true }, label = { Text(stringResource(R.string.sheet_valign)) },
                                leadingIcon = { Icon(when (cf.valign) { 1 -> Icons.Rounded.AlignVerticalTop; 3 -> Icons.Rounded.AlignVerticalBottom; else -> Icons.Rounded.AlignVerticalCenter }, null, Modifier.size(18.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                            DropdownMenu(valignMenu, { valignMenu = false }) {
                                listOf(1 to R.string.sheet_valign_top, 2 to R.string.sheet_valign_middle, 3 to R.string.sheet_valign_bottom).forEach { (k, res) ->
                                    DropdownMenuItem(text = { Text(stringResource(res) + if (cf.valign == k) " ✓" else "") },
                                        onClick = { valignMenu = false; applyFmt { c -> c.copy(valign = k) } })
                                }
                            }
                        }
                        // Unlocking is allowed on a protected sheet too (there is no password; anyone can unprotect).
                        FilterChip(selected = cf.unlocked, onClick = { applyFmt(allowProtected = true) { c -> c.copy(unlocked = !cf.unlocked) } },
                            leadingIcon = { Icon(if (cf.unlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null, Modifier.size(18.dp)) },
                            label = { Text(stringResource(if (cf.unlocked) R.string.sheet_unlock_cell else R.string.sheet_lock_cell)) })
                    } }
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
                    fun colW(c: Int): Dp = if (!s.colVisible(c)) 0.dp else (s.colWidths[c]?.let { (it * CHAR_DP).dp.coerceIn(24.dp, 640.dp) } ?: defW) * zf
                    val rows = maxOf(100, s.rows + 30); val cols = maxOf(14, s.cols + 4)
                    val fRows = s.freezeRows.coerceIn(0, rows); val fCols = s.freezeCols.coerceIn(0, cols)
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
                    fun rowHFor(r: Int): Dp = s.rowHeights[r]?.let { ((it * 160f / 72f).dp * zf).coerceIn(10.dp, 420.dp) } ?: run {
                        val px = wrapRowHeight(s, r, cols, { c -> s.value(r, c).let { v -> if (v is Double) s.shown(r, c) else fmt(v) } }) { c, t -> s.lookOf(r, c).let { f -> wrapPx(c, t, f.bold, f.sizeScale) } }
                        // A larger font (a 20 pt title) needs a taller row too.
                        val big = (0 until cols).maxOfOrNull { c -> s.fmtOf(r, c).let { f -> if (f.size > 0 && s.raw(r, c).isNotEmpty()) f.sizeScale else 1f } } ?: 1f
                        val base = if (big > 1f) rowH * big else rowH
                        if (px <= 0f) base else maxOf(base, (with(density) { px.toDp() } + 10.dp * zf)).coerceAtMost(420.dp * zf)
                    }
                    val rowGroups = outlineRuns(s.rowOutline)
                    val colGroups = outlineRuns(s.colOutline)
                    val gutterW = if (rowGroups.isEmpty()) 0.dp else 22.dp * zf
                    // Extents for data bars / colour scales / icons / top-bottom, recomputed when the values they read change.
                    val condStatsMap by remember(s) { derivedStateOf { s.cond.filter { it.kind != 0 }.associateWith { condStats(s, it) } } }
                    // One cell, or the part of a merged range on row r from column c to column `to` (the value and format are the anchor's,
                    // shown on the range's first row; lines inside the range are not drawn).
                    @Composable fun cell(r: Int, c: Int, m: Merge? = null, to: Int = c) {
                        if (m == null && !s.colVisible(c)) return
                        val ar = m?.r1 ?: r; val ac = m?.c1 ?: c
                        val v = if (m == null || (r == ar && c <= ac)) s.value(ar, ac) else ""
                        val sel = if (m == null) r == selR && c == selC else s.mergeCovering(selR, selC) == m
                        // Highlight rules come through lookOf; the kind rules (bars, scales, icons, top/bottom) draw below.
                        val hl = s.condFor(ar, ac)
                        val cf = if (hl != null && hl.kind != 0) s.fmtOf(ar, ac) else s.lookOf(ar, ac)
                        val inRange = ancR >= 0 && (r in r1..r2 || wholeCols) && (c in c1..c2 || wholeRows)
                        val w = if (to > c) (c..to).fold(0.dp) { a, k -> a + colW(k) } else colW(c)
                        val numV = v as? Double
                        val kindRules = s.cond.filter { it.covers(ar, ac) && it.kind != 0 }
                        val scaleRule = kindRules.firstOrNull { it.kind == 2 }
                        val barRule = kindRules.firstOrNull { it.kind == 1 }
                        val iconRule = kindRules.firstOrNull { it.kind == 3 }
                        val topRule = kindRules.firstOrNull { it.kind == 4 }
                        fun statsOf(rule: CondRule) = condStatsMap[rule]
                        val scaleBg = if (scaleRule != null && numV != null) statsOf(scaleRule)?.let { st ->
                            val midAt = if (scaleRule.color2 == 0 || st.sorted.isEmpty()) null else {
                                val p = scaleRule.v1.toDoubleOrNull()?.takeIf { it > 0 && it < 100 } ?: 50.0
                                st.sorted[((p / 100.0) * (st.sorted.size - 1)).toInt().coerceIn(st.sorted.indices)]
                            }
                            Color(colorScaleArgb(numV, st.min, st.max, scaleRule.fill, scaleRule.color2, scaleRule.color3, midAt)) } else null
                        val topHit = topRule != null && numV != null && statsOf(topRule)?.let {
                            rankMatches(it.sorted, numV, topRule.op, topRule.v1.trim().removeSuffix("%").toIntOrNull() ?: 10, topRule.v2 == "%") } == true
                        // Data bar extent as fractions of the cell width, from the zero line when the range crosses it.
                        var barFrom = 0f; var barTo = 0f
                        if (barRule != null && numV != null) statsOf(barRule)?.let { st ->
                            val lo = barRule.v1.toDoubleOrNull() ?: st.min; val hi = barRule.v2.toDoubleOrNull() ?: st.max
                            val zero = if (lo < 0 && hi > 0) dataBarFraction(0.0, lo, hi) else 0f
                            val f = dataBarFraction(numV, lo, hi); barFrom = minOf(zero, f); barTo = maxOf(zero, f)
                        }
                        val icon = if (iconRule != null && numV != null) statsOf(iconRule)?.let { st ->
                            val thresholds = iconRule.v1.split(',').mapNotNull { it.trim().toDoubleOrNull() }
                            if (thresholds.isEmpty()) iconBucket(numV, st.min, st.max)
                            else thresholds.count { dataBarFraction(numV, st.min, st.max) * 100 >= it }.coerceIn(0, 2)
                        } else null
                        val spark = if (m == null) s.sparklines.firstOrNull { it.r == r && it.c == c } else null
                        val shownText = if (numV != null) s.shown(ar, ac) else fmt(v)
                        // The cell's own fill stays visible under the selection tint, and its text is drawn in a colour that reads on
                        // what is actually behind it (a file's black text on the dark theme's grid, dark ink on a selected light fill).
                        val base = scaleBg ?: if (topHit && topRule.fill != 0) Color(topRule.fill)
                            else if (cf.fill != 0) Color(cf.fill) else if (header && r == 0) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface
                        val inPreview = fillPreview?.let { (pr, pc) -> r in r1..pr && c in c1..pc && !(r in r1..r2 && c in c1..c2) } == true
                        val tint = if (sel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            else if (inPreview) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            else if (inRange) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f) else null
                        val behind = tint?.compositeOver(base) ?: base
                        val ink = cellInk(cf.color, behind, cf.fill == 0 && scaleBg == null, MaterialTheme.colorScheme.onSurface)
                        val selInk = MaterialTheme.colorScheme.primary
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
                        Box(Modifier.size(w, rowHFor(r)).then(if (spillW > 0.dp) Modifier.zIndex(1f) else if (cf.wrap) Modifier.clipToBounds() else Modifier)
                            .background(base).then(if (tint != null) Modifier.background(tint) else Modifier)
                            .drawBehind {
                                // Data bar behind the value.
                                if (barRule != null && barTo > barFrom)
                                    drawRect(Color(barRule.fill).copy(alpha = 0.55f),
                                        topLeft = androidx.compose.ui.geometry.Offset(size.width * barFrom, size.height * 0.16f),
                                        size = androidx.compose.ui.geometry.Size(size.width * (barTo - barFrom), size.height * 0.68f))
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
                                    val col = if (b.color != 0) Color(b.color) else borderInk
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
                                for (rr in spark.r1..spark.r2) for (cc in spark.c1..spark.c2)
                                    if (vals.size < 500) vals += (s.value(rr, cc) as? Double) ?: Double.NaN
                                SparklineCanvas(spark.kind, vals, spark.color, spark.markers, Modifier.fillMaxSize().padding(2.dp))
                            }
                            if (icon != null) {
                                val glyph = when (iconRule!!.op) { 1 -> "●"; 2 -> "⚑"; else -> listOf("▼", "●", "▲")[icon] }
                                val gCol = listOf(Color(0xFFC00000), Color(0xFFBF8F00), Color(0xFF2E7D32))[icon]
                                Text(glyph, Modifier.align(Alignment.CenterStart).padding(start = 3.dp), color = gCol,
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
                                    v is SheetErr -> MaterialTheme.colorScheme.error
                                    cf.num == 15 && numV != null && numV < 0 -> Color(0xFFC00000)
                                    topHit && topRule.color != 0 -> Color(topRule.color)
                                    else -> ink
                                },
                                style = MaterialTheme.typography.bodyMedium.let { it.copy(fontSize = it.fontSize * zf * shrinkF * cf.sizeScale) }.copy(
                                    fontWeight = if (cf.bold || topHit && topRule.bold) androidx.compose.ui.text.font.FontWeight.Bold
                                        else if (header && r == 0) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                                    fontStyle = if (cf.italic) androidx.compose.ui.text.font.FontStyle.Italic else null,
                                    textDecoration = if (cf.underline) androidx.compose.ui.text.style.TextDecoration.Underline else null))
                            if (cellMenu == ar to ac && r == ar && c == ac) DropdownMenu(true, { cellMenu = null }) {
                                fun go(a: () -> Unit) { cellMenu = null; a() }
                                val canEdit = !(s.sheetProtected && s.isLocked(ar, ac))
                                val canStructure = !s.sheetProtected
                                MenuRow(R.string.cut, Icons.Rounded.ContentCut, canEdit) { go(::cutCells) }
                                MenuRow(R.string.copy, Icons.Rounded.ContentCopy) { go { copyCells() } }
                                MenuRow(R.string.paste, Icons.Rounded.ContentPaste, canEdit) { go(::pasteCells) }
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.paste) + " " + stringResource(R.string.cond_value).lowercase()) }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) }, onClick = { go { pasteSpecial(0) } })
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.paste) + " ⇄") }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) }, onClick = { go { pasteSpecial(1) } })
                                MenuRow(R.string.paste_formatting, Icons.Rounded.FormatPaint, canEdit) { go { pasteSpecial(2) } }
                                MenuRow(R.string.clear, Icons.AutoMirrored.Rounded.Backspace, canEdit) { go(::clearCells) }
                                MenuRow(if (s.commentAt(ar, ac).isEmpty()) R.string.add_comment else R.string.edit_comment, Icons.Rounded.AddComment) { go { commentCell = ar to ac } }
                                DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.sheet_flash_fill)) }, leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null) },
                                    onClick = { go { flashFill() } })
                                if (spark != null) DropdownMenuItem(enabled = canStructure, text = { Text(stringResource(R.string.sheet_spark_remove)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                    onClick = { go { push(); s.sparklines.remove(spark); dirty = true } })
                                if (ancR >= 0 && r2 > r1) DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.fill) + " ↓") }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) },
                                    onClick = { go { if (!blockedRange()) { push(); if (fillDown(s, r1, c1, r2, c2) > 0) dirty = true } } })
                                if (ancR >= 0 && c2 > c1) DropdownMenuItem(enabled = canEdit, text = { Text(stringResource(R.string.fill) + " →") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) },
                                    onClick = { go { if (!blockedRange()) { push(); if (fillRight(s, r1, c1, r2, c2) > 0) dirty = true } } })
                                HorizontalDivider()
                                MenuRow(R.string.insert_row_above, Icons.Rounded.TableRows, canStructure) { go { push(); s.insertRow(selR); dirty = true } }
                                MenuRow(R.string.delete_row, Icons.Rounded.Delete, canStructure) { go { push(); if (wholeRows) { for (k in r2 downTo r1) s.deleteRow(k); selR = r1; ancR = -1; ancC = -1 } else s.deleteRow(selR); dirty = true } }
                                MenuRow(R.string.insert_column_left, Icons.Rounded.ViewColumn, canStructure) { go { push(); s.insertCol(selC); dirty = true } }
                                MenuRow(R.string.delete_column, Icons.Rounded.Delete, canStructure) { go { push(); if (wholeCols) { for (k in c2 downTo c1) s.deleteCol(k); selC = c1; ancR = -1; ancC = -1 } else s.deleteCol(selC); dirty = true } }
                                DropdownMenuItem(text = { Text("Hide row " + (r1 + 1) + if (r2 > r1) "–" + (r2 + 1) else "") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                    onClick = { go { push(); s.setRowsHidden(r1, r2, true); var nr = r2 + 1; while (!s.rowVisible(nr)) nr++; selR = nr; ancR = -1; ancC = -1; dirty = true } })
                                DropdownMenuItem(text = { Text("Hide column " + colName(c1) + if (c2 > c1) "–" + colName(c2) else "") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                    onClick = { go { push(); s.setColsHidden(c1, c2, true); var nc = c2 + 1; while (!s.colVisible(nc)) nc++; selC = nc; ancR = -1; ancC = -1; dirty = true } })
                            }
                            // A note on the cell: the usual corner marker; tapping it views / edits the comment.
                            if (m == null && s.commentAt(r, c).isNotEmpty())
                                Box(Modifier.align(Alignment.TopEnd).size(20.dp)
                                    .semantics { contentDescription = refName(r, c) }
                                    .clickable(onClickLabel = stringResource(R.string.edit_comment)) { commentCell = r to c },
                                    contentAlignment = Alignment.TopEnd) {
                                    Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error))
                                }
                            val f = s.filter
                            if (m == null && f != null && r == f.row && c in f.c1..f.c2) {
                                val on = c in f.cols || f.colorCols.any { it.col == c }
                                ExIconButton(onClick = { filterCol = c }, modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)) {
                                    Icon(if (on) Icons.Rounded.FilterAlt else Icons.Rounded.ArrowDropDown, stringResource(R.string.filter_column, colName(c)), Modifier.size(18.dp),
                                        tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            // Fill handle on the selection's bottom-right corner: drag down / right to fill, with a live preview.
                            if (m == null && r == r2 && c == c2 && !(s.sheetProtected && s.isLocked(r, c)))
                                Box(Modifier.align(Alignment.BottomEnd).size(16.dp).background(MaterialTheme.colorScheme.primary)
                                    .border(1.5.dp, MaterialTheme.colorScheme.surface)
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
                                    })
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
                            Box(Modifier.align(Alignment.CenterEnd).width(12.dp).fillMaxHeight()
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
                    @Composable fun scrolled(modifier: Modifier = Modifier, content: @Composable (Int, Int) -> Unit) {
                        val (a, b) = shown
                        Box(modifier.clipToBounds()) {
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
                        Row(Modifier.fillMaxWidth()) {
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
                            scrolled(Modifier.weight(1f)) { a, b -> cells(r, a, b) }
                        }
                    }
                    val gridList = rememberLazyListState()
                    // The grid runs left to right (column A at the left, as in the file), also when the phone is set to a right-to-left
                    // language: it was drawn mirrored, with column A at the right.
                    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().zoomGestures(zoom, deferred = true).scrollable(hState, androidx.compose.foundation.gestures.Orientation.Horizontal)) {
                    // While the fingers pinch, the grid as drawn is scaled (no cell is laid out again); the sheet is laid out at the
                    // new zoom once, when they lift. Laying out every cell, header and wrapped text at every pinch step lagged on slow phones.
                    LazyColumn(Modifier.fillMaxSize().liveZoom(zoom), state = gridList) {
                        stickyHeader {
                            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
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
                                val bmp = remember(p) { runCatching { android.graphics.BitmapFactory.decodeByteArray(p.bytes, 0, p.bytes.size)?.asImageBitmap() }.getOrNull() } ?: continue
                                val emuDp = 160f / 72f / 12700f * zf
                                androidx.compose.foundation.Image(bmp, null, Modifier.size((p.cx * emuDp).dp, (p.cy * emuDp).dp).offset {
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
                                            if (p.row >= k) for (i in k until p.row) yy += rowPx(i) else for (i in p.row until k) yy -= rowPx(i)
                                            yy
                                        }
                                    }
                                    IntOffset((x + p.dx * emuDp * density.density).roundToInt(), (y + p.dy * emuDp * density.density).roundToInt())
                                })
                            }
                        }
                    }
                    ZoomBar(zoom, Modifier.align(Alignment.BottomEnd).padding(12.dp))
                    }
                    }
                    // Status: column stats + sheet tabs
                    val nums = if (ancR >= 0) (r1..r2).flatMap { r -> (c1..c2).mapNotNull { c -> s.value(r, c) as? Double } } else (0 until s.rows).mapNotNull { r -> s.value(r, selC) as? Double }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Tapping the current sheet's tab opens its menu: rename, duplicate, move, hide, tab colour, delete.
                            // Hidden sheets are left out of the bar; the menu of any visible tab can bring them back.
                            wb!!.sheets.withIndex().filter { !it.value.hidden }.forEach { (i, sh) -> Box {
                                FilterChip(selected = i == si, onClick = { if (i == si) tabMenu = i else { si = i; selR = 0; selC = 0; ancR = -1; ancC = -1 } }, label = { Text(sh.name) },
                                    leadingIcon = if (sh.tabColor != 0) ({ Box(Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(Color(sh.tabColor))) }) else null,
                                    trailingIcon = if (i == si) ({ Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.sheet_options), Modifier.size(18.dp)) }) else null)
                                DropdownMenu(tabMenu == i, { tabMenu = -1 }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { tabMenu = -1; renaming = i })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { tabMenu = -1; if (wb!!.duplicateSheet(i) != null) { si = i + 1; dirty = true } })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_earlier)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) }, enabled = i > 0,
                                        onClick = { tabMenu = -1; if (wb!!.moveSheet(i, -1)) { si = i - 1; dirty = true } })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_later)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, enabled = i < wb!!.sheets.lastIndex,
                                        onClick = { tabMenu = -1; if (wb!!.moveSheet(i, 1)) { si = i + 1; dirty = true } })
                                    DropdownMenuItem(text = { Text("Hide sheet") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                        enabled = wb!!.sheets.count { !it.hidden } > 1, onClick = {
                                            tabMenu = -1; sh.hidden = true; dirty = true
                                            si = wb!!.sheets.indexOfFirst { !it.hidden }.coerceAtLeast(0); selR = 0; selC = 0; ancR = -1; ancC = -1 })
                                    wb!!.sheets.withIndex().filter { it.value.hidden }.forEach { (j, hs) ->
                                        DropdownMenuItem(text = { Text("Unhide " + hs.name) }, leadingIcon = { Icon(Icons.Rounded.Visibility, null) },
                                            onClick = { tabMenu = -1; hs.hidden = false; si = j; selR = 0; selC = 0; ancR = -1; ancC = -1; dirty = true })
                                    }
                                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        (listOf(0) + TextColors).forEach { argb ->
                                            Box(Modifier.size(32.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch)
                                                .background(if (argb == 0) Color.Transparent else Color(argb))
                                                .border(if (sh.tabColor == argb) 3.dp else 1.dp, if (sh.tabColor == argb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch)
                                                .clickable(onClickLabel = stringResource(R.string.fill_colour)) { sh.tabColor = argb; dirty = true }, contentAlignment = Alignment.Center) {
                                                if (argb == 0) Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, enabled = wb!!.sheets.size > 1, onClick = {
                                        tabMenu = -1; if (wb!!.removeSheet(i)) { undo.clear(); redo.clear()
                                            si = wb!!.sheets.indexOfFirst { !it.hidden }.let { if (it >= 0) it else 0 }
                                            wb!!.sheets.getOrNull(si)?.hidden = false; selR = 0; selC = 0; dirty = true } })
                                }
                            } }
                            ExIconButton(onClick = {
                                var k = wb!!.sheets.size + 1; while (!wb!!.nameOk("Sheet$k")) k++
                                wb!!.addSheet(Sheet("Sheet$k")); si = wb!!.sheets.lastIndex; dirty = true
                            }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_sheet)) }
                        }
                        s.filter?.let { f -> val total = (f.row + 1 until s.rows).count(); val shownN = (f.row + 1 until s.rows).count { s.rowVisible(it) }
                            if (shownN < total) Text(stringResource(R.string.rows_shown, shownN, total), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                        if (nums.isNotEmpty()) Text(if (ancR >= 0) stringResource(R.string.range_stats, refName(r1, c1) + ":" + refName(r2, c2), nums.size, fmt(nums.sum()), fmt(nums.average())) else stringResource(R.string.col_stats, colName(selC), nums.size, fmt(nums.sum()), fmt(nums.average())), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), maxLines = 1)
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
        var q by remember { mutableStateOf(refName(selR, selC)) }; var bad by remember { mutableStateOf(false) }
        fun go() {
            val target = resolveGoTo(q, wb?.names ?: emptyMap())
            val idx = if (target?.sheet == null) si else wb?.sheets?.indexOfFirst { it.name.equals(target.sheet, ignoreCase = true) } ?: -1
            if (target == null || idx < 0) { bad = true; return }
            wb!!.sheets[idx].hidden = false   // going to a hidden sheet brings its tab back
            si = idx; selR = target.r1; selC = target.c1
            if (target.r1 != target.r2 || target.c1 != target.c2) { ancR = target.r2; ancC = target.c2 } else { ancR = -1; ancC = -1 }
            showGoTo = false; quietly { fr.requestFocus() }
        }
        AlertDialog(onDismissRequest = { showGoTo = false }, title = { Text(stringResource(R.string.go_to_page_2)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(q, { q = it; bad = false }, singleLine = true, isError = bad, label = { Text("A1 · A1:C9 · " + sh.name + "!A1") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { go() }))
                val named = wb?.names?.keys?.sorted().orEmpty()
                if (named.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    named.forEach { n -> SuggestionChip(onClick = { q = n }, label = { Text(n, maxLines = 1) }) }
                }
            } },
            confirmButton = { Row {
                // A plain word that is not a reference yet can name the current selection, for later go-to.
                if (q.trim().matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) && resolveGoTo(q, wb?.names ?: emptyMap()) == null)
                    ExTextButton(onClick = {
                        val range = if (ancR >= 0) refName(r1, c1) + ":" + refName(r2, c2) else refName(selR, selC)
                        wb?.names?.put(q.trim(), sheetRefName(sh.name) + "!" + range); dirty = true; showGoTo = false
                    }) { Text(stringResource(R.string.add)) }
                ExTextButton(onClick = { go() }) { Text(stringResource(R.string.ok)) }
            } },
            dismissButton = { ExTextButton(onClick = { showGoTo = false }) { Text(stringResource(R.string.cancel)) } })
    }
    commentCell?.let { (cr, cc) -> sheet?.let { sh ->
        var text by remember(cr, cc) { mutableStateOf(sh.commentAt(cr, cc)) }
        AlertDialog(onDismissRequest = { commentCell = null }, title = { Text(stringResource(R.string.comments) + " · " + refName(cr, cc)) },
            text = { OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.add_comment)) }, minLines = 2) },
            confirmButton = { ExTextButton(onClick = { push(); sh.setComment(cr, cc, text.trim()); dirty = true; commentCell = null }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { Row {
                if (sh.commentAt(cr, cc).isNotEmpty()) ExTextButton(onClick = { push(); sh.setComment(cr, cc, ""); dirty = true; commentCell = null }) { Text(stringResource(R.string.delete)) }
                ExTextButton(onClick = { commentCell = null }) { Text(stringResource(R.string.cancel)) }
            } })
    } }
    customFmtText?.let { initial -> sheet?.let { sh ->
        var text by remember(initial) { mutableStateOf(initial) }
        AlertDialog(onDismissRequest = { customFmtText = null }, title = { Text(stringResource(R.string.sheet_num_custom)) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text(stringResource(R.string.sheet_num_custom_hint)) },
                supportingText = { Text(fmtNumExt(1234.5, 16, text)) }) },
            confirmButton = { ExTextButton(onClick = {
                customFmtText = null
                if (!blocked()) { push(); for (r in r1..r2) for (c in c1..c2) sh.setFmt(r, c, sh.fmtOf(r, c).copy(num = 16, numFmt = text.trim())); dirty = true }
            }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { ExTextButton(onClick = { customFmtText = null }) { Text(stringResource(R.string.cancel)) } })
    } }
    if (showRowHeight) sheet?.let { sh ->
        var text by remember { mutableStateOf(sh.rowHeights[selR]?.let { fmt(it.toDouble()) } ?: "") }
        AlertDialog(onDismissRequest = { showRowHeight = false }, title = { Text(stringResource(R.string.sheet_row_height)) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text(stringResource(R.string.sheet_row_height_pt)) }) },
            confirmButton = { ExTextButton(onClick = {
                showRowHeight = false
                if (!blocked()) { push(); val pt = text.trim().toFloatOrNull()
                    for (r in r1..r2) if (pt == null || pt <= 0f) sh.rowHeights.remove(r) else sh.rowHeights[r] = pt.coerceIn(1f, 409f)
                    dirty = true }
            }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { ExTextButton(onClick = { showRowHeight = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showPivot) sheet?.let { sh ->
        // Fields from the selection's header row (or the used range's first row); result goes to a new sheet.
        val pr1 = if (ancR >= 0) r1 else 0; val pc1 = if (ancR >= 0) c1 else 0
        val pr2 = if (ancR >= 0) r2 else maxOf(0, sh.rows - 1); val pc2 = if (ancR >= 0) c2 else maxOf(0, sh.cols - 1)
        val fields = (pc1..pc2).map { c -> sh.shown(pr1, c).ifBlank { colName(c) } }
        var rowF by remember { mutableIntStateOf(0) }
        var colF by remember { mutableIntStateOf(-1) }
        var valF by remember { mutableIntStateOf((fields.size - 1).coerceAtLeast(0)) }
        var agg by remember { mutableIntStateOf(0) }
        @Composable fun fieldPick(label: Int, picked: Int, allowNone: Boolean, onPick: (Int) -> Unit) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (allowNone) FilterChip(selected = picked < 0, onClick = { onPick(-1) }, label = { Text(stringResource(R.string.sheet_pivot_none)) })
                fields.forEachIndexed { k, nm -> FilterChip(selected = picked == k, onClick = { onPick(k) }, label = { Text(nm, maxLines = 1) }) }
            }
        }
        AlertDialog(onDismissRequest = { showPivot = false }, title = { Text(stringResource(R.string.sheet_pivot)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                fieldPick(R.string.sheet_pivot_rows, rowF, false) { rowF = it }
                fieldPick(R.string.sheet_pivot_cols, colF, true) { colF = it }
                fieldPick(R.string.sheet_pivot_values, valF, false) { valF = it }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.sheet_pivot_sum, R.string.sheet_pivot_count, R.string.sheet_pivot_average, R.string.sheet_pivot_min, R.string.sheet_pivot_max)
                        .forEachIndexed { k, res -> FilterChip(selected = agg == k, onClick = { agg = k }, label = { Text(stringResource(res)) }) }
                }
            } },
            confirmButton = { ExTextButton(onClick = {
                showPivot = false
                val data = (pr1 + 1..pr2).map { r -> (pc1..pc2).map { c -> sh.shown(r, c) } }
                val w = wb ?: return@ExTextButton
                var nm = ctx.getString(R.string.sheet_pivot_sheet); var k = 2
                while (!w.nameOk(nm)) nm = ctx.getString(R.string.sheet_pivot_sheet) + " " + k++
                val out = Sheet(nm)
                // Core pivot (agg: 0 sum, 1 count, 3 average, 4 min, 5 max) returns a ready-to-paste grid;
                // the Kotlin pivotCompute is the fallback if the native library is unavailable.
                val grid = runCatching {
                    val rec = documents.core.pivot(fields, data, listOf(rowF.toUInt()),
                        if (colF < 0) emptyList() else listOf(colF.toUInt()), valF.toUInt(),
                        listOf(0, 1, 3, 4, 5)[agg].toUByte())
                    listOf(rec.headers) + rec.rows
                }.getOrNull() ?: run {
                    val res = pivotCompute(data, rowF, colF, valF, agg)
                    fun num(v: Double) = if (v.isNaN()) "" else fmt(v)
                    val head = listOf(fields[rowF] + if (colF >= 0) " \\ " + fields[colF] else "") +
                        (if (colF >= 0) res.colKeys else emptyList()) + ctx.getString(R.string.sheet_pivot_grand)
                    val body = res.rowKeys.map { rk -> listOf(rk) + res.colKeys.map { ck -> num(res.cells[rk to ck] ?: Double.NaN) } + num(res.rowTotals[rk] ?: Double.NaN) }
                    val foot = listOf(ctx.getString(R.string.sheet_pivot_grand)) + res.colKeys.map { ck -> num(res.colTotals[ck] ?: Double.NaN) } + num(res.grand)
                    listOf(head) + body + listOf(foot)
                }
                grid.forEachIndexed { r, row -> row.forEachIndexed { c, v -> if (v.isNotEmpty()) out.set(r, c, v) } }
                val width = grid.maxOfOrNull { it.size } ?: 0
                for (c in 0 until width) { out.setFmt(0, c, CellFmt(bold = true)); out.setFmt(grid.lastIndex, c, CellFmt(bold = true)) }
                w.addSheet(out); si = w.sheets.lastIndex; selR = 0; selC = 0; ancR = -1; ancC = -1; dirty = true
            }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { ExTextButton(onClick = { showPivot = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showTextCols) sheet?.let { sh ->
        var delim by remember { mutableIntStateOf(0) }
        val delims = listOf(',' to ",", ';' to ";", '\t' to "⇥", ' ' to "␣", '|' to "|")
        AlertDialog(onDismissRequest = { showTextCols = false }, title = { Text(stringResource(R.string.split) + " → " + stringResource(R.string.columns).lowercase()) },
            text = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                delims.forEachIndexed { k, (_, label) -> FilterChip(selected = delim == k, onClick = { delim = k }, label = { Text(label) }) }
            } },
            confirmButton = { ExTextButton(onClick = {
                showTextCols = false
                if (!blocked()) { push(); val from = if (ancR >= 0) r1 else 0; val to = if (ancR >= 0) r2 else maxOf(0, sh.rows - 1)
                    if (textToColumns(sh, from, c1, to, delims[delim].first) > 1) dirty = true }
            }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { ExTextButton(onClick = { showTextCols = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showMultiSort) sheet?.let { sh ->
        // Up to three keys: a column letter and a direction each; blank keys are skipped.
        val cols = remember { mutableStateListOf(colName(selC), "", "") }
        val dirs = remember { mutableStateListOf(true, true, true) }
        AlertDialog(onDismissRequest = { showMultiSort = false }, title = { Text(stringResource(R.string.sort_by) + " " + stringResource(R.string.columns).lowercase()) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in 0..2) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cols[k], { cols[k] = it.uppercase().filter { ch -> ch in 'A'..'Z' }.take(3) }, Modifier.weight(1f), singleLine = true,
                        label = { Text(stringResource(R.string.column) + " " + (k + 1)) })
                    FilterChip(selected = dirs[k], onClick = { dirs[k] = !dirs[k] }, label = { Text(if (dirs[k]) "A → Z" else "Z → A") })
                }
            } },
            confirmButton = { ExTextButton(onClick = {
                showMultiSort = false
                val keys = cols.mapIndexedNotNull { k, v -> if (v.isEmpty()) null else colIndex(v) to dirs[k] }
                if (keys.isNotEmpty() && !blocked()) { push(); if (sortRowsBy(sh, keys, header)) dirty = true }
            }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { ExTextButton(onClick = { showMultiSort = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showFind) sheet?.let { sh ->
        var q by remember { mutableStateOf("") }; var rep by remember { mutableStateOf("") }
        // Found off the main thread after a short pause in a large sheet (each cell's shown value can need a formula worked out).
        val hits by produceState(emptyList<Pair<Int, Int>>(), q) {
            if (q.isEmpty()) { value = emptyList(); return@produceState }
            if (sh.cells.size > 20_000) kotlinx.coroutines.delay(250)
            value = withContext(Dispatchers.Default) { findCells(sh, q, FIND_LIMIT) }
        }
        AlertDialog(onDismissRequest = { showFind = false }, title = { Text(stringResource(R.string.find_replace)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(stringResource(R.string.find)) },
                    supportingText = { if (q.isNotEmpty() && hits.isEmpty()) Text(stringResource(R.string.no_matches)) else if (hits.size >= FIND_LIMIT) Text(stringResource(R.string.matches_many, FIND_LIMIT - 1)) else if (hits.isNotEmpty()) Text(pluralStringResource(R.plurals.matches, hits.size, hits.size)) })
                OutlinedTextField(rep, { rep = it }, singleLine = true, label = { Text(stringResource(R.string.replace_with)) })
            } },
            confirmButton = { Row {
                ExTextButton(enabled = hits.isNotEmpty(), onClick = {
                    val next = hits.firstOrNull { (r, c) -> r > selR || (r == selR && c > selC) } ?: hits.first()
                    selR = next.first; selC = next.second; ancR = -1; ancC = -1
                }) { Text(stringResource(R.string.find_next)) }
                ExTextButton(enabled = hits.isNotEmpty(), onClick = {
                    if (blocked()) return@ExTextButton; push(); val n = replaceCells(sh, q, rep); if (n > 0) dirty = true; showFind = false; toast(ctx.getString(R.string.replaced_n, n))
                }) { Text(stringResource(R.string.replace_all)) }
            } }, dismissButton = { ExTextButton(onClick = { showFind = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (renaming >= 0) wb?.sheets?.getOrNull(renaming)?.let { sh ->
        var name by remember { mutableStateOf(sh.name) }
        val ok = name.trim() == sh.name || wb!!.nameOk(name, sh)
        AlertDialog(onDismissRequest = { renaming = -1 }, title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, isError = !ok, label = { Text(stringResource(R.string.sheet_name)) },
                supportingText = { if (!ok) Text(stringResource(R.string.sheet_name_taken)) }) },
            confirmButton = { ExTextButton(enabled = ok, onClick = { if (name.trim() != sh.name) { wb!!.renameSheet(sh, name); dirty = true }; renaming = -1 }) { Text(stringResource(R.string.rename)) } },
            dismissButton = { ExTextButton(onClick = { renaming = -1 }) { Text(stringResource(R.string.cancel)) } })
    }
    if (showName) {
        var name by remember { mutableStateOf(suggested ?: ctx.getString(R.string.name_spreadsheet)) }; var ext by remember { mutableIntStateOf(0) }
        AlertDialog(onDismissRequest = { showName = false }, title = { Text(stringResource(R.string.save_spreadsheet)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.file_name)) }); ConnectedChoice(listOf(".xlsx", ".ods", ".csv"), ext, { ext = it }) } },
            confirmButton = { ExTextButton(enabled = name.isNotBlank(), onClick = {
                val fname = name.trim().replace('/', '-') + listOf(".xlsx", ".ods", ".csv")[ext]; showName = false
                scope.launch { docUri = withContext(Dispatchers.IO) { ctx.saveToLibrary(fname) { Formats.writeSheet(wb!!, fname, it) } }; dirty = false; Drafts.clear(ctx, draftKey); toast(ctx.getString(R.string.saved_to_folder, APP_FOLDER)) }
            }) { Text(stringResource(R.string.save)) } }, dismissButton = { ExTextButton(onClick = { showName = false }) { Text(stringResource(R.string.cancel)) } })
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
        dismissButton = { Row { ExTextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.keep_editing)) }; ExTextButton(onClick = { showDiscard = false; dirty = false; Drafts.clear(ctx, draftKey); onBack() }) { Text(stringResource(R.string.discard)) } } })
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
