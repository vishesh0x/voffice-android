package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The sheet editor's dialogs that need only a few of its states: go to, pivot table, text to columns, sort by
// several columns, find and replace. The editor keeps the state and does the edit in the callbacks.

/**
 * Go to a cell, a range, a sheet!cell or a named range. [onGo] returns false when the text names nothing (the field
 * then shows the error); [onName] names the current selection with a plain word that is not a reference yet.
 */
@Composable
internal fun GoToDialog(sheetName: String, initial: String, names: Map<String, String>, onDismiss: () -> Unit,
                        onGo: (String) -> Boolean, onName: (String) -> Unit) {
    var q by remember { mutableStateOf(initial) }; var bad by remember { mutableStateOf(false) }
    fun go() { if (!onGo(q)) bad = true }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.go_to_cell)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(q, { q = it; bad = false }, singleLine = true, isError = bad, label = { Text("A1 · A1:C9 · $sheetName!A1") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { go() }))
            val named = names.keys.sorted()
            if (named.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                named.forEach { n -> SuggestionChip(onClick = { q = n }, label = { Text(n, maxLines = 1) }) }
            }
        } },
        confirmButton = { Row {
            // A plain word that is not a reference yet can name the current selection, for later go-to.
            if (q.trim().matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) && resolveGoTo(q, names) == null)
                ExTextButton(onClick = { onName(q) }) { Text(stringResource(R.string.add)) }
            ExTextButton(onClick = { go() }) { Text(stringResource(R.string.ok)) }
        } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * A pivot table of rows [pr1]..[pr2] and columns [pc1]..[pc2] of [sh] (the first row names the fields). [onCreate]
 * gets the new sheet with the result; [nameOk] says whether a sheet name is free.
 */
@Composable
internal fun PivotDialog(sh: Sheet, pr1: Int, pc1: Int, pr2: Int, pc2: Int, nameOk: (String) -> Boolean, onDismiss: () -> Unit, onCreate: (Sheet) -> Unit) {
    val ctx = LocalContext.current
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
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.sheet_pivot)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fieldPick(R.string.sheet_pivot_rows, rowF, false) { rowF = it }
            fieldPick(R.string.sheet_pivot_cols, colF, true) { colF = it }
            fieldPick(R.string.sheet_pivot_values, valF, false) { valF = it }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.sheet_pivot_sum, R.string.sheet_pivot_count, R.string.sheet_pivot_average, R.string.sheet_pivot_min, R.string.sheet_pivot_max)
                    .forEachIndexed { k, res -> FilterChip(selected = agg == k, onClick = { agg = k }, label = { Text(stringResource(res)) }) }
            }
        } },
        confirmButton = { ExTextButton(onClick = {
            onDismiss()
            val data = (pr1 + 1..pr2).map { r -> (pc1..pc2).map { c -> sh.shown(r, c) } }
            var nm = ctx.getString(R.string.sheet_pivot_sheet); var k = 2
            while (!nameOk(nm)) nm = ctx.getString(R.string.sheet_pivot_sheet) + " " + k++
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
            onCreate(out)
        }) { Text(stringResource(R.string.pivot_create)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Splits the text of the selected column at a delimiter; [onSplit] gets the delimiter. */
@Composable
internal fun TextToColumnsDialog(column: String, onDismiss: () -> Unit, onSplit: (Char) -> Unit) {
    var delim by remember { mutableIntStateOf(0) }
    // Named choices (the chips showed only ",", ";", "⇥", "␣", "|"), and the title names the column that is split.
    val delims = listOf(',' to R.string.delim_comma, ';' to R.string.delim_semicolon, '\t' to R.string.delim_tab, ' ' to R.string.delim_space, '|' to R.string.delim_bar)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.split_column_title, column)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.split_at), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                delims.forEachIndexed { k, (_, label) -> FilterChip(selected = delim == k, onClick = { delim = k }, label = { Text(stringResource(label)) }) }
            }
        } },
        confirmButton = { ExTextButton(onClick = { onDismiss(); onSplit(delims[delim].first) }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Sort by up to three columns, each with a direction; [onSort] gets the keys (column index, ascending), blank keys left out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MultiSortDialog(firstCol: Int, colCount: Int = firstCol + 1, labelOf: (Int) -> String = { colName(it) }, onDismiss: () -> Unit, onSort: (List<Pair<Int, Boolean>>) -> Unit) {
    // Each key is picked from a list of the columns with their header text ("B · Q1"): typing a letter was the only way before.
    val cols = remember { mutableStateListOf(firstCol, -1, -1) }
    val dirs = remember { mutableStateListOf(true, true, true) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.sort_by_columns)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (k in 0..2) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                var open by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(open, { open = it }, Modifier.weight(1f)) {
                    OutlinedTextField(if (cols[k] < 0) stringResource(R.string.none) else labelOf(cols[k]), {}, readOnly = true, singleLine = true,
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                        label = { Text(stringResource(R.string.sort_column_n, k + 1)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
                    ExposedDropdownMenu(open, { open = false }, border = menuEdge()) {
                        if (k > 0) DropdownMenuItem(text = { Text(stringResource(R.string.none)) }, onClick = { cols[k] = -1; open = false })
                        for (c in 0 until colCount.coerceAtLeast(1)) DropdownMenuItem(text = { Text(labelOf(c)) }, onClick = { cols[k] = c; open = false })
                    }
                }
                FilterChip(selected = dirs[k], onClick = { dirs[k] = !dirs[k] }, label = { Text(stringResource(if (dirs[k]) R.string.sort_a_z else R.string.sort_z_a)) })
            }
        } },
        confirmButton = { ExTextButton(onClick = {
            onDismiss()
            onSort(cols.mapIndexedNotNull { k, c -> if (c < 0) null else c to dirs[k] })
        }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Find and replace in [sh]. Find next goes to the first match after ([selR], [selC]) through [onJump]; [onReplaceAll]
 * gets the text to find and the new text, and closes the dialog when it replaces.
 */
@Composable
internal fun FindReplaceDialog(sh: Sheet, selR: Int, selC: Int, onDismiss: () -> Unit, onJump: (Int, Int) -> Unit, onReplaceAll: (String, String) -> Unit) {
    var q by remember { mutableStateOf("") }; var rep by remember { mutableStateOf("") }
    var at by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Found off the main thread after a short pause in a large sheet (each cell's shown value can need a formula worked out).
    val hits by produceState(emptyList<Pair<Int, Int>>(), q) {
        if (q.isEmpty()) { value = emptyList(); return@produceState }
        if (sh.cells.size > 20_000) kotlinx.coroutines.delay(250)
        value = withContext(Dispatchers.Default) { findCells(sh, q, FIND_LIMIT) }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.find_and_replace)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(q, { q = it }, singleLine = true, label = { Text(stringResource(R.string.find)) },
                supportingText = { if (q.isNotEmpty() && hits.isEmpty()) Text(stringResource(R.string.no_matches)) else if (hits.size >= FIND_LIMIT) Text(stringResource(R.string.matches_many, FIND_LIMIT - 1)) else if (hits.isNotEmpty()) Text(pluralStringResource(R.plurals.matches, hits.size, hits.size)) })
            OutlinedTextField(rep, { rep = it }, singleLine = true, label = { Text(stringResource(R.string.replace_with)) })
            // The dialog covers the grid, so the match that Find next selected is shown here: which one, its cell and its text.
            at?.takeIf { it in hits }?.let { (r, c) ->
                Text(stringResource(R.string.find_at_cell, hits.indexOf(r to c) + 1, hits.size, refName(r, c), sh.shown(r, c).take(80)),
                    Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        } },
        confirmButton = { Row {
            ExTextButton(enabled = hits.isNotEmpty(), onClick = {
                val (fr, fc) = at ?: (selR to selC)
                val next = hits.firstOrNull { (r, c) -> r > fr || (r == fr && c > fc) } ?: hits.first()
                at = next
                onJump(next.first, next.second)
            }) { Text(stringResource(R.string.find_next)) }
            ExTextButton(enabled = hits.isNotEmpty(), onClick = { onReplaceAll(q, rep) }) { Text(stringResource(R.string.replace_all)) }
        } }, dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}


/** The comment of cell ([cr], [cc]) of [sh]: add, change or delete it. */
@Composable
internal fun CommentDialog(st: SheetState, sh: Sheet, cr: Int, cc: Int) {
    var commentCell by st::commentCell
    var dirty by st::dirty
    fun push() = st.push()
    var text by remember(cr, cc) { mutableStateOf(sh.commentAt(cr, cc)) }
    AlertDialog(onDismissRequest = { commentCell = null }, title = { Text(stringResource(R.string.comments) + " · " + refName(cr, cc)) },
        text = { OutlinedTextField(text, { text = it }, label = { Text(stringResource(R.string.add_comment)) }, minLines = 2) },
        confirmButton = { ExTextButton(onClick = { push(); sh.setComment(cr, cc, text.trim()); dirty = true; commentCell = null }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { Row {
            if (sh.commentAt(cr, cc).isNotEmpty()) ExTextButton(onClick = { push(); sh.setComment(cr, cc, ""); dirty = true; commentCell = null }) { Text(stringResource(R.string.delete)) }
            ExTextButton(onClick = { commentCell = null }) { Text(stringResource(R.string.cancel)) }
        } })
}

/** A custom number format (an Excel format code) for the selected cells. */
@Composable
internal fun CustomFormatDialog(st: SheetState, sh: Sheet, initial: String) {
    var customFmtText by st::customFmtText
    var dirty by st::dirty
    val r1 = st.r1; val r2 = st.r2; val c1 = st.c1; val c2 = st.c2
    fun push() = st.push()
    fun blocked(): Boolean = st.blocked()
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = { customFmtText = null }, title = { Text(stringResource(R.string.sheet_num_custom)) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text(stringResource(R.string.sheet_num_custom_hint)) },
            supportingText = { Text(fmtNumExt(1234.5, 16, text)) }) },
        confirmButton = { ExTextButton(onClick = {
            customFmtText = null
            if (!blocked()) { push(); for (r in r1..r2) for (c in c1..c2) sh.setFmt(r, c, sh.fmtOf(r, c).copy(num = 16, numFmt = text.trim())); dirty = true }
        }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { ExTextButton(onClick = { customFmtText = null }) { Text(stringResource(R.string.cancel)) } })
}

/** The height of the selected rows, in points (empty: the default height). */
@Composable
internal fun RowHeightDialog(st: SheetState, sh: Sheet) {
    var showRowHeight by st::showRowHeight
    var dirty by st::dirty
    val selR = st.selR
    val r1 = st.r1; val r2 = st.r2
    fun push() = st.push()
    fun blocked(): Boolean = st.blocked()
    var text by remember { mutableStateOf(sh.rowHeights[selR]?.let { fmt(it.toDouble()) } ?: "") }
    AlertDialog(onDismissRequest = { showRowHeight = false }, title = { Text(stringResource(R.string.sheet_row_height)) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), label = { Text(stringResource(R.string.sheet_row_height_pt)) }) },
        confirmButton = { ExTextButton(onClick = {
            showRowHeight = false
            if (!blocked()) { push(); val pt = text.trim().toFloatOrNull()
                for (r in r1..r2) if (pt == null || pt <= 0f) sh.rowHeights.remove(r) else sh.rowHeights[r] = pt.coerceIn(1f, 409f)
                dirty = true }
        }) { Text(stringResource(R.string.apply)) } },
        dismissButton = { ExTextButton(onClick = { showRowHeight = false }) { Text(stringResource(R.string.cancel)) } })
}

/** A new name for the sheet [sh]; a name another sheet has is refused. */
@Composable
internal fun RenameSheetDialog(st: SheetState, sh: Sheet) {
    val wb = st.wb
    var renaming by st::renaming
    var dirty by st::dirty
    var name by remember { mutableStateOf(sh.name) }
    val ok = name.trim() == sh.name || wb!!.nameOk(name, sh)
    AlertDialog(onDismissRequest = { renaming = -1 }, title = { Text(stringResource(R.string.rename)) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, isError = !ok, label = { Text(stringResource(R.string.sheet_name)) },
            supportingText = { if (!ok) Text(stringResource(R.string.sheet_name_taken)) }) },
        confirmButton = { ExTextButton(enabled = ok, onClick = { if (name.trim() != sh.name) { wb!!.renameSheet(sh, name); dirty = true }; renaming = -1 }) { Text(stringResource(R.string.rename)) } },
        dismissButton = { ExTextButton(onClick = { renaming = -1 }) { Text(stringResource(R.string.cancel)) } })
}
