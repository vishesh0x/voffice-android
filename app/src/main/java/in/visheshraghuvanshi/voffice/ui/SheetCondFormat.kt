package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.CondRule
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.refName

/** Excel's standard highlight looks: (fill, text colour, bold). */
private val condPresets = listOf(
    Triple(0xFFFFC7CE.toInt(), 0xFF9C0006.toInt(), false),
    Triple(0xFFFFEB9C.toInt(), 0xFF9C5700.toInt(), false),
    Triple(0xFFC6EFCE.toInt(), 0xFF006100.toInt(), false),
    Triple(0, 0xFFC00000.toInt(), false),
    Triple(0, 0, true),
)
private val condPresetNames = listOf(R.string.cond_light_red, R.string.cond_yellow, R.string.cond_green, R.string.cond_red_text, R.string.cond_bold)
private val condOpNames = listOf(R.string.cond_gt, R.string.cond_lt, R.string.cond_ge, R.string.cond_le, R.string.cond_eq, R.string.cond_ne,
    R.string.cond_between, R.string.cond_not_between, R.string.cond_contains, R.string.cond_blank, R.string.cond_not_blank)

/** A sample of how a rule draws a cell ("Aa" on its fill, in its colour). */
@Composable
private fun CondSwatch(fill: Int, color: Int, bold: Boolean) {
    val bg = if (fill != 0) Color(fill) else MaterialTheme.colorScheme.surface
    Box(Modifier.size(width = 44.dp, height = 32.dp).clip(MaterialTheme.shapes.small).background(bg), contentAlignment = Alignment.Center) {
        Text("Aa", color = if (color != 0) Color(color) else if (fill != 0) Color(0xFF1A1917) else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (bold) FontWeight.Bold else null, style = MaterialTheme.typography.labelLarge)
    }
}

/** Bar colours and colour-scale presets (low, mid, high; mid 0 = two-colour). */
private val condBarColors = listOf(0xFF638EC6.toInt(), 0xFF63C384.toInt(), 0xFFFFB84D.toInt(), 0xFFF8696B.toInt())
private val condScales = listOf(
    Triple(0xFFF8696B.toInt(), 0xFFFFEB84.toInt(), 0xFF63BE7B.toInt()),
    Triple(0xFF63BE7B.toInt(), 0xFFFFEB84.toInt(), 0xFFF8696B.toInt()),
    Triple(0xFF638EC6.toInt(), 0xFFFFFFFF.toInt(), 0xFFF8696B.toInt()),
    Triple(0xFFFFFFFF.toInt(), 0, 0xFF638EC6.toInt()),
)
private val condKindNames = listOf(R.string.cond_highlight, R.string.cond_data_bar, R.string.cond_colour_scale, R.string.cond_icon_set, R.string.cond_top_bottom)

@Composable
private fun condText(r: CondRule): String {
    when (r.kind) {
        1 -> return stringResource(R.string.cond_data_bar)
        2 -> return stringResource(R.string.cond_colour_scale)
        3 -> return stringResource(R.string.cond_icon_set)
        4 -> return when (r.op) {
            1 -> stringResource(R.string.cond_bottom_n, r.v1.ifBlank { "10" } + if (r.v2 == "%") "%" else "")
            2 -> stringResource(R.string.cond_above_avg)
            3 -> stringResource(R.string.cond_below_avg)
            else -> stringResource(R.string.cond_top_n, r.v1.ifBlank { "10" } + if (r.v2 == "%") "%" else "")
        }
    }
    val op = stringResource(condOpNames.getOrElse(r.op) { R.string.cond_gt })
    val v = when (r.op) { CondRule.BLANK, CondRule.NOT_BLANK -> ""; CondRule.BETWEEN, CondRule.NOT_BETWEEN -> " ${r.v1} – ${r.v2}"; else -> " “${r.v1}”" }
    return op + v
}

/**
 * Conditional formatting for [sheet]: the rules it has (with a sample and a delete button) and a form that adds one for a range,
 * prefilled with [initialRange]. [beforeChange] runs before every change (undo), [onChanged] after.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CondFormatSheet(sheet: Sheet, initialRange: String, beforeChange: () -> Unit, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var range by remember { mutableStateOf(initialRange) }
    var op by remember { mutableIntStateOf(CondRule.GT) }
    var v1 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    var look by remember { mutableIntStateOf(0) }
    var kind by remember { mutableIntStateOf(0) }   // 0 highlight, 1 data bar, 2 colour scale, 3 icon set, 4 top/bottom
    var rankOp by remember { mutableIntStateOf(0) }   // 0 top, 1 bottom, 2 above average, 3 below average
    var iconStyle by remember { mutableIntStateOf(0) }   // 0 arrows, 1 circles
    var error by remember { mutableStateOf<String?>(null) }
    var opMenu by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
    var added by remember { mutableStateOf<String?>(null) }   // Add gave no sign that the rule was made
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text(stringResource(R.string.conditional_formatting), style = MaterialTheme.typography.titleLarge) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(range, { range = it; error = null }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.cond_apply_to)) },
                        isError = error != null, supportingText = { Text(error ?: stringResource(R.string.cond_range_hint)) })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        condKindNames.forEachIndexed { k, res -> FilterChip(selected = kind == k, onClick = { kind = k; look = 0; error = null }, label = { Text(stringResource(res)) }) }
                    }
                    if (kind == 0) ExposedDropdownMenuBox(opMenu, { opMenu = it }) {
                        OutlinedTextField(stringResource(condOpNames[op]), {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable), readOnly = true,
                            label = { Text(stringResource(R.string.cond_when_cell)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(opMenu) })
                        ExposedDropdownMenu(opMenu, { opMenu = false }) {
                            condOpNames.forEachIndexed { k, res -> DropdownMenuItem(text = { Text(stringResource(res)) }, onClick = { op = k; opMenu = false; error = null }) }
                        }
                    }
                    if (kind == 0 && op != CondRule.BLANK && op != CondRule.NOT_BLANK) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(v1, { v1 = it; error = null }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(if (op == CondRule.BETWEEN || op == CondRule.NOT_BETWEEN) R.string.cond_from else R.string.cond_value)) })
                        if (op == CondRule.BETWEEN || op == CondRule.NOT_BETWEEN)
                            OutlinedTextField(v2, { v2 = it; error = null }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.cond_to)) })
                    }
                    if (kind == 1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(v1, { v1 = it; error = null }, Modifier.weight(1f), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), label = { Text(stringResource(R.string.cond_min)) })
                        OutlinedTextField(v2, { v2 = it; error = null }, Modifier.weight(1f), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), label = { Text(stringResource(R.string.cond_max)) })
                    }
                    if (kind == 3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = iconStyle == 0, onClick = { iconStyle = 0 }, label = { Text("▲ ● ▼  " + stringResource(R.string.cond_icons_arrows)) })
                        FilterChip(selected = iconStyle == 1, onClick = { iconStyle = 1 }, label = { Text("○ ◐ ●  " + stringResource(R.string.cond_icons_circles)) })
                        FilterChip(selected = iconStyle == 2, onClick = { iconStyle = 2 }, label = { Text("⚐ ⚑ ⚑  " + stringResource(R.string.cond_icons_flags)) })
                    }
                    if (kind == 4) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = rankOp == 0, onClick = { rankOp = 0 }, label = { Text(stringResource(R.string.cond_top_n, "")) })
                            FilterChip(selected = rankOp == 1, onClick = { rankOp = 1 }, label = { Text(stringResource(R.string.cond_bottom_n, "")) })
                            FilterChip(selected = rankOp == 2, onClick = { rankOp = 2 }, label = { Text(stringResource(R.string.cond_above_avg)) })
                            FilterChip(selected = rankOp == 3, onClick = { rankOp = 3 }, label = { Text(stringResource(R.string.cond_below_avg)) })
                        }
                        if (rankOp <= 1) OutlinedTextField(v1, { v1 = it; error = null }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number), label = { Text(stringResource(R.string.cond_count)) })
                    }
                    if (kind != 3) Text(stringResource(R.string.cond_look), style = MaterialTheme.typography.labelLarge)
                    if (kind == 0 || kind == 4) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        condPresets.forEachIndexed { k, (f, c, b) ->
                            FilterChip(selected = look == k, onClick = { look = k }, leadingIcon = { CondSwatch(f, c, b) }, label = { Text(stringResource(condPresetNames[k])) })
                        }
                    }
                    if (kind == 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        condBarColors.forEachIndexed { k, col ->
                            // Each colour choice is said by name and as selected (TalkBack heard nothing useful).
                            val name = colourName(col)
                            Box(Modifier.size(width = 52.dp, height = 48.dp).semantics { contentDescription = name; selected = look == k }.clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .then(if (look == k) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)) else Modifier)
                                .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { look = k }, contentAlignment = Alignment.CenterStart) {
                                Box(Modifier.fillMaxWidth(0.65f).height(18.dp).background(Color(col)))
                            }
                        }
                    }
                    if (kind == 2) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        condScales.forEachIndexed { k, (lo, mid, hi) ->
                            val names = listOf(lo, mid, hi).filter { it != 0 }.map { colourName(it) }.joinToString(" – ")
                            FilterChip(selected = look == k, onClick = { look = k }, label = { Text("") }, modifier = Modifier.semantics { contentDescription = names }, leadingIcon = {
                                Row { listOf(lo, mid, hi).filter { it != 0 }.forEach { col -> Box(Modifier.size(width = 16.dp, height = 20.dp).background(Color(col))) } }
                            })
                        }
                    }
                    ExButton(onClick = {
                        val r = parseRange(range.trim().let { if (':' in it) it else "$it:$it" })
                        val needs2 = op == CondRule.BETWEEN || op == CondRule.NOT_BETWEEN
                        val needs1 = op != CondRule.BLANK && op != CondRule.NOT_BLANK
                        when {
                            r == null -> error = ctx.getString(R.string.use_a_range)
                            kind == 0 && (needs1 && v1.isBlank() || needs2 && v2.isBlank()) -> error = ctx.getString(R.string.cond_needs_value)
                            kind == 0 && (op in CondRule.GT..CondRule.LE || needs2) ->
                                if (v1.trim().toDoubleOrNull() == null || needs2 && v2.trim().toDoubleOrNull() == null) error = ctx.getString(R.string.cond_needs_number)
                            kind == 1 && (v1.isNotBlank() && v1.trim().toDoubleOrNull() == null || v2.isNotBlank() && v2.trim().toDoubleOrNull() == null) ->
                                error = ctx.getString(R.string.cond_needs_number)
                            kind == 4 && v1.isNotBlank() && v1.trim().removeSuffix("%").toDoubleOrNull() == null -> error = ctx.getString(R.string.cond_needs_number)
                        }
                        if (error == null && r != null) {
                            beforeChange()
                            sheet.cond += when (kind) {
                                1 -> CondRule(r[0], r[1], r[2], r[3], 0, v1.trim(), v2.trim(), condBarColors[look.coerceIn(condBarColors.indices)], 0, false, kind = 1)
                                2 -> condScales[look.coerceIn(condScales.indices)].let { (lo, mid, hi) ->
                                    CondRule(r[0], r[1], r[2], r[3], 0, if (mid == 0) "" else "50", "", lo, 0, false, kind = 2, color2 = mid, color3 = hi) }
                                3 -> CondRule(r[0], r[1], r[2], r[3], iconStyle, "", "", 0, 0, false, kind = 3)
                                4 -> condPresets[look].let { (f, c, b) ->
                                    val spec = v1.trim()
                                    CondRule(r[0], r[1], r[2], r[3], rankOp, spec.removeSuffix("%").ifBlank { "10" },
                                        if (spec.endsWith("%")) "%" else "", f, c, b, kind = 4) }
                                else -> condPresets[look].let { (f, c, b) ->
                                    CondRule(r[0], r[1], r[2], r[3], op, if (needs1) v1.trim() else "", if (needs2) v2.trim() else "", f, c, b) }
                            }
                            onChanged(); v1 = ""; v2 = ""; added = ctx.getString(R.string.rule_added)
                        }
                    }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.cond_add_rule)) }
                    added?.let { Text(it, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
            if (sheet.cond.isNotEmpty()) item { Text(stringResource(R.string.cond_rules_first_wins), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(sheet.cond.toList()) { rule ->
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (rule.kind) {
                            1 -> Box(Modifier.size(width = 44.dp, height = 32.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.CenterStart) {
                                Box(Modifier.fillMaxWidth(0.65f).height(18.dp).background(Color(rule.fill))) }
                            2 -> Row(Modifier.clip(MaterialTheme.shapes.small)) {
                                listOf(rule.fill, rule.color2, rule.color3).filter { it != 0 }.forEach { col -> Box(Modifier.size(width = 15.dp, height = 32.dp).background(Color(col))) } }
                            3 -> Text(when (rule.op) { 1 -> "●"; 2 -> "⚑"; else -> "▲" }, color = Color(0xFF2E7D32), style = MaterialTheme.typography.titleMedium)
                            else -> CondSwatch(rule.fill, rule.color, rule.bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(condText(rule), style = MaterialTheme.typography.titleSmall)
                            Text(refName(rule.r1, rule.c1) + if (rule.r1 != rule.r2 || rule.c1 != rule.c2) ":" + refName(rule.r2, rule.c2) else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ExIconButton(onClick = { beforeChange(); sheet.cond.remove(rule); onChanged() }) { Icon(Icons.Rounded.Delete, stringResource(R.string.cond_delete_rule)) }
                    }
                }
            }
        }
    }
}

/*
 * Pure-Kotlin equivalents of the sheet_tools / sheet_analysis FFI helpers (dataBarFractions, colorScaleColors,
 * iconBuckets, rankMatches, sparklinePoints/Bars, flashFill, pivotTable). The FFI files in voffice-core are still
 * stubs, so the UI codes against these; each mirrors the intended core rule so swapping in the FFI later is a
 * one-line change per call site. CondRule kinds: 0 highlight (op/v1/v2/fill/color/bold), 1 data bar
 * (fill = bar colour, v1/v2 = optional min/max), 2 colour scale (fill/color2/color3 = low/mid/high, color2 0 =
 * two-colour, v1/v2 = optional min/max), 3 icon set (v1 = "0" arrows / "1" circles, three buckets by value),
 * 4 top/bottom (op 0 top, 1 bottom, 2 above average, 3 below average; v1 = count, v2 = "%" for percent).
 * Colour scale v1 is the mid percentile (blank = two-colour); icon set op is the set id (0 arrows, 1 circles,
 * 2 flags) and v1 optional comma thresholds. This is the sheet.rs encoding the model documents.
 */

/** Numeric extent of a rule's range, for data bars, colour scales, icons and top/bottom ranks. */
internal class CondStats(val min: Double, val max: Double, val sorted: List<Double>)

internal fun condStats(sheet: Sheet, rule: CondRule): CondStats? {
    val vals = ArrayList<Double>()
    var scanned = 0
    for (r in rule.r1..rule.r2) for (c in rule.c1..rule.c2) {
        if (++scanned > 100_000) break
        (sheet.value(r, c) as? Double)?.let { if (it.isFinite()) vals += it }
    }
    if (vals.isEmpty()) return null
    vals.sort()
    return CondStats(vals.first(), vals.last(), vals)
}

/** Where [v] sits between [min] and [max] as 0..1 (a flat range is half full). */
internal fun dataBarFraction(v: Double, min: Double, max: Double): Float =
    if (max <= min) 0.5f else ((v - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()

internal fun lerpArgb(a: Int, b: Int, t: Float): Int {
    fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(a shr 16 and 0xFF, b shr 16 and 0xFF) shl 16) or
        (ch(a shr 8 and 0xFF, b shr 8 and 0xFF) shl 8) or ch(a and 0xFF, b and 0xFF)
}

/** Colour-scale background for [v]: low→mid→high (mid 0 = straight low→high; [midValue] is where mid sits). */
internal fun colorScaleArgb(v: Double, min: Double, max: Double, low: Int, mid: Int, high: Int, midValue: Double? = null): Int {
    if (mid == 0) return lerpArgb(low, high, dataBarFraction(v, min, max))
    val mv = midValue?.takeIf { it > min && it < max } ?: (min + max) / 2
    return if (v <= mv) lerpArgb(low, mid, dataBarFraction(v, min, mv))
        else lerpArgb(mid, high, dataBarFraction(v, mv, max))
}

/** Icon bucket 0 (lowest) .. [buckets]-1 for [v] in [min]..[max]. */
internal fun iconBucket(v: Double, min: Double, max: Double, buckets: Int = 3): Int =
    (dataBarFraction(v, min, max) * buckets).toInt().coerceIn(0, buckets - 1)

/** Top/bottom/average match for [v] in [sorted]: [op] 0 top, 1 bottom, 2 above average, 3 below; ties at the cut all match. */
internal fun rankMatches(sorted: List<Double>, v: Double, op: Int, count: Int, percent: Boolean): Boolean {
    if (sorted.isEmpty()) return false
    return when (op) {
        2 -> v > sorted.average()
        3 -> v < sorted.average()
        else -> {
            val n = if (percent) count / 100.0 * sorted.size else count.toDouble()
            val k = kotlin.math.ceil(n).toInt().coerceIn(1, sorted.size)
            if (op == 1) v <= sorted[k - 1] else v >= sorted[sorted.size - k]
        }
    }
}

/** Sparkline values as 0..1 heights (flat data sits in the middle); non-finite values become gaps (NaN). */
internal fun sparklineFractions(values: List<Double>): List<Float> {
    val finite = values.filter { it.isFinite() }
    if (finite.isEmpty()) return values.map { Float.NaN }
    val lo = finite.min(); val hi = finite.max()
    return values.map { if (!it.isFinite()) Float.NaN else dataBarFraction(it, lo, hi) }
}

/** Indian digit grouping (lakh/crore) with two decimals, as rupee formats are written in India. */
private fun indianMoney(v: Double): String {
    val raw = "%.2f".format(java.util.Locale.US, kotlin.math.abs(v))
    val (whole, frac) = raw.split('.')
    val grouped = if (whole.length <= 3) whole else {
        val tail = whole.takeLast(3); var head = whole.dropLast(3); val parts = ArrayList<String>()
        while (head.length > 2) { parts += head.takeLast(2); head = head.dropLast(2) }
        if (head.isNotEmpty()) parts += head
        (parts.reversed() + tail).joinToString(",")
    }
    return "$grouped.$frac"
}

private fun timeText(v: Double): String {
    val secs = ((v - kotlin.math.floor(v)) * 86_400).toLong().coerceIn(0, 86_399)
    return "%02d:%02d:%02d".format(java.util.Locale.US, secs / 3600, secs / 60 % 60, secs % 60)
}

private fun fractionText(v: Double): String {
    val sign = if (v < 0) "-" else ""; val a = kotlin.math.abs(v)
    var bestN = 0L; var bestD = 1L; var bestErr = Double.MAX_VALUE
    for (d in 1..64) { val n = kotlin.math.round(a * d).toLong(); val err = kotlin.math.abs(a - n.toDouble() / d)
        if (err < bestErr) { bestErr = err; bestN = n; bestD = d.toLong() } }
    val whole = bestN / bestD; val rem = bestN % bestD
    return sign + when { rem == 0L -> "$whole"; whole == 0L -> "$rem/$bestD"; else -> "$whole $rem/$bestD" }
}

/** A small Excel custom-format engine: sections pos;neg;zero, 0/#/. placeholders, thousands commas, %, quoted literals. */
internal fun fmtCustom(v: Double, pattern: String): String {
    val sections = ArrayList<String>(); var cur = StringBuilder(); var quoted = false
    for (ch in pattern) when {
        ch == '"' -> { quoted = !quoted; cur.append(ch) }
        ch == ';' && !quoted -> { sections += cur.toString(); cur = StringBuilder() }
        else -> cur.append(ch)
    }
    sections += cur.toString()
    val sec = when { v < 0 && sections.size > 1 -> sections[1]; v == 0.0 && sections.size > 2 -> sections[2]; else -> sections[0] }
    val core = Regex("[0#][0#,.]*").find(sec) ?: return sec.replace("\"", "")
    val numPat = core.value
    val decimals = numPat.substringAfter('.', "").count { it == '0' || it == '#' }
    val minWhole = numPat.substringBefore('.').count { it == '0' }
    val scaled = kotlin.math.abs(v) * if (sec.contains('%')) 100.0 else 1.0
    var num = if (numPat.contains(',')) "%,.${decimals}f".format(java.util.Locale.US, scaled)
        else "%.${decimals}f".format(java.util.Locale.US, scaled)
    if (!numPat.contains(',')) num = num.padStart(minWhole + if (decimals > 0) decimals + 1 else 0, '0')
    val out = (sec.substring(0, core.range.first) + num + sec.substring(core.range.last + 1)).replace("\"", "")
    return if (v < 0 && sections.size == 1) "-$out" else out
}

/**
 * Number formats beyond the original six. Codes: 6 rupee, 7 dollar, 8 time, 9 date+time, 10 fraction,
 * 11 scientific, 12 text, 13 0.00%, 14 accounting (dollars, negatives in brackets), 15 red negatives
 * (the red itself is applied by the grid), 16 custom ([numFmt] is the pattern).
 */
internal fun fmtNumExt(v: Double, num: Int, numFmt: String): String = when (num) {
    6 -> (if (v < 0) "-₹" else "₹") + indianMoney(v)
    7 -> (if (v < 0) "-\$" else "\$") + "%,.2f".format(java.util.Locale.US, kotlin.math.abs(v))
    8 -> timeText(v)
    9 -> (`in`.visheshraghuvanshi.voffice.office.dateText(v) ?: "") + " " + timeText(v)
    10 -> fractionText(v)
    11 -> "%.2E".format(java.util.Locale.US, v)
    12 -> `in`.visheshraghuvanshi.voffice.office.fmt(v)
    13 -> "%.2f%%".format(java.util.Locale.US, v * 100)
    14 -> if (v == 0.0) "\$ —" else if (v < 0) "\$ (%,.2f)".format(java.util.Locale.US, kotlin.math.abs(v)) else "\$ %,.2f".format(java.util.Locale.US, v)
    15 -> (if (v < 0) "-" else "") + "%,.2f".format(java.util.Locale.US, kotlin.math.abs(v))
    16 -> if (numFmt.isBlank()) `in`.visheshraghuvanshi.voffice.office.fmt(v) else fmtCustom(v, numFmt)
    else -> `in`.visheshraghuvanshi.voffice.office.fmtNum(v, num)
}

/**
 * Flash fill: infer the transform behind [examples] (source → typed result) and apply it to [sources].
 * Tries word/delimiter extraction, case changes, initials, digit/letter extraction and fixed-length
 * prefix/suffix; a candidate must reproduce every example exactly. Null when nothing fits.
 */
internal fun flashFillInfer(examples: List<Pair<String, String>>, sources: List<String>): List<String?>? {
    if (examples.isEmpty()) return null
    fun words(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    fun title(s: String) = words(s).joinToString(" ") { it.lowercase().replaceFirstChar { ch -> ch.uppercase() } }
    val cands = ArrayList<(String) -> String?>()
    fun add(f: (String) -> String?) { cands += f }
    fun addCased(f: (String) -> String?) {
        add(f); add { f(it)?.uppercase() }; add { f(it)?.lowercase() }; add { f(it)?.let(::title) }
        add { f(it)?.replaceFirstChar { ch -> ch.uppercase() } }
    }
    addCased { it }
    for (i in 0..5) { addCased { words(it).getOrNull(i) }; addCased { words(it).getOrNull(words(it).size - 1 - i) } }
    add { words(it).joinToString("") { w -> w.first().uppercase() } }
    add { words(it).joinToString(".") { w -> w.first().uppercase() } + if (words(it).isEmpty()) "" else "." }
    for (d in listOf(' ', ',', ';', ':', '@', '-', '/', '|', '_', '.', '(', ')')) {
        addCased { if (d in it) it.substringBefore(d).trim().ifEmpty { null } else null }
        addCased { if (d in it) it.substringAfter(d).trim().ifEmpty { null } else null }
        addCased { if (d in it) it.substringAfterLast(d).trim().ifEmpty { null } else null }
        for (i in 0..4) addCased { s -> s.split(d).getOrNull(i)?.trim()?.ifEmpty { null } }
    }
    add { it.filter { ch -> ch.isDigit() }.ifEmpty { null } }
    add { it.filter { ch -> ch.isLetter() }.ifEmpty { null } }
    add { it.filter { ch -> ch.isLetterOrDigit() }.ifEmpty { null } }
    for (sep in listOf(" ", ".", "", ", ", "-")) {
        addCased { val w = words(it); if (w.size >= 2) w.first() + sep + w.last() else null }
        addCased { val w = words(it); if (w.size >= 2) w.last() + sep + w.first() else null }
        add { val w = words(it); if (w.size >= 2) w.first().first().uppercase() + sep + w.last() else null }
    }
    val len = examples.first().second.length
    if (len > 0) { add { if (it.length >= len) it.take(len) else null }; add { if (it.length >= len) it.takeLast(len) else null } }
    val hit = cands.firstOrNull { f -> examples.all { (src, dst) -> f(src) == dst } } ?: return null
    return sources.map { hit(it) }
}

/** A computed pivot: sorted row/column keys, aggregated cells and totals. [agg]: 0 sum, 1 count, 2 average, 3 min, 4 max. */
internal class PivotResult(val rowKeys: List<String>, val colKeys: List<String>,
                           val cells: Map<Pair<String, String>, Double>,
                           val rowTotals: Map<String, Double>, val colTotals: Map<String, Double>, val grand: Double)

internal fun pivotCompute(rows: List<List<String>>, rowField: Int, colField: Int, valueField: Int, agg: Int): PivotResult {
    fun num(s: String) = s.replace(",", "").replace("₹", "").replace("\$", "").replace("%", "").trim().toDoubleOrNull()
    fun aggregate(vals: List<Double>, count: Int): Double = when (agg) {
        1 -> count.toDouble()
        2 -> if (vals.isEmpty()) Double.NaN else vals.average()
        3 -> vals.minOrNull() ?: Double.NaN
        4 -> vals.maxOrNull() ?: Double.NaN
        else -> vals.sum()
    }
    val keyOrder = compareBy<String>({ num(it) == null }, { num(it) ?: 0.0 }, { it.lowercase() })
    val byCell = HashMap<Pair<String, String>, MutableList<Double>>(); val cellCount = HashMap<Pair<String, String>, Int>()
    val byRow = HashMap<String, MutableList<Double>>(); val byCol = HashMap<String, MutableList<Double>>()
    val rowCount = HashMap<String, Int>(); val colCount = HashMap<String, Int>()
    val all = ArrayList<Double>()
    for (row in rows) {
        val rk = row.getOrElse(rowField) { "" }.ifBlank { "(blank)" }
        val ck = if (colField < 0) "" else row.getOrElse(colField) { "" }.ifBlank { "(blank)" }
        val v = num(row.getOrElse(valueField) { "" })
        cellCount[rk to ck] = (cellCount[rk to ck] ?: 0) + 1
        rowCount[rk] = (rowCount[rk] ?: 0) + 1; colCount[ck] = (colCount[ck] ?: 0) + 1
        if (v != null) { byCell.getOrPut(rk to ck) { ArrayList() } += v; byRow.getOrPut(rk) { ArrayList() } += v
            byCol.getOrPut(ck) { ArrayList() } += v; all += v }
    }
    val rowKeys = rowCount.keys.sortedWith(keyOrder); val colKeys = colCount.keys.sortedWith(keyOrder)
    return PivotResult(rowKeys, colKeys,
        cellCount.keys.associateWith { k -> aggregate(byCell[k] ?: emptyList(), cellCount[k] ?: 0) },
        rowKeys.associateWith { aggregate(byRow[it] ?: emptyList(), rowCount[it] ?: 0) },
        colKeys.associateWith { aggregate(byCol[it] ?: emptyList(), colCount[it] ?: 0) },
        aggregate(all, rows.size))
}
