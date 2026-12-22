package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.material3.FilterChip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import kotlinx.coroutines.launch
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.text.drawText

private val ChartColors = listOf(0xFF4F7CAC, 0xFFE07A5F, 0xFF81B29A, 0xFFF2CC8F, 0xFF9B72AA, 0xFF5C6B73).map { Color(it) }

/** Parses "A1:C9" (any corner order) into a normalised range, or null. */
fun parseRange(t: String): List<Int>? {
    val p = t.trim().split(':'); if (p.size != 2) return null
    val a = parseRef(p[0].trim()) ?: return null; val b = parseRef(p[1].trim()) ?: return null
    return listOf(minOf(a.first, b.first), minOf(a.second, b.second), maxOf(a.first, b.first), maxOf(a.second, b.second))
}

/** Draws a chart from [data]: 0 column, 1 line, 2 pie, 3 bar (horizontal), 4 area, 5 doughnut. */
@Composable
fun ChartCanvas(type: Int, data: ChartData, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.outline
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    // What the chart shows, in words, for TalkBack (the drawing had no text): the categories and the first series' values.
    val fmtV: (Double) -> String = { v -> if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else "%.2f".format(v) }
    val desc = stringResource(R.string.chart_desc, data.categories.size,
        data.categories.take(10).mapIndexed { i, c -> c + " " + (data.series.firstOrNull()?.second?.getOrNull(i)?.let(fmtV) ?: "") }.joinToString(", "))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = desc }) {
            val n = data.categories.size
            if (n == 0 || data.series.isEmpty()) return@Canvas
            if (type == 2 || type == 5) {
                val vals = data.series.first().second.map { kotlin.math.abs(it) }; val total = vals.sum()
                if (total <= 0.0) return@Canvas
                val d = minOf(size.width, size.height) - 8f; var start = -90f
                val ring = d * 0.22f   // a doughnut is a thick ring
                vals.forEachIndexed { i, v ->
                    val sweep = (v / total * 360.0).toFloat()
                    if (type == 2) drawArc(ChartColors[i % ChartColors.size], start, sweep, true, Offset((size.width - d) / 2, 4f), Size(d, d))
                    else drawArc(ChartColors[i % ChartColors.size], start, sweep - 1f, false, Offset((size.width - d) / 2 + ring / 2, 4f + ring / 2), Size(d - ring, d - ring), style = Stroke(ring))
                    start += sweep
                }
                return@Canvas
            }
            if (type == 3) {   // horizontal bars: categories down the left, values to the right
                val all = data.series.flatMap { it.second }
                val top = maxOf(all.maxOrNull() ?: 0.0, 0.0); val bottom = minOf(all.minOrNull() ?: 0.0, 0.0)
                val span = (top - bottom).let { if (it == 0.0) 1.0 else it }
                val labelW = size.width * 0.22f; val left = labelW; val right = size.width - 6f
                fun x(v: Double) = (left + (v - bottom) / span * (right - left)).toFloat()
                val gh = size.height / n
                drawLine(axis, Offset(x(0.0), 0f), Offset(x(0.0), size.height), 1.5f)
                data.series.forEachIndexed { si, (_, vals) ->
                    val bh = gh * 0.8f / data.series.size
                    vals.forEachIndexed { i, v -> drawRect(ChartColors[si % ChartColors.size], Offset(minOf(x(v), x(0.0)), i * gh + gh * 0.1f + si * bh), Size(kotlin.math.abs(x(v) - x(0.0)).coerceAtLeast(1f), bh)) }
                }
                if (n <= 12) data.categories.forEachIndexed { i, t ->
                    val l = measurer.measure(t, TextStyle(fontSize = 10.sp, color = label), overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = (labelW - 6f).toInt().coerceAtLeast(1)))
                    drawText(l, topLeft = Offset(0f, i * gh + (gh - l.size.height) / 2))
                }
                return@Canvas
            }
            val all = data.series.flatMap { it.second }
            val top = maxOf(all.maxOrNull() ?: 0.0, 0.0); val bottom = minOf(all.minOrNull() ?: 0.0, 0.0)
            val span = (top - bottom).let { if (it == 0.0) 1.0 else it }
            // Room under the plot for the category names, measured at the user's font size (a fixed 22 px let the names run below the
            // chart and over the legend on high-density screens and with large text).
            val labelH = if (n <= 12) measurer.measure("Ag", TextStyle(fontSize = 10.sp)).size.height.toFloat() else 0f
            val left = 6f; val right = size.width - 6f; val upper = 8f; val lower = size.height - labelH - 4.dp.toPx()
            fun y(v: Double) = (lower - (v - bottom) / span * (lower - upper)).toFloat()
            drawLine(axis, Offset(left, y(0.0)), Offset(right, y(0.0)), 1.5f)
            val gw = (right - left) / n
            data.series.forEachIndexed { si, (_, vals) ->
                val color = ChartColors[si % ChartColors.size]
                if (type == 0) {
                    val bw = gw * 0.8f / data.series.size
                    vals.forEachIndexed { i, v ->
                        val x = left + i * gw + gw * 0.1f + si * bw
                        drawRect(color, Offset(x, minOf(y(v), y(0.0))), Size(bw, kotlin.math.abs(y(v) - y(0.0)).coerceAtLeast(1f)))
                    }
                } else if (type == 4) {   // area: the line filled down to zero, see-through so series behind stay visible
                    val area = Path()
                    vals.forEachIndexed { i, v -> val x = left + i * gw + gw / 2; if (i == 0) { area.moveTo(x, y(0.0)); area.lineTo(x, y(v)) } else area.lineTo(x, y(v)) }
                    area.lineTo(left + (vals.size - 1) * gw + gw / 2, y(0.0)); area.close()
                    drawPath(area, color.copy(alpha = 0.55f))
                    val edge = Path(); vals.forEachIndexed { i, v -> val x = left + i * gw + gw / 2; if (i == 0) edge.moveTo(x, y(v)) else edge.lineTo(x, y(v)) }
                    drawPath(edge, color, style = Stroke(2.dp.toPx()))
                } else {
                    val path = Path()
                    vals.forEachIndexed { i, v -> val x = left + i * gw + gw / 2; if (i == 0) path.moveTo(x, y(v)) else path.lineTo(x, y(v)) }
                    drawPath(path, color, style = Stroke(3.dp.toPx()))
                    vals.forEachIndexed { i, v -> drawCircle(color, 3.dp.toPx(), Offset(left + i * gw + gw / 2, y(v))) }
                }
            }
            if (n <= 12) data.categories.forEachIndexed { i, t ->
                val l = measurer.measure(t, TextStyle(fontSize = 10.sp, color = label), overflow = TextOverflow.Ellipsis, maxLines = 1, constraints = Constraints(maxWidth = gw.toInt().coerceAtLeast(1)))
                drawText(l, topLeft = Offset(left + i * gw + (gw - l.size.width) / 2, lower + 3.dp.toPx()))
            }
        }
        val names = if (type == 2 || type == 5) data.categories else data.series.map { it.first }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            names.take(12).forEachIndexed { i, nm ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.dot).background(ChartColors[i % ChartColors.size]))
                    Text(" " + nm, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Lists the sheet's charts and lets you add one from a cell range. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartsSheet(sheet: Sheet, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val confirm = rememberConfirmDelete(R.string.chart_delete_body)   // one tap deleted a chart for good (undo does not keep charts)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var range by remember { mutableStateOf(if (sheet.rows > 0 && sheet.cols > 0) "A1:${refName(sheet.rows - 1, sheet.cols - 1)}" else "A1:B5") }
    var type by remember { mutableIntStateOf(0) }
    var header by remember { mutableStateOf(sheet.value(0, 0) is String && sheet.raw(0, 0).isNotEmpty()) }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var added by remember { mutableStateOf(false) }   // the grid does not draw charts, so say where the new one is
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text(stringResource(R.string.charts), style = MaterialTheme.typography.titleLarge) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(range, { range = it; error = null }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.data_range)) }, isError = error != null,
                        supportingText = { Text(error ?: stringResource(R.string.range_hint)) })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(R.string.column, R.string.line, R.string.pie, R.string.bar, R.string.area, R.string.doughnut).forEachIndexed { k, res ->
                            FilterChip(selected = type == k, onClick = { type = k }, label = { Text(stringResource(res)) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.first_row_holds_names), Modifier.weight(1f)); BoxSwitch(header, { header = it }) }
                    OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.title_optional)) })
                    ExButton(onClick = {
                        val r = parseRange(range)
                        if (r == null) error = ctx.getString(R.string.use_a_range)
                        else if (r[2] - r[0] < (if (header) 1 else 0)) error = ctx.getString(R.string.range_needs_data)
                        else { sheet.charts.add(ChartSpec(type, r[0], r[1], r[2], r[3], header, title.trim())); onChanged(); title = ""; added = true
                            scope.launch { listState.animateScrollToItem(1 + sheet.charts.size) } }
                    }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_chart)) }
                    if (added) Text(stringResource(R.string.chart_added), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            itemsIndexed(sheet.charts.toList()) { i, spec ->
                Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(spec.title.ifBlank { listOf(stringResource(R.string.column_chart), stringResource(R.string.line_chart), stringResource(R.string.pie_chart), stringResource(R.string.bar_chart), stringResource(R.string.area_chart), stringResource(R.string.doughnut_chart)).getOrElse(spec.type) { "" } }, style = MaterialTheme.typography.titleSmall)
                                Text(spec.range, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            ExIconButton(onClick = { confirm.ask = R.string.delete_chart_q to { sheet.charts.remove(spec); onChanged() } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete_chart)) }
                        }
                        ChartCanvas(spec.type, sheet.chartData(spec))
                    }
                }
            }
        }
    }
}

/**
 * A sparkline in its cell: [kind] 0 line, 1 columns, 2 win/loss, over [values] (NaN = a gap / empty cell).
 * [markers] dots the points (line) and the highest/lowest are always dotted. Colour 0 = the theme primary.
 */
@Composable
fun SparklineCanvas(kind: Int, values: List<Double>, color: Int, markers: Boolean, modifier: Modifier = Modifier) {
    val ink = if (color != 0) Color(color) else MaterialTheme.colorScheme.primary
    val neg = MaterialTheme.colorScheme.error
    Canvas(modifier) {
        val fr = sparklineFractions(values)
        if (fr.all { it.isNaN() }) return@Canvas
        val pad = 3f
        val w = size.width - pad * 2; val h = size.height - pad * 2
        fun x(i: Int) = pad + if (fr.size <= 1) w / 2 else w * i / (fr.size - 1)
        fun y(f: Float) = pad + h * (1f - f)
        when (kind) {
            1, 2 -> {
                val bw = (w / fr.size.coerceAtLeast(1)) * 0.7f
                val zero = values.filter { it.isFinite() }.let { vs ->
                    if (vs.isEmpty() || vs.min() >= 0) y(0f) else if (vs.max() <= 0) y(1f)
                    else y(((0.0 - vs.min()) / (vs.max() - vs.min())).toFloat()) }
                fr.forEachIndexed { i, f ->
                    if (f.isNaN()) return@forEachIndexed
                    val top = if (kind == 2) (if (values[i] >= 0) pad + h * 0.15f else pad + h * 0.55f) else minOf(y(f), zero)
                    val bot = if (kind == 2) (if (values[i] >= 0) pad + h * 0.45f else pad + h * 0.85f) else maxOf(y(f), zero)
                    drawRect(if (values[i] < 0) neg else ink, Offset(x(i) - bw / 2, top), Size(bw, (bot - top).coerceAtLeast(1.5f)))
                }
            }
            else -> {
                var prev: Offset? = null
                fr.forEachIndexed { i, f ->
                    if (f.isNaN()) { prev = null; return@forEachIndexed }
                    val pt = Offset(x(i), y(f))
                    prev?.let { drawLine(ink, it, pt, strokeWidth = 2f) }
                    prev = pt
                }
                val finite = fr.withIndex().filter { !it.value.isNaN() }
                val dots = if (markers) finite else listOfNotNull(finite.maxByOrNull { it.value }, finite.minByOrNull { it.value })
                dots.forEach { (i, f) -> drawCircle(ink, radius = 2.2f, center = Offset(x(i), y(f))) }
            }
        }
    }
}
