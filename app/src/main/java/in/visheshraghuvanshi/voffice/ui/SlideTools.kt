package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme
import kotlin.math.roundToInt

/**
 * The text tools of a slide, in the order of all Voffice apps: font, size, bold, italic, underline, text colour, lists, indents,
 * alignment, line spacing. [l] is the look they show. The caller gives the row or the flow they stand in.
 */
@Composable
internal fun SlideTextToolItems(l: SLine, set: (LineFmt) -> Unit) {
    var fonts by remember { mutableStateOf(false) }
    Box {
        ExTextButton(onClick = { fonts = true }) { Icon(Icons.Rounded.FontDownload, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(l.font ?: stringResource(R.string.theme_font), maxLines = 1) }
        DropdownMenu(fonts, { fonts = false }) {
            SlideFonts.forEach { f -> DropdownMenuItem(text = { Text(f) }, trailingIcon = { if (l.font == f) Icon(Icons.Rounded.Check, null) }, onClick = { fonts = false; set(LineFmt(font = f)) }) }
        }
    }
    ExIconButton(onClick = { set(LineFmt(sizePt = stepSize(l.sizePt, -1))) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.smaller_text)) }
    Text(l.sizePt.roundToInt().toString(), style = MaterialTheme.typography.titleSmall)
    ExIconButton(onClick = { set(LineFmt(sizePt = stepSize(l.sizePt, 1))) }) { Icon(Icons.Rounded.Add, stringResource(R.string.larger_text)) }
    ExIconToggle(l.bold, { set(LineFmt(bold = it)) }) { Icon(Icons.Rounded.FormatBold, stringResource(R.string.bold)) }
    ExIconToggle(l.italic, { set(LineFmt(italic = it)) }) { Icon(Icons.Rounded.FormatItalic, stringResource(R.string.italic)) }
    ExIconToggle(l.underline, { set(LineFmt(underline = it)) }) { Icon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline)) }
    var colours by remember { mutableStateOf(false) }
    Box {
        ExIconButton(onClick = { colours = true }) { Icon(Icons.Rounded.FormatColorText, stringResource(R.string.text_color)) }
        DropdownMenu(colours, { colours = false }) {
            FlowRow(Modifier.widthIn(max = 264.dp).padding(horizontal = 8.dp)) {
                SlideTextColors.forEach { c -> Swatch(c, l.color == c, stringResource(R.string.text_color)) { colours = false; set(LineFmt(color = c)) } }
            }
        }
    }
    val numbers = l.numbered || l.list == Lists.NUMBER; val bullets = !numbers && (l.bullet || l.list == Lists.BULLET)
    ExIconToggle(bullets, { set(LineFmt(list = if (it) Lists.BULLET else Lists.NONE)) }) { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.bulleted_list)) }
    ExIconToggle(numbers, { set(LineFmt(list = if (it) Lists.NUMBER else Lists.NONE)) }) { Icon(Icons.Rounded.FormatListNumbered, stringResource(R.string.numbered_list)) }
    ExIconButton(enabled = l.level > 0, onClick = { set(LineFmt(level = l.level - 1)) }) { Icon(Icons.AutoMirrored.Rounded.FormatIndentDecrease, stringResource(R.string.decrease_indent)) }
    ExIconButton(enabled = l.level < 4 && (bullets || numbers), onClick = { set(LineFmt(level = l.level + 1)) }) { Icon(Icons.AutoMirrored.Rounded.FormatIndentIncrease, stringResource(R.string.increase_indent)) }
    ExIconToggle(l.align == 0, { set(LineFmt(align = 0)) }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, stringResource(R.string.align_left)) }
    ExIconToggle(l.align == 1, { set(LineFmt(align = 1)) }) { Icon(Icons.Rounded.FormatAlignCenter, stringResource(R.string.align_centre)) }
    ExIconToggle(l.align == 2, { set(LineFmt(align = 2)) }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, stringResource(R.string.align_right)) }
    var spacing by remember { mutableStateOf(false) }
    Box {
        ExTextButton(onClick = { spacing = true }) { Icon(Icons.Rounded.FormatLineSpacing, stringResource(R.string.line_spacing), Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.spacing_x, fmtSpacing(l.spacing))) }
        DropdownMenu(spacing, { spacing = false }) {
            listOf(1f, 1.15f, 1.5f, 2f).forEach { v -> DropdownMenuItem(text = { Text(stringResource(R.string.spacing_x, fmtSpacing(v))) }, trailingIcon = { if (kotlin.math.abs(l.spacing - v) < 0.01f) Icon(Icons.Rounded.Check, null) }, onClick = { spacing = false; set(LineFmt(spacing = v)) }) }
        }
    }
}

/** The tools of the open text, in one row that scrolls: under the slide on a phone, over the panel on a wide window. */
@Composable
internal fun SlideTextBar(text: SlideTextEdit, modifier: Modifier = Modifier) {
    val l = text.look ?: return
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { SlideTextToolItems(l) { text.format(it) } }
            ExIconButton(onClick = { text.close() }) { Icon(Icons.Rounded.Check, stringResource(R.string.done)) }
        }
    }
}

/** A small picture of a layout of the file: its places. */
@Composable
internal fun LayoutBoxes(l: SLayout, aspect: Float) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.Canvas(Modifier.size(32.dp, (32f / aspect).dp).border(1.dp, c, MaterialTheme.shapes.extraSmall)) {
        l.boxes.filter { it.kind !in setOf("dt", "ftr", "sldNum") }.forEach { b ->
            val at = Offset(b.x * size.width, b.y * size.height); val s = Size(b.w * size.width, b.h * size.height)
            // Pictures and tables are frames, words are bars.
            if (b.kind in setOf("pic", "tbl", "chart", "media", "clipArt", "dgm")) drawRect(c, at, s, style = androidx.compose.ui.graphics.drawscope.Stroke(1f)) else drawRect(c.copy(alpha = 0.55f), at, s)
        }
    }
}

/** The layouts to choose from: those of the file first, because a slide made with one looks like its other slides. */
@Composable
internal fun LayoutMenu(open: Boolean, close: () -> Unit, d: DeckDoc, aspect: Float, own: (SLayout) -> Unit, general: (Int) -> Unit) {
    DropdownMenu(open, close) {
        val mine = remember(d, d.version) { d.layouts() }
        @Composable fun head(res: Int) = Text(stringResource(res), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        if (mine.isNotEmpty()) {
            head(R.string.layouts_of_this_file)
            mine.forEach { l -> DropdownMenuItem(text = { Text(l.name) }, leadingIcon = { LayoutBoxes(l, aspect) }, onClick = { close(); own(l) }) }
            head(R.string.other_layouts)
        }
        SlideLayouts.ALL.forEach { l -> DropdownMenuItem(text = { Text(layoutName(l)) }, leadingIcon = { LayoutGlyph(l) }, onClick = { close(); general(l) }) }
    }
}

/** Every preset of the shared shape engine, in groups; each is shown as its own small drawing. */
@Composable
internal fun ShapeMenu(open: Boolean, close: () -> Unit, pick: (String) -> Unit) {
    DropdownMenu(open, close) {
        SlideShapes.menu.forEach { (group, kinds) ->
            Text(shapeGroupName(group), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(Modifier.widthIn(max = 336.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                kinds.forEach { k ->
                    val label = presetName(k)
                    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = label) { close(); pick(k) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) { ShapeGlyph(k) }
                }
            }
        }
    }
}

/** The sizes of a new table. */
@Composable
internal fun TableMenu(open: Boolean, close: () -> Unit, pick: (Int, Int) -> Unit) {
    DropdownMenu(open, close) {
        listOf(2 to 2, 3 to 2, 3 to 3, 4 to 3, 5 to 4, 6 to 5).forEach { (r, c) ->
            DropdownMenuItem(text = { Text(stringResource(R.string.table_rows_cols, r, c)) }, leadingIcon = { TableGlyph(r, c) }, onClick = { close(); pick(r, c) })
        }
    }
}

/** What the insert tools do; the bar under the slide and the panel have the same ones. */
internal class SlideInsert(val newSlide: (SLayout) -> Unit, val newGeneralSlide: (Int) -> Unit, val textBox: () -> Unit, val shape: (String) -> Unit, val picture: () -> Unit,
                           val table: (Int, Int) -> Unit, val chart: (Int, List<String>, List<Pair<String, List<Double>>>, String) -> Unit)

/** The bar under the slide on a phone while no text is open: new slide, text box, shape, picture, table, chart, and the panel with all the rest. */
@Composable
internal fun SlideInsertBar(d: DeckDoc, aspect: Float, on: SlideInsert, modifier: Modifier = Modifier, panel: () -> Unit) {
    var layouts by remember { mutableStateOf(false) }; var shapes by remember { mutableStateOf(false) }
    var tables by remember { mutableStateOf(false) }; var charts by remember { mutableStateOf(false) }
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box { ExIconButton(onClick = { layouts = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.new_slide)) }; LayoutMenu(layouts, { layouts = false }, d, aspect, on.newSlide, on.newGeneralSlide) }
            if (d.supportsObjects) {
                ExIconButton(onClick = on.textBox) { Icon(Icons.Rounded.TextFields, stringResource(R.string.text_box)) }
                Box { ExIconButton(onClick = { shapes = true }) { Icon(Icons.Rounded.Category, stringResource(R.string.insert_shape)) }; ShapeMenu(shapes, { shapes = false }, on.shape) }
                ExIconButton(onClick = on.picture) { Icon(Icons.Rounded.AddPhotoAlternate, stringResource(R.string.picture)) }
                if (d.supportsTables) Box { ExIconButton(onClick = { tables = true }) { Icon(Icons.Rounded.TableChart, stringResource(R.string.insert_table)) }; TableMenu(tables, { tables = false }, on.table) }
                if (d.supportsCharts) ExIconButton(onClick = { charts = true }) { Icon(Icons.Rounded.BarChart, stringResource(R.string.add_chart)) }
            }
            ExTextButton(onClick = panel) { Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.edit_slide)) }
        }
    }
    if (charts) ChartInsertDialog({ charts = false }) { kind, cats, series, title -> charts = false; on.chart(kind, cats, series, title) }
}

/** The largest zoom of the slide while editing. */
private const val MAX_ZOOM = 4f

/**
 * The place of the slide while editing. Two fingers zoom and move it. When a text opens whose letters are too small to work with,
 * the slide comes nearer, and the caret stays in view over the keyboard. [content] gets the size of the slide in pixels.
 */
@Composable
internal fun SlideStage(aspect: Float, wPt: Float, text: SlideTextEdit, modifier: Modifier = Modifier, show: Rect? = null, content: @Composable BoxScope.(Float, Float) -> Unit) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val vw = constraints.maxWidth.toFloat(); val vh = constraints.maxHeight.toFloat()
        val pad = with(density) { 16.dp.toPx() }; val most = with(density) { 1000.dp.toPx() }; val readable = with(density) { 17.dp.toPx() }
        // The slide fits inside the stage both ways: as wide as it can be, but never taller than the stage (a phone held sideways is
        // wide and short). While the keyboard takes room from the stage the slide keeps its size.
        val fits = minOf(vw - 2 * pad, most, (vh - 2 * pad) * aspect).coerceAtLeast(1f)
        var kept by remember { mutableFloatStateOf(0f) }
        val base = if (text.isOpen && kept > 0f) maxOf(fits, minOf(kept, vw - 2 * pad)) else fits
        SideEffect { if (!text.isOpen) kept = fits }
        var zoom by remember { mutableFloatStateOf(1f) }
        // Where the slide is in the stage, and how much two fingers have zoomed it since they came down.
        var at by remember { mutableStateOf<Offset?>(null) }
        var live by remember { mutableFloatStateOf(1f) }
        val w = base * zoom; val h = w / aspect
        fun inside(p: Offset, w: Float, h: Float) = Offset(
            if (w <= vw) (vw - w) / 2 else p.x.coerceIn(vw - w - pad, pad),
            if (h <= vh) (vh - h) / 2 else p.y.coerceIn(vh - h - pad, pad))
        val place = at ?: inside(Offset.Zero, w, h)
        val stage = rememberUpdatedState(Triple(place, w, h))
        val home = rememberUpdatedState { p: Offset, w: Float, h: Float -> inside(p, w, h) }
        LaunchedEffect(vw, vh, base) { if (live == 1f && !text.isOpen) at = at?.let { inside(it, w, h) } }
        // Come nearer for small letters, and go back afterwards.
        var before by remember { mutableStateOf<Float?>(null) }
        LaunchedEffect(text.opened, text.isOpen) {
            val sh = text.now
            if (text.isOpen && sh != null) {
                val size = (sh.lines.maxOfOrNull { it.sizePt } ?: 18f) * base / wPt
                val z = minOf(readable / size.coerceAtLeast(0.1f), (vw - 2 * pad) / (sh.w * base).coerceAtLeast(1f), MAX_ZOOM)
                if (z > zoom) { if (before == null) before = zoom; zoom = z }
                val nw = base * zoom; val nh = nw / aspect
                if (nw > vw || nh > vh) at = inside(Offset(vw / 2 - (sh.x + sh.w / 2) * nw, vh / 2 - (sh.y + sh.h / 2) * nh), nw, nh)
            } else before?.let { zoom = it; before = null; at = null }
        }
        LaunchedEffect(text.caret, show, vw, vh, w) {
            // A match of Find ([show]) comes into view on a slide that is larger than the stage.
            val c = text.caret ?: show?.takeIf { !text.isOpen && (w > vw || h > vh) } ?: return@LaunchedEffect
            val p = stage.value.first; val room = minOf(pad, vh / 8)
            val y = if (p.y + c.bottom + room > vh) vh - c.bottom - room else if (p.y + c.top - room < 0) room - c.top else p.y
            val x = if (p.x + c.left + room > vw) vw - c.left - room else if (p.x + c.left - room < 0) room - c.left else p.x
            if (x != p.x || y != p.y) at = Offset(x, y)
        }
        Box(Modifier.fillMaxSize().testTag("slide-stage").pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var two = false
                do {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.count { it.pressed } >= 2) {
                        two = true
                        val c = e.calculateCentroid(useCurrent = false); val f = e.calculateZoom(); val d = e.calculatePan()
                        val was = live; live = (live * f).coerceIn(1f / zoom, MAX_ZOOM / zoom)
                        val p = at ?: stage.value.first
                        at = c + d - (c - p) * (live / was)
                    }
                    if (two) e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
                if (two) {
                    val nw = stage.value.second * live; val nh = stage.value.third * live
                    zoom *= live; live = 1f; at = home.value(at ?: Offset.Zero, nw, nh)
                    before = null   // the user chose this zoom
                }
            }
        }) {
            Box(Modifier.layout { m, _ ->
                val p = m.measure(Constraints.fixed(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
                layout(vw.roundToInt(), vh.roundToInt()) { p.place(IntOffset(place.x.roundToInt(), place.y.roundToInt())) }
            }.graphicsLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = live; scaleY = live }) { content(w, h) }
        }
    }
}

/** The mark on a match of Find: the letters of [hit] on the slide [s] of [w] x [h] pixels. [at] gets the place of the mark. */
@Composable
internal fun FoundText(s: SlideM, hit: SHit, w: Float, h: Float, k: Float, at: (Rect?) -> Unit) {
    val place = remember(s, hit, w, h) { s.shapes.getOrNull(hit.shape)?.let { SlideText.placeOf(it, hit.from, hit.to, w, h, k) }?.asComposePath() }
    LaunchedEffect(place) { at(place?.getBounds()) }
    if (place == null) return
    val ink = LocalPaperScheme.current.tertiary
    Canvas(Modifier.fillMaxSize().testTag("found-text")) { drawPath(place, ink.copy(alpha = 0.3f)); drawPath(place, ink, style = Stroke(1.5.dp.toPx())) }
}
