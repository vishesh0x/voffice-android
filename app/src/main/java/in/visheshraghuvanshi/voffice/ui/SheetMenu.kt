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

/**
 * The items of the sheet editor's overflow menu: rows and columns, sort, find, charts, rules, flash fill, pivot,
 * sparklines, groups, view and protection, paste special, filter, merge, freeze, print and export. They change
 * [st]; printing and the file pickers for export are the screen's, through the callbacks.
 */
@Composable
internal fun ColumnScope.SheetMoreMenuItems(st: SheetState, onPrint: () -> Unit, onExportPdf: () -> Unit, onExportCsv: () -> Unit, onSaveCopy: () -> Unit) {
    val ctx = LocalContext.current
    val sheet = st.sheet
    var menu by st::menu
    var dirty by st::dirty
    var selR by st::selR
    var selC by st::selC
    var ancR by st::ancR
    var ancC by st::ancC
    var header by st::header
    var showFind by st::showFind
    var showCharts by st::showCharts
    var showCond by st::showCond
    var showValid by st::showValid
    var showPivot by st::showPivot
    var showRowHeight by st::showRowHeight
    var showFormulaBar by st::showFormulaBar
    var showTextCols by st::showTextCols
    var showMultiSort by st::showMultiSort
    var commentCell by st::commentCell
    val docUri = st.docUri
    val r1 = st.r1; val r2 = st.r2; val c1 = st.c1; val c2 = st.c2
    val wholeCols = st.wholeCols; val wholeRows = st.wholeRows
    fun push() = st.push()
    fun toast(s: String) = st.toast(s)
    fun flashFill() = st.flashFill()
    fun insertSparkline(kind: Int) = st.insertSparkline(kind)
    fun groupSelection(rows: Boolean, ungroup: Boolean) = st.groupSelection(rows, ungroup)
    fun pasteSpecial(mode: Int) = st.pasteSpecial(mode)
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.insert_row_above)) }, leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, onClick = { menu = false; sheet?.let { push(); it.insertRow(selR); dirty = true } })
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.delete_row)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; sheet?.let { push(); if (wholeRows) { for (r in r2 downTo r1) it.deleteRow(r); selR = r1; ancR = -1; ancC = -1 } else it.deleteRow(selR); dirty = true } })
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.insert_column_left)) }, leadingIcon = { Icon(Icons.Rounded.ViewColumn, null) }, onClick = { menu = false; sheet?.let { push(); it.insertCol(selC); dirty = true } })
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.delete_column)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; sheet?.let { push(); if (wholeCols) { for (c in c2 downTo c1) it.deleteCol(c); selC = c1; ancR = -1; ancC = -1 } else it.deleteCol(selC); dirty = true } })
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sort_column_a_z)) }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) }, onClick = { menu = false; sheet?.let { push(); it.sortBy(selC, true, header); dirty = true } })
    DropdownMenuItem(enabled = sheet?.sheetProtected != true, text = { Text(stringResource(R.string.sort_column_z_a)) }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) }, onClick = { menu = false; sheet?.let { push(); it.sortBy(selC, false, header); dirty = true } })
    DropdownMenuItem(modifier = Modifier.toggleState(header), text = { Text(stringResource(R.string.row_1_header)) }, trailingIcon = { if (header) Icon(Icons.Rounded.Check, null) }, leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) }, onClick = { header = !header })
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
        DropdownMenuItem(modifier = Modifier.toggleState(sh.showGridlines), text = { Text(stringResource(R.string.table_lines)) }, trailingIcon = { if (sh.showGridlines) Icon(Icons.Rounded.Check, null) }, leadingIcon = { Icon(Icons.Rounded.GridOn, null) }, onClick = { sh.showGridlines = !sh.showGridlines; dirty = true })
        DropdownMenuItem(modifier = Modifier.toggleState(showFormulaBar), text = { Text(stringResource(R.string.formula_bar)) }, trailingIcon = { if (showFormulaBar) Icon(Icons.Rounded.Check, null) }, leadingIcon = { Icon(Icons.Rounded.Functions, null) }, onClick = { showFormulaBar = !showFormulaBar })
        DropdownMenuItem(text = { Text(stringResource(R.string.hide_rows_x, "${r1 + 1}" + if (r2 > r1) "–${r2 + 1}" else "")) }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = {
            menu = false; push(); sh.setRowsHidden(r1, r2, true)
            var nr = r2 + 1; while (!sh.rowVisible(nr)) nr++; selR = nr; ancR = -1; ancC = -1; dirty = true })
        DropdownMenuItem(text = { Text(stringResource(R.string.hide_cols_x, colName(c1) + if (c2 > c1) "–" + colName(c2) else "")) }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, onClick = {
            menu = false; push(); sh.setColsHidden(c1, c2, true)
            var nc = c2 + 1; while (!sh.colVisible(nc)) nc++; selC = nc; ancR = -1; ancC = -1; dirty = true })
        if (sh.hiddenRows.isNotEmpty() || sh.hiddenCols.isNotEmpty())
            DropdownMenuItem(text = { Text(stringResource(R.string.unhide_all_rows_cols)) }, leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, onClick = { menu = false; push(); sh.hiddenRows.clear(); sh.hiddenCols.clear(); dirty = true })
        DropdownMenuItem(text = { Text(stringResource(if (sh.sheetProtected) R.string.unlock else R.string.protect)) }, leadingIcon = { Icon(if (sh.sheetProtected) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null) }, onClick = { menu = false; sh.sheetProtected = !sh.sheetProtected; dirty = true })
        DropdownMenuItem(enabled = !sh.sheetProtected, text = { Text(stringResource(R.string.remove_duplicates)) }, leadingIcon = { Icon(Icons.Rounded.FilterAlt, null) }, onClick = {
            menu = false; push()
            val (dr1, dc1, dr2, dc2) = if (ancR >= 0) listOf(r1, c1, r2, c2) else listOf(0, 0, maxOf(0, sh.rows - 1), maxOf(0, sh.cols - 1))
            val n = removeDuplicates(sh, dr1, dc1, dr2, dc2, header)
            // The messages used to say "N files removed" and, on failure, "Unmerge cells" (the name of a menu item).
            when { n > 0 -> { dirty = true; toast(ctx.resources.getQuantityString(R.plurals.dup_rows_removed, n, n)) }
                n == 0 -> toast(ctx.getString(R.string.dup_none))
                else -> toast(ctx.getString(R.string.dup_merged)) } })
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
    DropdownMenuItem(text = { Text(stringResource(R.string.print)) }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = { menu = false; onPrint() })
    DropdownMenuItem(text = { Text(stringResource(R.string.export_as_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; onExportPdf() })
    DropdownMenuItem(text = { Text(stringResource(R.string.export_sheet_as_csv)) }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = { menu = false; onExportCsv() })
    DropdownMenuItem(text = { Text(stringResource(R.string.save_a_copy_xlsx)) }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { menu = false; onSaveCopy() })
    docUri?.let { u -> DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(u) }) }
}
