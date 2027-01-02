package `in`.visheshraghuvanshi.voffice.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.Drafts
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.office.*

/**
 * The state of the sheet editor ([SheetScreen]) for one file: the workbook, the selection, editing, undo, the open
 * menus and dialogs, and the edits that need no more than this state (undo, protection checks, clipboard, flash fill,
 * sparklines, outline groups, entering a cell). The screen draws it; the parts of the screen read and change it here.
 */
internal class SheetState(uri: Uri?, private val ctx: Context) {
    var wb by mutableStateOf<Workbook?>(null)
    var error by mutableStateOf<String?>(null)
    var si by mutableIntStateOf(0)
    private var atR by mutableIntStateOf(0)
    private var atC by mutableIntStateOf(0)
    /** The selected cell, always one of the sheet: down from the last row, or after the last rows are hidden, it stays there. */
    var selR: Int get() = atR; set(v) { atR = v.coerceIn(0, 1_048_575) }
    var selC: Int get() = atC; set(v) { atC = v.coerceIn(0, 16_383) }
    var edit by mutableStateOf("")
    var editing by mutableStateOf(false)
    var docUri by mutableStateOf(uri)
    var suggested by mutableStateOf<String?>(null)
    var dirty by mutableStateOf(false)
    var draft by mutableStateOf<java.io.File?>(null)
    var header by mutableStateOf(true)
    var menu by mutableStateOf(false)
    var showName by mutableStateOf(false)
    var showDiscard by mutableStateOf(false)
    var showCharts by mutableStateOf(false)
    var showCond by mutableStateOf(false)
    var showValid by mutableStateOf(false)
    var showGoTo by mutableStateOf(false)
    var showFormulaBar by mutableStateOf(true)
    var showTextCols by mutableStateOf(false)
    var showMultiSort by mutableStateOf(false)
    var showPivot by mutableStateOf(false)
    var showRowHeight by mutableStateOf(false)
    var customFmtText by mutableStateOf<String?>(null)
    var borderMenu by mutableStateOf(false)
    var borderStyle by mutableIntStateOf(1)
    var rotateMenu by mutableStateOf(false)
    var valignMenu by mutableStateOf(false)
    var fillPreview by mutableStateOf<Pair<Int, Int>?>(null)
    var fillDragX by mutableFloatStateOf(0f)
    var fillDragY by mutableFloatStateOf(0f)
    var commentCell by mutableStateOf<Pair<Int, Int>?>(null)
    var painter by mutableStateOf<CellFmt?>(null)   // format painter: the look waiting for a cell to land on
    var fmtScope by mutableIntStateOf(0)
    var numMenu by mutableStateOf(false)
    var fillMenu by mutableStateOf(false)
    var inkMenu by mutableStateOf(false)
    var showFind by mutableStateOf(false)
    var finding = false   // the Find bar has the keyboard
    var tabMenu by mutableIntStateOf(-1)
    var renaming by mutableIntStateOf(-1)
    var ancR by mutableIntStateOf(-1)
    var ancC by mutableIntStateOf(-1)
    var shiftHeld by mutableStateOf(false)
    var clip by mutableStateOf<SheetClip.Block?>(null)
    var editSel by mutableStateOf(TextRange(0))
    var filterCol by mutableStateOf<Int?>(null)
    var sourceName by mutableStateOf<String?>(null)
    var password by mutableStateOf<String?>(null)
    var askPassword by mutableStateOf<Boolean?>(null)
    var cellMenu by mutableStateOf<Pair<Int, Int>?>(null)
    var lossWarning by mutableStateOf<List<documents.core.SaveLoss>?>(null)
    var lossAccepted by mutableStateOf(false)
    var lossAfter by mutableStateOf<() -> Unit>({})

    val draftKey = Drafts.key(uri, "xlsx")
    val zoom = ViewZoom(0.5f, 2.5f)
    val undo = mutableStateListOf<Pair<Int, SheetSnap>>()
    val redo = mutableStateListOf<Pair<Int, SheetSnap>>()
    /** Shows a short message; the screen sets it after each composition. */
    var toast: (String) -> Unit = {}
    /** The file's name, for the clipboard's label; the screen sets it after each composition. */
    var title: String = ""
    private val clipboard = ctx.getSystemService(android.content.ClipboardManager::class.java)

    val sheet: Sheet? get() = wb?.sheets?.getOrNull(si)
    val r1: Int get() = if (ancR < 0) selR else minOf(selR, ancR)
    val r2: Int get() = if (ancR < 0) selR else maxOf(selR, ancR)
    val c1: Int get() = if (ancC < 0) selC else minOf(selC, ancC)
    val c2: Int get() = if (ancC < 0) selC else maxOf(selC, ancC)
    val lastRow: Int get() = maxOf(1, sheet?.rows ?: 1) - 1
    val lastCol: Int get() = maxOf(1, sheet?.cols ?: 1) - 1
    /** Whole columns are selected: the range spans every used row (picked with the column headers). */
    val wholeCols: Boolean get() = ancR >= 0 && r1 == 0 && r2 >= lastRow && !(c1 == 0 && c2 >= lastCol && lastRow == 0)
    /** Whole rows are selected. */
    val wholeRows: Boolean get() = ancC >= 0 && c1 == 0 && c2 >= lastCol && !wholeCols

    /** Selects columns [a]..[b] (b = the active one) top to bottom. */
    fun selectCols(a: Int, b: Int) { selR = 0; selC = b; ancR = lastRow; ancC = a }
    fun selectRows(a: Int, b: Int) { selC = 0; selR = b; ancC = lastCol; ancR = a }

    fun push() { sheet?.let { undo.add(si to it.snapshot()); SheetSnap.trim(undo); redo.clear() } }

    /**
     * Runs a macro on a copy of the workbook; what it did is one step for undo. A macro that only reads, or only goes to other cells,
     * leaves no step.
     */
    suspend fun macro(run: documents.core.MacroRun, project: documents.core.MacroProject, policy: documents.core.MacroPolicy, start: documents.core.MacroStart): MacroEnd {
        val w = wb ?: return MacroEnd(null, false)
        if (editing) commit(false)
        val before = withContext(Dispatchers.Default) { w.whole() }; val was = si
        val at = documents.core.MacroCells(si.toUInt(), selR.toUInt(), selC.toUInt(), (if (ancR < 0) selR else ancR).toUInt(), (if (ancC < 0) selC else ancC).toUInt())
        val end = withContext(Dispatchers.IO) { run.onBook(project, policy, start, title, w.engines(before), at) }
        if (end.sheets.isNotEmpty()) {
            w.take(end.sheets)
            undo.add(was to SheetSnap(emptyMap(), emptyMap(), whole = before)); SheetSnap.trim(undo); redo.clear(); dirty = true
        }
        if (end.at != at) {
            si = end.at.sheet.toInt().coerceIn(0, w.sheets.size - 1)
            selR = end.at.row.toInt(); selC = end.at.col.toInt()
            val one = end.at.row == end.at.row2 && end.at.col == end.at.col2
            ancR = if (one) -1 else end.at.row2.toInt(); ancC = if (one) -1 else end.at.col2.toInt()
        }
        return MacroEnd(end.failure, end.save)
    }
    fun undoStep() = step(undo, redo)
    fun redoStep() = step(redo, undo)
    /** The last state of [from] goes back into its sheet (also after the tabs moved), which then shows; [to] gets the state before it. */
    private fun step(from: MutableList<Pair<Int, SheetSnap>>, to: MutableList<Pair<Int, SheetSnap>>) {
        val (at, snap) = from.removeLastOrNull() ?: return
        snap.whole?.let { b ->
            val w = wb ?: return
            to.add(si to SheetSnap(emptyMap(), emptyMap(), whole = w.whole())); SheetSnap.trim(to)
            w.restore(b); si = at.coerceIn(0, w.sheets.size - 1); dirty = true
            return
        }
        val i = wb?.sheets?.indexOfFirst { it === snap.of } ?: return
        val sh = wb?.sheets?.getOrNull(i) ?: return
        to.add(i to sh.snapshot()); SheetSnap.trim(to); sh.restore(snap); si = i; dirty = true
    }
    /** A protected sheet refuses edits (the toggle is in the overflow menu); true when the edit must not go ahead. */
    fun blocked(): Boolean {
        if (sheet?.sheetProtected != true) return false
        toast(ctx.getString(R.string.sheet_protected_msg, ctx.getString(R.string.more_actions), ctx.getString(R.string.unlock))); editing = false; return true   // it said "Protect ✓"
    }
    /** A locked cell on a protected sheet refuses edits; unlocked cells on it stay editable. True = refused. */
    fun blockedEdit(r: Int, c: Int): Boolean {
        val s = sheet
        if (s?.sheetProtected != true || !s.isLocked(r, c)) return false
        toast(ctx.getString(R.string.sheet_cell_locked)); editing = false; return true
    }
    fun blockedRect(ra: Int, ca: Int, rb: Int, cb: Int): Boolean {
        val s = sheet ?: return true
        if (!s.sheetProtected) return false
        for (r in ra..rb) for (c in ca..cb) if (s.isLocked(r, c)) return blockedEdit(r, c)
        return false
    }
    fun blockedRange(): Boolean = blockedRect(r1, c1, r2, c2)
    fun copyCells(): Boolean {
        val s = sheet ?: return false
        val block = SheetClip.copy(s, r1, c1, r2, c2)
        clip = block
        quietly { clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(title, block.text)) }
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
        if (n > 0) { dirty = true; toast(ctx.resources.getQuantityString(R.plurals.sheet_flash_done, n, n)) }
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
    fun commit(moveDown: Boolean = true) {
        val s = sheet ?: return
        if (s.editable(selR, selC) != edit) {
            if (blockedEdit(selR, selC)) { edit = s.editable(selR, selC); return }
            // An entry the cell's validation refuses is not taken: the message says what the cell accepts and editing goes on.
            s.refusal(selR, selC, edit)?.let { v -> toast(refusalMessage(ctx, s, v)); return }
            // A list choice typed in another case is stored as the list has it.
            val typed = s.validationFor(selR, selC)?.takeIf { it.kind == `in`.visheshraghuvanshi.voffice.office.Validation.LIST }
                ?.let { v -> s.choices(v).firstOrNull { it.equals(edit.trim(), ignoreCase = true) } } ?: edit
            push(); s.enter(selR, selC, typed); dirty = true
        }
        editing = false; if (moveDown) { var to = selR + 1; while (!s.rowVisible(to)) to++; selR = to }
    }
}
