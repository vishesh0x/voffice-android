package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

/**
 * A picture inside the document. Tap it to resize, crop, rotate, set its text wrap or remove it.
 * In the flow layout a left/right float is drawn narrower and aligned to that side, and behind/in-front
 * keeps its place in the flow with a badge saying so (there is no text flowing over it in the editor).
 */
/** Where an inline picture sits for paragraph alignment [align] (0 start, 1 centre, 2 end, 3 justified = start). */
internal fun inlineAlign(align: Int): Alignment.Horizontal = when (align) { 1 -> Alignment.CenterHorizontally; 2 -> Alignment.End; else -> Alignment.Start }

@Composable
fun ImageBlockView(p: Para, selected: Boolean, onSelect: () -> Unit, onChanged: () -> Unit, onDelete: () -> Unit) {
    val im = p.image ?: return
    val render = LocalDocRender.current
    // Decoded off the main thread, at most 1600 px on its longer side (a phone photo in a document can be 6000 px or more).
    val bmpState = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, im) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(im.bytes, 1600)?.asImageBitmap() }
    }
    val bmp = bmpState.value
    var tried by remember(im) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(im) { kotlinx.coroutines.delay(1500); tried = true }
    // An inline picture takes its paragraph's alignment, as on the printed page (a small mark before a label stays at the start).
    val align = when (im.wrap) { 1 -> Alignment.Start; 2 -> Alignment.End; 0 -> inlineAlign(p.align); else -> Alignment.CenterHorizontally }
    val shownFrac = ((if (im.frac.isFinite()) im.frac else 0.6f) * if (im.wrap == 1 || im.wrap == 2) 0.55f else 1f).coerceIn(0.01f, 1f)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth(shownFrac).aspectRatio(im.aspect.let { if (it.isFinite()) it.coerceIn(0.1f, 10f) else 1f }).clip(RectangleShape)
            .border(if (selected) 2.dp else 0.dp, if (selected) render.accent else Color.Transparent)
            .clickable(onClickLabel = stringResource(R.string.select_picture)) { onSelect() }) {
            if (bmp != null) {
                // The unrotated cropped picture, turned inside a box of the displayed (post-rotation) aspect.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val quarter = im.rotation % 180 == 90
                    val innerW = if (quarter) maxHeight else maxWidth
                    val innerH = if (quarter) maxWidth else maxHeight
                    val keepW = (1f - im.cropL - im.cropR).let { if (it.isFinite()) it.coerceAtLeast(0.1f) else 1f }
                    val keepH = (1f - im.cropT - im.cropB).let { if (it.isFinite()) it.coerceAtLeast(0.1f) else 1f }
                    Image(bmp, stringResource(R.string.picture),
                        Modifier.size(innerW, innerH).align(Alignment.Center).graphicsLayer {
                            rotationZ = im.rotation.toFloat()
                            scaleX = 1f / keepW; scaleY = 1f / keepH
                            translationX = (0.5f - (im.cropL + keepW / 2f)) * size.width * scaleX
                            translationY = (0.5f - (im.cropT + keepH / 2f)) * size.height * scaleY
                        }, contentScale = ContentScale.FillBounds)
                }
            } else if (tried) Text(stringResource(R.string.picture_cant_be_shown), style = MaterialTheme.typography.bodySmall, color = render.muted,
                modifier = Modifier.align(Alignment.Center))
            if (im.wrap >= 3) Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp)) {
                Text(stringResource(if (im.wrap == 3) R.string.wrap_behind else R.string.wrap_front),
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        if (selected) OnPage {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PhotoSizeSelectLarge, null, Modifier.padding(end = 8.dp))
                ExSlider(im.frac, { im.frac = it; onChanged() }, Modifier.weight(1f), valueRange = 0.01f..1f)
                ExIconButton(onClick = { im.rotation = (im.rotation + 90) % 360; onChanged() }) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, stringResource(R.string.rotate_picture)) }
                ExIconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.remove_picture)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.picture_wrap), style = MaterialTheme.typography.labelMedium)
                listOf(R.string.wrap_inline, R.string.wrap_left, R.string.wrap_right, R.string.wrap_behind, R.string.wrap_front)
                    .forEachIndexed { v, id ->
                        FilterChip(selected = im.wrap == v, onClick = { im.wrap = v; onChanged() }, label = { Text(stringResource(id)) })
                    }
            }
            // Crop each side (percent cropped away); a pair of sides never crops more than 90% between them.
            listOf(Triple(R.string.crop_left, im.cropL) { v: Float -> im.cropL = v.coerceAtMost(0.9f - im.cropR) },
                   Triple(R.string.crop_right, im.cropR) { v: Float -> im.cropR = v.coerceAtMost(0.9f - im.cropL) },
                   Triple(R.string.crop_top, im.cropT) { v: Float -> im.cropT = v.coerceAtMost(0.9f - im.cropB) },
                   Triple(R.string.crop_bottom, im.cropB) { v: Float -> im.cropB = v.coerceAtMost(0.9f - im.cropT) }
            ).forEach { (id, value, set) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.crop_percent, stringResource(id), ((if (value.isFinite()) value else 0f) * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(min = 120.dp))
                    ExSlider(value, { set(it); onChanged() }, Modifier.weight(1f), valueRange = 0f..0.9f)
                }
            }
        }
    }
}

/** A text box / shape block. Tap to select; while selected its text and shape can be edited. */
@Composable
fun TextBoxBlockView(p: Para, selected: Boolean, onSelect: () -> Unit, onChanged: () -> Unit, onDelete: () -> Unit) {
    val tb = p.textBox ?: return
    val render = LocalDocRender.current
    val shape = when (tb.shape) {
        1 -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
        2 -> androidx.compose.foundation.shape.CircleShape
        else -> RectangleShape
    }
    val fill = if (tb.fill != 0) Color(tb.fill) else Color.Transparent
    val ink = if (tb.fill != 0) Color.Black else render.ink
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (tb.shape == 3) {
            Box(Modifier.fillMaxWidth().height(28.dp).clickable(onClickLabel = stringResource(R.string.edit_text_box)) { onSelect() },
                contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth(0.8f).height(if (selected) 3.dp else 2.dp)
                    .background(if (tb.fill != 0) render.readable(tb.fill) else render.ink))
            }
        } else {
            Box(Modifier.fillMaxWidth(0.85f).align(Alignment.CenterHorizontally)
                .clip(shape).background(fill).border(if (selected) 2.dp else 1.dp, if (selected) render.accent else render.ink, shape)
                .clickable(onClickLabel = stringResource(R.string.edit_text_box)) { onSelect() }
                .padding(horizontal = 20.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                if (selected) ModelTextField(tb.text, { tb.text = it; onChanged() }, Modifier.fillMaxWidth(),
                    textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = (11f * render.scale.safePt(8f)).coerceIn(13f, 96f).sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    cursorBrush = SolidColor(render.accent),
                    placeholder = { Text(stringResource(R.string.text_box_text), color = render.muted) })
                else Text(tb.text, color = ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = (11f * render.scale.safePt(8f)).coerceIn(13f, 96f).sp)
            }
        }
        if (selected) OnPage {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            listOf(R.string.shape_rectangle, R.string.shape_rounded, R.string.shape_oval, R.string.shape_line)
                .forEachIndexed { v, id ->
                    FilterChip(selected = tb.shape == v, onClick = { tb.shape = v; onChanged() }, label = { Text(stringResource(id)) })
                }
            listOf(0, 0xFFDDEBF7.toInt(), 0xFFFFF2CC.toInt(), 0xFFE2EFDA.toInt(), 0xFFFCE4EC.toInt()).forEach { c ->
                val swatchName = if (c == 0) stringResource(R.string.no_fill) else colourName(c)   // spoken by TalkBack
                Surface(onClick = { tb.fill = c; onChanged() }, shape = MaterialTheme.shapes.small,
                    color = if (c == 0) render.paper else Color(c),
                    modifier = Modifier.minimumInteractiveComponentSize().size(32.dp).semantics { contentDescription = swatchName; this.selected = tb.fill == c }) {
                    Box(Modifier.fillMaxSize().pickRing(tb.fill == c, MaterialTheme.shapes.small)) }
            }
            AssistChip(onClick = onDelete, label = { Text(stringResource(R.string.delete_text_box)) },
                leadingIcon = { Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp)) })
        } }
    }
}

/** A cell border in the table's border style: single, double, dashed, dotted or thick. */
private fun Modifier.cellBorder(style: Int, color: Color, width: androidx.compose.ui.unit.Dp): Modifier =
    if (color == Color.Transparent) this else drawBehind {
        val w = width.toPx().coerceAtLeast(1f)
        when (style) {
            1 -> { // double: two hairlines
                drawRect(color, style = Stroke(w))
                drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(3f * w, 3f * w),
                    size = androidx.compose.ui.geometry.Size(size.width - 6f * w, size.height - 6f * w), style = Stroke(w))
            }
            2 -> drawRect(color, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * w, 4f * w))))
            3 -> drawRect(color, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w, 3f * w))))
            4 -> drawRect(color, style = Stroke(3f * w))
            else -> drawRect(color, style = Stroke(w))
        }
    }

/** The file's own lines of one cell ([TableData.cellEdges]: top, left, bottom, right), each in its width and colour (0 = the ink of the page). */
private fun Modifier.edgeLines(e: List<TableEdge>, r: DocRender): Modifier = drawBehind {
    fun w(k: Int) = (e[k].width.safePt(24f) * r.scale.safePt(8f)).dp.toPx().coerceAtLeast(1f)
    fun col(k: Int) = if (e[k].color == 0) r.ink else r.readable(e[k].color)
    if (e[0].width > 0f) drawRect(col(0), size = androidx.compose.ui.geometry.Size(size.width, w(0)))
    if (e[1].width > 0f) drawRect(col(1), size = androidx.compose.ui.geometry.Size(w(1), size.height))
    if (e[2].width > 0f) drawRect(col(2), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - w(2)), size = androidx.compose.ui.geometry.Size(size.width, w(2)))
    if (e[3].width > 0f) drawRect(col(3), topLeft = androidx.compose.ui.geometry.Offset(size.width - w(3), 0f), size = androidx.compose.ui.geometry.Size(w(3), size.height))
}

/** An editable grid of text cells with row / column, merge, shading, padding, border and header controls. */
@Composable
fun TableBlockView(p: Para, selected: Boolean, onSelect: () -> Unit, onChanged: () -> Unit, onDelete: () -> Unit) {
    val t = p.table ?: return
    var cell by remember(t) { mutableStateOf(0 to 0) }
    var editing by remember(t) { mutableStateOf<Pair<Int, Int>?>(null) }
    // Spans / shading / text direction live in plain maps in the model; this tick redraws after they change.
    var tick by remember(t) { mutableIntStateOf(0) }
    fun bump() { tick++; onChanged() }
    val render = LocalDocRender.current
    val body = render.looks.byStyle[PStyle.BODY] ?: render.looks.body
    val cellStyle = docTextStyle(body.copy(line = 1f, after = 0f, before = 0f), null, render)
    val hair = (0.5f * render.scale.safePt(8f)).dp.safePad().coerceAtLeast(1.dp) / 2
    val pad = (t.cellPad.safePt(36f) * render.scale.safePt(8f)).dp.safePad(32.dp)
    // A table without lines in the file (a layout table) shows faint guides only while it is being edited, as Word's gridlines do.
    val cellLine = when { t.borders -> render.ink; selected -> MaterialTheme.colorScheme.outlineVariant; else -> Color.Transparent }
    val fr = t.fractions()
    val mapTick = tick // read so map changes above redraw the grid
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val dens = androidx.compose.ui.platform.LocalDensity.current
    // The widest word of each column, so that a narrow column on a phone does not break words ("Wee k").
    val wordW = remember(t, mapTick, cellStyle, pad) {
        List(t.colCount) { c ->
            val words = t.cells.flatMap { row -> row.getOrElse(c) { "" }.split(' ', '\n', '\t') }.filter { it.isNotEmpty() }
                .sortedByDescending { it.length }.take(3)
            val px = words.maxOfOrNull { measurer.measure(it, cellStyle, maxLines = 1, softWrap = false).size.width } ?: 0
            with(dens) { px.toDp().value } * 1.04f + 2 * pad.value + 2f
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // A table with its own lines (top rule, inside lines, no sides) draws them per cell; other tables draw a box round every cell.
        val ownLines = t.lines.size == 6
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val avail = maxWidth.value
        val colW = fitColumns(fr, wordW, avail)
        val total = colW.sum()
        Column((if (total > avail + 0.5f) Modifier.horizontalScroll(rememberScrollState()).width(total.dp) else Modifier.fillMaxWidth())
            .then(if (ownLines) Modifier else Modifier.cellBorder(t.borderStyle, cellLine, hair))
            // TalkBack says the table's size and each cell's row and column (it heard many "Edit box" items with no place).
            .semantics { collectionInfo = androidx.compose.ui.semantics.CollectionInfo(t.cells.size, t.colCount) }) {
            t.cells.forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth().cellHeight()) {
                    for (c in 0 until t.colCount) {
                        if (t.isCovered(r, c)) continue // covered by a merge: the spanning cell takes its width
                        val (rowSpan, colSpan) = t.spanAt(r, c).let { (rs, cs) -> rs.coerceIn(1, maxOf(1, t.rowCount - r)) to cs.coerceIn(1, maxOf(1, t.colCount - c)) }
                        val cw = (c until minOf(c + colSpan, t.colCount)).sumOf { colW.getOrElse(it) { 0f }.toDouble() }.toFloat()
                            .coerceAtLeast(1f)
                        val shade = t.shading[TableData.richKey(r, c)]
                        val inCell = if (shade != null) render.asPrinted() else render   // light ink on a light shading could not be read
                        val dir = (t.textDir[TableData.richKey(r, c)] ?: 0).coerceIn(0, 2)
                        val va = (t.vAlign[TableData.richKey(r, c)] ?: 0).coerceIn(0, 2)
                        val isCell = selected && cell == r to c
                        var box = Modifier.width(cw.dp).fillMaxHeight()
                            .semantics { collectionItemInfo = androidx.compose.ui.semantics.CollectionItemInfo(r, rowSpan, c, colSpan) }
                            .then(if (rowSpan > 1) Modifier.heightIn(min = (36 * rowSpan).dp) else Modifier)
                            .background(when {
                                shade != null -> Color(shade)
                                isCell -> render.accent.copy(alpha = 0.14f)
                                t.repeatHeader && r == 0 -> render.muted.copy(alpha = 0.16f)
                                else -> Color.Transparent
                            })
                            .then(t.cellEdges(r, c, rowSpan, colSpan)?.let { e -> Modifier.edgeLines(e, render) } ?: Modifier)
                            .cellBorder(t.borderStyle, if (isCell) render.accent else if (ownLines) Color.Transparent else cellLine, if (isCell) 1.5.dp else hair)
                            .padding(horizontal = pad, vertical = pad / 2)
                        if (dir != 0) box = box.graphicsLayer { rotationZ = if (dir == 1) -90f else 90f }
                        val v = row.getOrElse(c) { "" }
                        val rich = t.richAt(r, c)
                        if (rich != null && editing != r to c) {
                            RichCell(rich, inCell, box.clickable(onClickLabel = stringResource(R.string.edit_cell)) { editing = r to c; cell = r to c; onSelect() }, va)
                        } else {
                            val fr2 = remember { FocusRequester() }
                            if (editing == r to c) LaunchedEffect(Unit) { quietly { fr2.requestFocus() } }
                            var had by remember { mutableStateOf(false) }
                            // A cell set to sit in the centre or at the bottom: the field takes its own height there (the
                            // shading and lines still fill the cell).
                            val field = when (va) { 1 -> box.wrapContentHeight(Alignment.CenterVertically); 2 -> box.wrapContentHeight(Alignment.Bottom); else -> box }
                            ModelTextField(v, { nv -> if (c < row.size) { row[c] = nv; onChanged() } },
                                field.focusRequester(fr2).onFocusChanged { if (it.isFocused) { had = true; cell = r to c; onSelect() } else if (had) { had = false; if (editing == r to c) editing = null } },
                                textStyle = (if (t.repeatHeader && r == 0) cellStyle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else cellStyle).let { if (inCell === render) it else it.copy(color = inCell.ink) },
                                cursorBrush = SolidColor(inCell.accent))
                        }
                    }
                }
            }
        }
        }
        // The tools follow the app's own direction (the page is always laid out left to right), each row fades at its end when it
        // scrolls, and Delete table sits alone at the end in the error colour (it was one tap from Row below, in the same style).
        if (selected) androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides
            (if (androidx.compose.ui.platform.LocalConfiguration.current.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr)) { OnPage {
            val rowsScroll = rememberScrollState()
            Row(Modifier.scrollFade(rowsScroll).horizontalScroll(rowsScroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { t.addRow(cell.first + 1); bump() }, label = { Text(stringResource(R.string.row_below)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.addCol(cell.second + 1); bump() }, label = { Text(stringResource(R.string.column_right)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.delRow(cell.first); bump() }, enabled = t.rowCount > 1, label = { Text(stringResource(R.string.delete_row)) }, leadingIcon = { Icon(Icons.Rounded.Remove, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.delCol(cell.second); bump() }, enabled = t.colCount > 1, label = { Text(stringResource(R.string.delete_column)) }, leadingIcon = { Icon(Icons.Rounded.Remove, null, Modifier.size(18.dp)) })
                FilterChip(selected = t.borders, onClick = { t.borders = !t.borders; bump() }, label = { Text(stringResource(R.string.table_lines)) }, leadingIcon = { Icon(Icons.Rounded.BorderAll, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.sortBy(cell.second); bump() }, label = { Text(stringResource(R.string.sort_column_a_z)) }, leadingIcon = { Icon(Icons.Rounded.SortByAlpha, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.transpose(); cell = 0 to 0; bump() }, label = { Text(stringResource(R.string.transpose_table)) }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.autoFitWidths(); bump() }, label = { Text(stringResource(R.string.auto_fit_columns)) }, leadingIcon = { Icon(Icons.Rounded.FitScreen, null, Modifier.size(18.dp)) })
            }
            // Merge / split, shading, padding, borders, header row and text direction for the selected cell / table.
            val cellScroll = rememberScrollState()
            Row(Modifier.scrollFade(cellScroll).horizontalScroll(cellScroll), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = { t.mergeCells(cell.first, cell.second, 1, 2); bump() },
                    enabled = cell.second + 1 < t.colCount, label = { Text(stringResource(R.string.merge_right)) },
                    leadingIcon = { Icon(Icons.Rounded.Merge, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.mergeCells(cell.first, cell.second, 2, 1); bump() },
                    enabled = cell.first + 1 < t.rowCount, label = { Text(stringResource(R.string.merge_down)) },
                    leadingIcon = { Icon(Icons.Rounded.Merge, null, Modifier.size(18.dp)) })
                AssistChip(onClick = { t.splitCell(cell.first, cell.second); bump() },
                    enabled = t.spanAt(cell.first, cell.second) != 1 to 1, label = { Text(stringResource(R.string.split_cell)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CallSplit, null, Modifier.size(18.dp)) })
                FilterChip(selected = t.repeatHeader, onClick = { t.repeatHeader = !t.repeatHeader; bump() },
                    label = { Text(stringResource(R.string.repeat_header_row)) })
                val dir = (t.textDir[TableData.richKey(cell.first, cell.second)] ?: 0).coerceIn(0, 2)
                AssistChip(onClick = {
                    val k = TableData.richKey(cell.first, cell.second)
                    if (dir == 2) t.textDir.remove(k) else t.textDir[k] = dir + 1; bump()
                }, label = { Text(stringResource(R.string.label_value, stringResource(R.string.text_direction), stringResource(
                    listOf(R.string.text_horizontal, R.string.text_bottom_to_top, R.string.text_top_to_bottom)[dir]))) },
                    leadingIcon = { Icon(Icons.Rounded.TextRotateVertical, null, Modifier.size(18.dp)) })
                // Where the text sits in the cell, top to bottom: top, centre, bottom in turn.
                val va = (t.vAlign[TableData.richKey(cell.first, cell.second)] ?: 0).coerceIn(0, 2)
                AssistChip(onClick = {
                    val k = TableData.richKey(cell.first, cell.second)
                    if (va == 2) t.vAlign.remove(k) else t.vAlign[k] = va + 1; bump()
                }, label = { Text(stringResource(R.string.label_value, stringResource(R.string.sheet_valign), stringResource(
                    listOf(R.string.sheet_valign_top, R.string.sheet_valign_middle, R.string.sheet_valign_bottom)[va.coerceIn(0, 2)]))) },
                    leadingIcon = { Icon(Icons.Rounded.VerticalAlignCenter, null, Modifier.size(18.dp)) })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cell_shading), style = MaterialTheme.typography.labelMedium)
                listOf(0, 0xFFDDEBF7.toInt(), 0xFFFFF2CC.toInt(), 0xFFE2EFDA.toInt(), 0xFFFCE4EC.toInt(), 0xFFD9D9D9.toInt()).forEach { c ->
                    val swatchName = if (c == 0) stringResource(R.string.no_fill) else colourName(c)   // spoken by TalkBack
                    val cur = t.shading[TableData.richKey(cell.first, cell.second)] ?: 0
                    Surface(onClick = {
                        val k = TableData.richKey(cell.first, cell.second)
                        if (c == 0) t.shading.remove(k) else t.shading[k] = c; bump()
                    }, shape = MaterialTheme.shapes.small, color = if (c == 0) render.paper else Color(c),
                        modifier = Modifier.minimumInteractiveComponentSize().size(32.dp).semantics { contentDescription = swatchName; this.selected = cur == c }) {
                        Box(Modifier.fillMaxSize().pickRing(cur == c, MaterialTheme.shapes.small)) }
                }
                Text(stringResource(R.string.cell_padding), style = MaterialTheme.typography.labelMedium)
                ExIconButton(onClick = { t.cellPad = (t.cellPad - 1f).coerceAtLeast(0f); bump() }) {
                    Icon(Icons.Rounded.Remove, stringResource(R.string.decrease_cell_padding)) }
                Text(stringResource(R.string.points_n, t.cellPad.toInt().toString()), style = MaterialTheme.typography.labelLarge)
                ExIconButton(onClick = { t.cellPad = (t.cellPad + 1f).coerceAtMost(36f); bump() }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.increase_cell_padding)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(R.string.border_single, R.string.border_double, R.string.border_dashed, R.string.border_dotted, R.string.border_thick)
                    .forEachIndexed { v, id ->
                        FilterChip(selected = t.borderStyle == v, onClick = { t.borderStyle = v; t.lines = emptyList(); bump() }, label = { Text(stringResource(id)) })
                    }
            }
            HorizontalDivider()
            AssistChip(onClick = onDelete, label = { Text(stringResource(R.string.delete_table)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp)) },
                colors = AssistChipDefaults.assistChipColors(labelColor = MaterialTheme.colorScheme.error, leadingIconContentColor = MaterialTheme.colorScheme.error))
        } }
    }
}

/**
 * A table row is as high as its highest cell, so that the fills and lines of the others go down to its end. A row of more pixels than
 * one box on the screen can have takes the heights of its cells as they are (a cell with thousands of lines stopped the app).
 */
private fun Modifier.cellHeight(): Modifier = layout { m, c ->
    val most = if (c.maxWidth < 8_000) 260_000 else 32_000
    val h = m.minIntrinsicHeight(c.maxWidth)
    val p = m.measure(if (h <= most) c.copy(minHeight = h, maxHeight = h) else c.copy(minHeight = 0))
    layout(p.width, p.height) { p.placeRelative(0, 0) }
}

/**
 * Column widths (dp) for a table [avail] wide: each column takes its share [fr], but never less than its widest word
 * [minW] (capped at 60% of the width, so one long link does not take the table). A column that grows takes the room
 * from the columns that have room to give; when there is not enough, the table is wider than [avail] and scrolls.
 */
internal fun fitColumns(frIn: List<Float>, minWIn: List<Float>, availIn: Float): List<Float> {
    val n = frIn.size
    if (n == 0) return emptyList()
    // Shares and word widths come from the file: a negative, infinite or not-a-number value
    // must not turn into a negative or non-finite column width for Compose.
    // Normalise by the largest share first: huge finite shares (1e38) sum to infinity.
    val raw = frIn.map { if (it.isFinite()) it.coerceAtLeast(0f) else 0f }
    val maxShare = raw.maxOrNull() ?: 0f
    val fr = if (maxShare > 0f) raw.map { it / maxShare } else raw
    val minW = minWIn.map { if (it.isFinite()) it.coerceAtLeast(0f) else 0f }
    val avail = if (availIn.isFinite()) availIn.coerceIn(0f, 100_000f) else 0f
    val sum = fr.sum().takeIf { it > 0f && it.isFinite() } ?: n.toFloat()
    val want = List(n) { (fr[it].takeIf { sum > 0f } ?: 1f) / sum * avail }
    val floor = List(n) { minOf(minW.getOrElse(it) { 0f }, avail * 0.6f) }
    val w = MutableList(n) { maxOf(want[it], floor[it]) }
    var over = w.sum() - avail
    if (over > 0f) {
        // Take the extra from the columns above their floor, in proportion to the room each has.
        val room = List(n) { (w[it] - floor[it]).coerceAtLeast(0f) }
        val total = room.sum()
        if (total > 0f) {
            val take = minOf(over, total)
            for (i in 0 until n) w[i] -= room[i] / total * take
        }
    }
    return w.map { if (it.isFinite()) it.coerceIn(0f, 100_000f) else 0f }
}

/** A table cell's own paragraphs, drawn with their styles and run formatting like body text. */
@Composable
private fun RichCell(ps: List<Para>, render: DocRender, modifier: Modifier, vAlign: Int = 0) {
    Column(modifier, verticalArrangement = when (vAlign) { 1 -> Arrangement.Center; 2 -> Arrangement.Bottom; else -> Arrangement.Top }) {
        for (p in ps) {
            if (p.image != null || p.table != null) continue
            val look = render.looks.of(p)
            val style = docTextStyle(look, p, render)
            val lead = if (p.style == PStyle.BULLET) render.looks.bullet(p.level) + "  " else ""
            val text = androidx.compose.ui.text.buildAnnotatedString {
                append(lead)
                for (run in p.runs) { if (run.hidden) continue; val t = shownCase(showTabs(run.text), run); val sp = runSpan(run, render); if (sp != null) withStyle(sp) { append(t) } else append(t) }
            }
            val before = ((p.before ?: look.before).safePt() * render.scale.safePt(8f)).dp.safePad(24.dp); val after = ((p.after ?: look.after).safePt() * render.scale.safePt(8f)).dp.safePad(24.dp)
            var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
            // Double strikethrough is drawn from the layout (the bullet in front shifts the runs by its length).
            val struck = if (p.runs.any { it.doubleStrike }) listOf(Run(lead)) + p.runs.filterNot { it.hidden } else emptyList()
            Text(text, Modifier.fillMaxWidth().padding(start = (p.indent.safePt() * render.scale.safePt(8f)).dp.safePad(), top = before, bottom = after)
                .drawWithContent { drawContent(); val l = layout; if (l != null && struck.isNotEmpty()) drawDoubleStrikes(l, struck, render) { run ->
                    if (run.size > 0f) (run.size * render.scale).sp.toPx() else if (style.fontSize.isSpecified) style.fontSize.toPx() else 14.sp.toPx() } },
                style = style, onTextLayout = { layout = it })
        }
    }
}

/**
 * A plain text field over a String held in a document model. The field keeps its own [TextFieldState]; typing reports the new text, and a
 * change that comes from outside (undo, find and replace, another row moving into this slot) replaces the field's text.
 */
@Composable
internal fun ModelTextField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    textStyle: androidx.compose.ui.text.TextStyle = androidx.compose.ui.text.TextStyle.Default,
    cursorBrush: androidx.compose.ui.graphics.Brush = SolidColor(androidx.compose.ui.graphics.Color.Black),
    placeholder: (@Composable () -> Unit)? = null,
) {
    val state = androidx.compose.foundation.text.input.rememberTextFieldState(value)
    val latest by rememberUpdatedState(value)
    val report by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) { if (state.text.toString() != value) state.edit { replace(0, length, value) } }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (it != latest) report(it) }
    }
    BasicTextField(state, modifier, textStyle = textStyle, cursorBrush = cursorBrush,
        decorator = placeholder?.let { p -> androidx.compose.foundation.text.input.TextFieldDecorator { inner -> if (state.text.isEmpty()) p(); inner() } })
}
