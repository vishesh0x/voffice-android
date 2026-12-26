package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.FilterColorCol
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.colName

/**
 * The values of column [col] under the filter's header, each with how often it appears and a tick: ticked values stay shown.
 * Ticking everything takes the column out of the filter.
 */
@Composable
fun FilterSheet(s: Sheet, col: Int, onChange: () -> Unit, onDismiss: () -> Unit) {
    val f = s.filter ?: return
    // Distinct shown texts below the header, numbers in numeric order, then text; empty cells last.
    val counts = remember(col) {
        val m = LinkedHashMap<String, Int>()
        for (r in f.row + 1 until s.rows) { val v = s.shown(r, col); m[v] = (m[v] ?: 0) + 1 }
        m.entries.sortedWith(compareBy({ it.key.isEmpty() }, { it.key.replace(",", "").toDoubleOrNull() == null }, { it.key.replace(",", "").toDoubleOrNull() ?: 0.0 }, { it.key.lowercase() }))
    }
    val picked = remember(col) { mutableStateListOf<String>().also { l -> l.addAll(f.cols[col] ?: counts.map { it.key }) } }
    // Filter by condition: narrows the ticked values to those meeting it (the filter itself stores allowed texts,
    // so this is a snapshot of the current values, like ticking them by hand).
    var condOp by remember(col) { mutableIntStateOf(0) }   // 0 >, 1 <, 2 contains
    var condVal by remember(col) { mutableStateOf("") }
    fun applyCondition() {
        val v = condVal.trim(); if (v.isEmpty()) return
        val n = v.toDoubleOrNull()
        val hits = counts.map { it.key }.filter { shown ->
            when (condOp) {
                0 -> n != null && (shown.replace(",", "").toDoubleOrNull() ?: Double.NaN) > n
                1 -> n != null && (shown.replace(",", "").toDoubleOrNull() ?: Double.NaN) < n
                else -> shown.contains(v, ignoreCase = true)
            }
        }
        picked.clear(); picked.addAll(hits)
    }
    fun apply() {
        val all = counts.all { it.key in picked }
        s.filter = f.copy(cols = if (all) f.cols - col else f.cols + (col to picked.toSet()), otherCols = f.otherCols - col); onChange()
    }
    // Filter by colour: the distinct fill / text colours in the column (the cell's own format, as rowVisible
    // matches it), each with its row count. Picking one stores a FilterColorCol and clears this column's value
    // ticks, as Excel's colour filter replaces the value filter.
    val fillColours = remember(col) {
        val m = LinkedHashMap<Int, Int>()
        for (r in f.row + 1 until s.rows) { val a = s.fmtOf(r, col).fill; m[a] = (m[a] ?: 0) + 1 }
        m.entries.sortedByDescending { it.value }
    }
    val fontColours = remember(col) {
        val m = LinkedHashMap<Int, Int>()
        for (r in f.row + 1 until s.rows) { val a = s.fmtOf(r, col).color; m[a] = (m[a] ?: 0) + 1 }
        m.entries.sortedByDescending { it.value }
    }
    val colourPick = f.colorCols.firstOrNull { it.col == col }?.let { it.color to it.font }
    fun pickColour(argb: Int?, isFont: Boolean) {
        val next = f.colorCols.filter { it.col != col } + if (argb == null) emptyList() else listOf(FilterColorCol(col, argb, isFont))
        picked.clear(); picked.addAll(counts.map { it.key })
        s.filter = f.copy(cols = f.cols - col, colorCols = next, otherCols = f.otherCols - col); onChange()
    }
    // A swipe down or Back cancels, as everywhere else (it applied the ticks, and after Clear it hid every row).
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.filter_column, (s.shown(f.row, col).ifBlank { colName(col) })), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ExTextButton(onClick = { picked.clear(); picked.addAll(counts.map { it.key }) }) { Text(stringResource(R.string.select_all)) }
                    ExTextButton(onClick = { picked.clear() }) { Text(stringResource(R.string.clear)) }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.cond_gt, R.string.cond_lt, R.string.cond_contains).forEachIndexed { k, res ->
                        FilterChip(selected = condOp == k, onClick = { condOp = k }, label = { Text(stringResource(res)) })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(condVal, { condVal = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.cond_value)) })
                    ExTextButton(onClick = { applyCondition() }) { Text(stringResource(R.string.tick_matches)) }
                }
            }
            if (fillColours.size > 1 || fontColours.size > 1 || colourPick != null) item {
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.filter_by_colour), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        if (colourPick != null) ExTextButton(onClick = { pickColour(null, false) }) { Text(stringResource(R.string.filter_clear_colour)) }
                    }
                    listOf(false to fillColours, true to fontColours).forEach { (isFont, colours) ->
                        // The label grows with the text (a fixed 44 x 20dp box cut it), the swatches scroll sideways, each has a 48dp
                        // touch area, a spoken name with its row count, and the selected state (they had no name).
                        if (colours.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(if (isFont) R.string.filter_font_colour else R.string.filter_fill_colour),
                                Modifier.widthIn(min = 44.dp), style = MaterialTheme.typography.labelMedium)
                            colours.take(10).forEach { (argb, n) ->
                                val on = colourPick == (argb to isFont)
                                val name = if (argb == 0) stringResource(R.string.no_colour) else colourName(argb)
                                val desc = pluralStringResource(R.plurals.colour_rows, n, name, n)
                                Row(Modifier.heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
                                    .semantics(mergeDescendants = true) { contentDescription = desc; selected = on }
                                    .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { pickColour(argb, isFont) }.padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(32.dp).clip(MaterialTheme.shapes.small)
                                        .background(if (argb == 0) Color.Transparent else Color(argb))
                                        .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                                        .clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                                        if (argb == 0) Text("∅", style = MaterialTheme.typography.labelMedium)
                                        else if (isFont) Text("A", color = Color(argb), style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text("$n", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            items(counts, key = { it.key }) { (v, n) ->
                val on = v in picked
                Row(Modifier.fillMaxWidth().clickable { if (on) picked.remove(v) else picked.add(v) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, { if (it) picked.add(v) else picked.remove(v) })
                    Text(v.ifEmpty { stringResource(R.string.empty_cells) }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("$n", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                // With nothing ticked the filter would hide every data row: say so and keep Apply off.
                if (picked.isEmpty()) Text(stringResource(R.string.filter_pick_one), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                ExButton(onClick = { apply(); onDismiss() }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(stringResource(R.string.apply)) }
            }
        }
    }
}
