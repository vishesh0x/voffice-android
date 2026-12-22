package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.platform.testTag
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.core.queryMeta
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.*
import kotlin.math.roundToInt

/** A chip showing a time with a menu of [choices] (ms); with [def], 0 is offered as the default length. */
@Composable
internal fun TimeChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ms: Int, def: Int?, choices: List<Int>, set: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip({ open = true }, label = { Text(if (def != null && ms == 0) seconds(def) else seconds(ms)) }, leadingIcon = { Icon(icon, label, Modifier.size(18.dp)) })
        DropdownMenu(open, { open = false }) {
            if (def != null) DropdownMenuItem(text = { Text(stringResource(R.string.default_length) + " · " + seconds(def)) }, onClick = { open = false; set(0) },
                trailingIcon = if (ms == 0) ({ Icon(Icons.Rounded.Check, null) }) else null)
            choices.forEach { v -> DropdownMenuItem(text = { Text(seconds(v)) }, onClick = { open = false; set(v) }, trailingIcon = if (ms == v && !(def != null && v == 0)) ({ Icon(Icons.Rounded.Check, null) }) else null) }
        }
    }
}

/** Bold, italic, underline, size, alignment and colour of one line of slide text. */
internal fun fmtSpacing(v: Float) = if (v == v.roundToInt().toFloat()) "${v.roundToInt()}" else String.format(java.util.Locale.getDefault(), "%.2f", v).trimEnd('0')

@Composable
internal fun LineFormatRow(l: SLine, set: (LineFmt) -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(vertical = 4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                ExIconToggle(l.bold, { set(LineFmt(bold = it)) }) { Icon(Icons.Rounded.FormatBold, stringResource(R.string.bold)) }
                ExIconToggle(l.italic, { set(LineFmt(italic = it)) }) { Icon(Icons.Rounded.FormatItalic, stringResource(R.string.italic)) }
                ExIconToggle(l.underline, { set(LineFmt(underline = it)) }) { Icon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline)) }
                ExIconButton(onClick = { set(LineFmt(sizePt = stepSize(l.sizePt, -1))) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.smaller_text)) }
                Text(l.sizePt.roundToInt().toString(), style = MaterialTheme.typography.titleSmall)
                ExIconButton(onClick = { set(LineFmt(sizePt = stepSize(l.sizePt, 1))) }) { Icon(Icons.Rounded.Add, stringResource(R.string.larger_text)) }
                ExIconToggle(l.align == 0, { set(LineFmt(align = 0)) }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, stringResource(R.string.align_left)) }
                ExIconToggle(l.align == 1, { set(LineFmt(align = 1)) }) { Icon(Icons.Rounded.FormatAlignCenter, stringResource(R.string.align_center)) }
                ExIconToggle(l.align == 2, { set(LineFmt(align = 2)) }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, stringResource(R.string.align_right)) }
            }
            // Lists, indent, font and spacing
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                ExIconToggle(l.bullet && !l.numbered, { set(LineFmt(list = if (it) Lists.BULLET else Lists.NONE)) }) { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.bulleted_list)) }
                ExIconToggle(l.numbered, { set(LineFmt(list = if (it) Lists.NUMBER else Lists.NONE)) }) { Icon(Icons.Rounded.FormatListNumbered, stringResource(R.string.numbered_list)) }
                ExIconButton(enabled = l.level > 0, onClick = { set(LineFmt(level = l.level - 1)) }) { Icon(Icons.AutoMirrored.Rounded.FormatIndentDecrease, stringResource(R.string.decrease_indent)) }
                ExIconButton(enabled = l.level < 4 && (l.bullet || l.numbered), onClick = { set(LineFmt(level = l.level + 1)) }) { Icon(Icons.AutoMirrored.Rounded.FormatIndentIncrease, stringResource(R.string.increase_indent)) }
                var fonts by remember { mutableStateOf(false) }
                Box {
                    ExTextButton(onClick = { fonts = true }) { Icon(Icons.Rounded.FontDownload, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(l.font ?: stringResource(R.string.theme_font), maxLines = 1) }
                    DropdownMenu(fonts, { fonts = false }) {
                        SlideFonts.forEach { f -> DropdownMenuItem(text = { Text(f) }, trailingIcon = { if (l.font == f) Icon(Icons.Rounded.Check, null) }, onClick = { fonts = false; set(LineFmt(font = f)) }) }
                    }
                }
                var spacing by remember { mutableStateOf(false) }
                Box {
                    ExTextButton(onClick = { spacing = true }) { Icon(Icons.Rounded.FormatLineSpacing, stringResource(R.string.line_spacing), Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.spacing_x, fmtSpacing(l.spacing))) }
                    DropdownMenu(spacing, { spacing = false }) {
                        listOf(1f, 1.15f, 1.5f, 2f).forEach { v -> DropdownMenuItem(text = { Text(stringResource(R.string.spacing_x, fmtSpacing(v))) }, trailingIcon = { if (kotlin.math.abs(l.spacing - v) < 0.01f) Icon(Icons.Rounded.Check, null) }, onClick = { spacing = false; set(LineFmt(spacing = v)) }) }
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SlideTextColors.forEach { c -> Swatch(c, l.color == c, stringResource(R.string.text_color)) { set(LineFmt(color = c)) } }
            }
        }
    }
}

@Composable
internal fun Swatch(c: Int, on: Boolean, label: String, onClick: () -> Unit) {
    val spoken = colourName(c)
    Box(Modifier.size(40.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = spoken; selected = on }.testTag("#%06X".format(c and 0xFFFFFF)),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(28.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).background(Color(c)).border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch))
    }
}

/** A small picture of a layout's boxes for the New slide menu. */
@Composable
internal fun LayoutGlyph(l: Int) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.size(32.dp, 20.dp).border(1.dp, c, MaterialTheme.shapes.extraSmall)) {
        when (l) {
            SlideLayouts.TITLE -> { Box(Modifier.align(Alignment.Center).offset(y = (-2).dp).size(20.dp, 3.dp).background(c)); Box(Modifier.align(Alignment.Center).offset(y = 3.dp).size(12.dp, 2.dp).background(c)) }
            SlideLayouts.CONTENT -> { Box(Modifier.padding(start = 4.dp, top = 3.dp).size(18.dp, 3.dp).background(c)); Column(Modifier.padding(start = 4.dp, top = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { repeat(3) { Box(Modifier.size(14.dp, 1.dp).background(c)) } } }
            SlideLayouts.SECTION -> Box(Modifier.align(Alignment.CenterStart).padding(start = 4.dp).size(20.dp, 3.dp).background(c))
            SlideLayouts.TITLE_ONLY -> Box(Modifier.padding(start = 4.dp, top = 3.dp).size(18.dp, 3.dp).background(c))
            SlideLayouts.TWO_CONTENT, SlideLayouts.COMPARISON -> { Box(Modifier.padding(start = 4.dp, top = 3.dp).size(24.dp, 3.dp).background(c))
                Box(Modifier.padding(start = 4.dp, top = 9.dp).size(11.dp, 7.dp).background(c)); Box(Modifier.padding(start = 17.dp, top = 9.dp).size(11.dp, 7.dp).background(c)) }
            SlideLayouts.CONTENT_CAPTION -> { Box(Modifier.padding(start = 4.dp, top = 3.dp).size(9.dp, 3.dp).background(c))
                Box(Modifier.padding(start = 16.dp, top = 3.dp).size(12.dp, 13.dp).background(c)) }
            SlideLayouts.PICTURE_CAPTION -> { Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp).size(16.dp, 9.dp).background(c))
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(18.dp, 2.dp).background(c)) }
            else -> {}
        }
    }
}

/**
 * What the canvas overlay and the edit panel share. The stage (DeckScreen) shows [ObjectOverlay] over the slide while the
 * panel ([SlideEditPanel]) sits beside or below it, and neither is given the other's state: the panel registers the
 * current slide's shapes and text callbacks here, and a marquee selection made on the canvas is picked up by the panel's
 * "select several" tools. [ObjectOverlay] also takes the same things as parameters, which win over this when given.
 */
internal object SlideCanvasBridge {
    var slide by mutableStateOf(-1)
    var shapes by mutableStateOf<List<SShape>>(emptyList())
    var setText: ((SLine, String) -> Unit)? = null
    var formatLine: ((SLine, LineFmt) -> Unit)? = null
    /** Objects picked by a marquee (or the panel's chips), by [SObject.id]. */
    var multi by mutableStateOf<Set<Int>>(emptySet())
    /** While one of [multi] is dragged on the canvas: how far, and which one the finger holds. */
    var groupDrag by mutableStateOf(Offset.Zero)
    var groupDragId by mutableStateOf<Int?>(null)

    fun register(slide: Int, shapes: List<SShape>, setText: (SLine, String) -> Unit, formatLine: (SLine, LineFmt) -> Unit) {
        if (this.slide != slide) { multi = emptySet(); groupDrag = Offset.Zero; groupDragId = null }
        this.slide = slide; this.shapes = shapes; this.setText = setText; this.formatLine = formatLine
    }
}

/**
 * Handles over the objects added in this app, on the slide itself: tap one to select it, drag it to move, drag its corner to
 * resize, double-tap its text to edit it in place, and drag on empty slide to marquee-select several (dragging one of
 * those then moves them all). The slide picture is redrawn when a gesture ends. [slide], [onSetText] and [onFormatLine]
 * feed the in-place text editor; when they are not given, the panel's registration in [SlideCanvasBridge] is used.
 */
@Composable
fun ObjectOverlay(objs: List<SObject>, selected: Int?, onSelect: (Int?) -> Unit, onMoved: (SObject, Float, Float, Float, Float) -> Unit, modifier: Modifier = Modifier,
                  menu: (@Composable androidx.compose.foundation.layout.ColumnScope.(SObject, close: () -> Unit) -> Unit)? = null,
                  slide: SlideM? = null, onSetText: ((SLine, String) -> Unit)? = null, onFormatLine: ((SLine, LineFmt) -> Unit)? = null) {
    var menuFor by remember { mutableStateOf<Int?>(null) }
    // In-place text editing: the object being edited, its editable lines as they were, and the draft.
    var editingId by remember { mutableStateOf<Int?>(null) }
    var editLines by remember { mutableStateOf<List<SLine>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    // Counts the times the editor opened: each opening gives the text field a new state with the draft and the cursor at the start.
    var editOpens by remember { mutableIntStateOf(0) }
    // The marquee rectangle being dragged on empty slide, in pixels.
    var marquee by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val shapes = slide?.shapes ?: SlideCanvasBridge.shapes
    val setText = onSetText ?: SlideCanvasBridge.setText
    val formatLine = onFormatLine ?: SlideCanvasBridge.formatLine
    fun shapeOf(o: SObject): SShape? = shapes.firstOrNull { it.key == o.id && it.lines.any { l -> l.ref != null } }
        ?: shapes.filter { it.lines.any { l -> l.ref != null } }
            .minByOrNull { kotlin.math.abs(it.x - o.x) + kotlin.math.abs(it.y - o.y) + kotlin.math.abs(it.w - o.w) + kotlin.math.abs(it.h - o.h) }
            ?.takeIf { kotlin.math.abs(it.x - o.x) < 0.03f && kotlin.math.abs(it.y - o.y) < 0.03f }
    fun openEditor(o: SObject) {
        if (setText == null) return
        val lines = shapeOf(o)?.lines?.filter { it.ref != null }.orEmpty()
        if (lines.isEmpty()) return
        editingId = o.id; editLines = lines; draft = lines.joinToString("\n") { it.words }; editOpens++; onSelect(o.id)
    }
    fun commitEditor() {
        val lines = editLines; val put = setText
        editingId = null; editLines = emptyList()
        if (put == null || lines.isEmpty()) return
        // Paragraphs only (the model has no runs to keep): extra typed lines join the last paragraph, missing ones clear.
        val parts = draft.split("\n")
        lines.forEachIndexed { i, l ->
            val text = when {
                i < lines.lastIndex -> parts.getOrElse(i) { "" }
                parts.size > lines.size -> parts.drop(i).joinToString(" ")
                else -> parts.getOrElse(i) { "" }
            }
            if (text != l.words) put(l, text)
        }
    }
    // Guide lines while a shape snaps to the slide's centre or edges, or to another shape (shared arrange logic).
    var guides by remember { mutableStateOf(emptyList<documents.core.SlideGuide>()) }
    BoxWithConstraints(modifier
        .pointerInput(objs) { detectTapGestures { onSelect(null); SlideCanvasBridge.multi = emptySet(); if (editingId != null) commitEditor() } }
        .pointerInput(objs) {
            detectDragGestures(
                onDragStart = { marquee = androidx.compose.ui.geometry.Rect(it, it) },
                onDragEnd = {
                    val r = marquee; marquee = null
                    if (r != null && size.width > 0 && size.height > 0) {
                        val r = androidx.compose.ui.geometry.Rect(
                            minOf(r.left, r.right), minOf(r.top, r.bottom), maxOf(r.left, r.right), maxOf(r.top, r.bottom))
                        val hit = objs.filter { o ->
                            val left = o.x * size.width; val top = o.y * size.height
                            left < r.right && left + o.w * size.width > r.left && top < r.bottom && top + o.h * size.height > r.top
                        }.map { it.id }.toSet()
                        SlideCanvasBridge.multi = hit
                        onSelect(hit.firstOrNull())
                    }
                },
                onDragCancel = { marquee = null }
            ) { ch, d -> ch.consume(); marquee = marquee?.let { androidx.compose.ui.geometry.Rect(it.topLeft, it.bottomRight + d) } }
        }) {
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val primary = MaterialTheme.colorScheme.primary
        for (o in objs) key(o.id) {
            var move by remember(o.x, o.y, o.w, o.h) { mutableStateOf(Offset.Zero) }
            var grow by remember(o.x, o.y, o.w, o.h) { mutableStateOf(Offset.Zero) }
            var snap by remember(o.x, o.y, o.w, o.h) { mutableStateOf<documents.core.SlideRect?>(null) }
            val on = selected == o.id
            val inMulti = o.id in SlideCanvasBridge.multi
            // A fellow member of a marquee selection follows the one being dragged.
            val follow = if (inMulti && SlideCanvasBridge.groupDragId != null && SlideCanvasBridge.groupDragId != o.id) SlideCanvasBridge.groupDrag else Offset.Zero
            val others = remember(objs, o.id) { objs.filter { it.id != o.id }.map { documents.core.SlideRect(it.x, it.y, it.w, it.h) } }
            // a picture keeps its shape: its height follows the width
            fun sizeNow(): Pair<Float, Float> {
                val w = (o.w * wPx + grow.x).coerceAtLeast(24f)
                return w to (if (o.kind == "picture") w * (o.h * hPx) / (o.w * wPx).coerceAtLeast(1f) else (o.h * hPx + grow.y).coerceAtLeast(24f))
            }
            val (rawW, rawH) = sizeNow()
            val w = snap?.let { it.w * wPx } ?: rawW; val boxH = snap?.let { it.h * hPx } ?: rawH
            fun snapNow(resize: Boolean) {
                val (sw, sh) = sizeNow()
                val r = documents.core.SlideRect((o.x * wPx + move.x) / wPx, (o.y * hPx + move.y) / hPx, sw / wPx, sh / hPx)
                val s = runCatching {
                    if (resize) documents.core.slideSnapResize(r, others, null, SNAP_TOL, true, true) else documents.core.slideSnap(r, others, null, SNAP_TOL)
                }.getOrNull()
                snap = s?.rect; guides = s?.guides.orEmpty()
            }
            // The gesture handlers below live as long as [o]: they call the newest commit, and it reads the drag as it is now (a size
            // kept from when the drag started made every corner resize spring back).
            val commit = rememberUpdatedState {
                val (rw, rh) = sizeNow(); val sn = snap
                val wNow = sn?.let { it.w * wPx } ?: rw; val hNow = sn?.let { it.h * hPx } ?: rh
                val nx = (sn?.x ?: ((o.x * wPx + move.x) / wPx)).coerceIn(0f, 1f - 0.02f); val ny = (sn?.y ?: ((o.y * hPx + move.y) / hPx)).coerceIn(0f, 1f - 0.02f)
                guides = emptyList()
                // Dragging one of a marquee selection moves the rest by the same amount.
                val dx = nx - o.x; val dy = ny - o.y
                if (o.id in SlideCanvasBridge.multi && SlideCanvasBridge.multi.size > 1 && (dx != 0f || dy != 0f)) {
                    objs.filter { it.id in SlideCanvasBridge.multi && it.id != o.id }.forEach { m ->
                        onMoved(m, (m.x + dx).coerceIn(0f, 1f - 0.02f), (m.y + dy).coerceIn(0f, 1f - 0.02f), m.w, m.h)
                    }
                }
                SlideCanvasBridge.groupDrag = Offset.Zero; SlideCanvasBridge.groupDragId = null
                onMoved(o, nx, ny, (wNow / wPx).coerceIn(0.03f, 1f), (hNow / hPx).coerceIn(0.03f, 1f))
            }
            val spoken = objectName(o)   // TalkBack read the code word ("roundRect", "rightArrow")
            Box(Modifier.offset { IntOffset(((snap?.let { it.x * wPx } ?: (o.x * wPx + move.x)) + follow.x).roundToInt(), ((snap?.let { it.y * hPx } ?: (o.y * hPx + move.y)) + follow.y).roundToInt()) }
                .size(with(density) { w.toDp() }, with(density) { boxH.toDp() })
                .border(if (on || inMulti) 2.dp else 1.dp, if (on || inMulti) primary else primary.copy(alpha = if (o.fromFile) 0.22f else 0.35f))
                .background(if (inMulti && !on) primary.copy(alpha = 0.10f) else Color.Transparent)
                .background(if (on && (move != Offset.Zero || grow != Offset.Zero)) primary.copy(alpha = 0.12f) else Color.Transparent)
                .semantics { contentDescription = spoken; this.selected = on }.testTag("obj:" + o.kind)
                .then(if (menu != null) Modifier.onRightClick { onSelect(o.id); menuFor = o.id } else Modifier)
                .pointerInput(o) { detectTapGestures(onLongPress = if (menu != null) ({ onSelect(o.id); menuFor = o.id }) else null,
                    onDoubleTap = { openEditor(o) }) { onSelect(o.id) } }
                .pointerInput(o) { detectDragGestures(onDragStart = { onSelect(o.id); if (o.id in SlideCanvasBridge.multi) { SlideCanvasBridge.groupDragId = o.id; SlideCanvasBridge.groupDrag = Offset.Zero } },
                    onDragEnd = { commit.value() },
                    onDragCancel = { move = Offset.Zero; snap = null; guides = emptyList(); SlideCanvasBridge.groupDrag = Offset.Zero; SlideCanvasBridge.groupDragId = null }) { ch, d ->
                    ch.consume(); move += d; if (SlideCanvasBridge.groupDragId == o.id) SlideCanvasBridge.groupDrag = move; snapNow(false) } }) {
                // A 48dp touch area round the 22dp dot (the dot alone was hard to hit with a finger).
                if (on) Box(Modifier.align(Alignment.BottomEnd).offset(24.dp, 24.dp).size(48.dp)
                    .pointerInput(o) { detectDragGestures(onDragEnd = { commit.value() }, onDragCancel = { grow = Offset.Zero; snap = null; guides = emptyList() }) { ch, d -> ch.consume(); grow += d; if (o.kind != "picture") snapNow(true) } },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(22.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.dot).background(primary).border(2.dp, Color.White, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.dot))
                }
                if (menu != null && menuFor == o.id) androidx.compose.material3.DropdownMenu(true, { menuFor = null }) { menu(o) { menuFor = null } }
            }
        }
        marquee?.let { r ->
            val norm = androidx.compose.ui.geometry.Rect(minOf(r.left, r.right), minOf(r.top, r.bottom), maxOf(r.left, r.right), maxOf(r.top, r.bottom))
            Box(Modifier.offset { IntOffset(norm.left.roundToInt(), norm.top.roundToInt()) }
                .size(with(density) { norm.width.toDp() }, with(density) { norm.height.toDp() })
                .background(primary.copy(alpha = 0.12f)).border(1.dp, primary))
        }
        // The in-place text editor, over the shape being edited (double-tap opened it).
        val editing = objs.firstOrNull { it.id == editingId }
        if (editing != null && editLines.isNotEmpty()) {
            val focus = remember(editing.id) { FocusRequester() }
            LaunchedEffect(editing.id) { quietly { focus.requestFocus() } }
            val first = editLines.first()
            val boxW = maxOf(editing.w * wPx, with(density) { 260.dp.toPx() }).coerceAtMost(wPx)
            val left = (editing.x * wPx).coerceIn(0f, (wPx - boxW).coerceAtLeast(0f))
            // With the keyboard open the editor sits at the top of the stage, so the keyboard cannot cover it.
            val imeOpen = androidx.compose.foundation.layout.WindowInsets.isImeVisible
            Surface(Modifier.offset { IntOffset(left.roundToInt(), if (imeOpen) 0 else (editing.y * hPx).roundToInt()) }
                .width(with(density) { boxW.toDp() }), shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val field = remember(editOpens) { androidx.compose.foundation.text.input.TextFieldState(draft, androidx.compose.ui.text.TextRange.Zero) }
                    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect { draft = it } }
                    // No more lines than the box has paragraphs: extra lines were joined into the last one when Done was pressed.
                    val maxBreaks = editLines.size - 1
                    BasicTextField(field, Modifier.fillMaxWidth().heightIn(min = 48.dp).focusRequester(focus),
                        inputTransformation = androidx.compose.foundation.text.input.InputTransformation { if (asCharSequence().count { it == '\n' } > maxBreaks) revertAllChanges() },
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary))
                    if (formatLine != null) LineFormatRow(first) { f -> formatLine(first, f) }
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        ExIconButton(onClick = { editingId = null; editLines = emptyList() }) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
                        ExIconButton(onClick = { commitEditor() }) { Icon(Icons.Rounded.Check, stringResource(R.string.done)) }
                    }
                }
            }
        }
        if (guides.isNotEmpty()) {
            val guide = MaterialTheme.colorScheme.tertiary
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                guides.forEach { g ->
                    if (g.vertical) drawLine(guide, Offset(g.pos * size.width, 0f), Offset(g.pos * size.width, size.height), 2f, pathEffect = dash)
                    else drawLine(guide, Offset(0f, g.pos * size.height), Offset(size.width, g.pos * size.height), 2f, pathEffect = dash)
                }
            }
        }
    }
}

/** How near (a fraction of the slide) a dragged edge or centre must come to a guide before it snaps. */
private const val SNAP_TOL = 0.012f

internal val ObjColors = listOf(0xFF4F7CAC, 0xFFE07A5F, 0xFF81B29A, 0xFFF2CC8F, 0xFF9B72AA, 0xFF181816, 0xFFFFFFFF).map { it.toInt() }

/** What a shape is called in the editor: its own text when it has some, else its kind. */
@Composable
internal fun objectName(o: SObject): String = o.label.takeIf { it.isNotBlank() && o.kind != "picture" }?.let { if (it.length > 24) it.take(23) + "…" else it } ?: kindName(o.kind)

@Composable
private fun kindName(k: String) = stringResource(when (k) {
    "picture" -> R.string.picture; "text" -> R.string.text_box; "roundRect" -> R.string.shape_rounded; "ellipse" -> R.string.shape_ellipse
    "triangle" -> R.string.shape_triangle; "rightArrow" -> R.string.shape_arrow; "star5" -> R.string.shape_star; "rect" -> R.string.shape_rectangle
    "diamond" -> R.string.shape_diamond; "pentagon" -> R.string.shape_pentagon; "hexagon" -> R.string.shape_hexagon; "octagon" -> R.string.shape_octagon
    "parallelogram" -> R.string.shape_parallelogram; "leftArrow" -> R.string.shape_left_arrow; "upArrow" -> R.string.shape_up_arrow; "downArrow" -> R.string.shape_down_arrow
    "chevron" -> R.string.shape_chevron; "heart" -> R.string.shape_heart; "plus" -> R.string.shape_plus; "wedgeRectCallout" -> R.string.shape_callout
    "table" -> R.string.anim_table; "chart" -> R.string.anim_chart; "line" -> R.string.line; "group" -> R.string.shape_group; else -> R.string.anim_shape })

/** A small drawing of a preset shape for the Shape menu (the same outline the slide renderer draws). */
@Composable
internal fun ShapeGlyph(k: String) {
    val c = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.size(24.dp, 20.dp)) {
        drawIntoCanvas { cv -> val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = c.toArgb() }
            Pptx.drawShape(cv.nativeCanvas, k, 1f, 1f, size.width - 2f, size.height - 2f, p) }
    }
}

/** A small grid for the Table menu. */
@Composable
internal fun TableGlyph(rows: Int, cols: Int) {
    val c = MaterialTheme.colorScheme.onSurfaceVariant; val head = MaterialTheme.colorScheme.primary
    androidx.compose.foundation.Canvas(Modifier.size(24.dp, 20.dp)) {
        val cw = size.width / cols; val rh = size.height / rows
        drawRect(head, size = androidx.compose.ui.geometry.Size(size.width, rh))
        for (r in 0..rows) drawLine(c, Offset(0f, r * rh), Offset(size.width, r * rh), 1.5f)
        for (k in 0..cols) drawLine(c, Offset(k * cw, 0f), Offset(k * cw, size.height), 1.5f)
    }
}

/**
 * Everything for the selected shape: order, duplicate and delete; aligning it to the slide's edges or centre; position and
 * size; rotation (where the format keeps it); fill and outline colours, each with "none".
 */
@Composable
internal fun ShapeEditor(d: DeckDoc, o: SObject, move: (Float, Float, Float, Float) -> Unit, fill: (Int?) -> Unit, outline: (Int?) -> Unit, rotate: (Float) -> Unit,
                         duplicate: () -> Unit, delete: () -> Unit, order: (Boolean) -> Unit,
                         table: ((List<List<String>>, Boolean) -> Unit)? = null, cells: List<List<String>>? = null, fixedSize: Boolean = false,
                         /** To the front (2) or the back (3) of the drawing order. */
                         orderAll: ((Int) -> Unit)? = null, flip: ((Boolean) -> Unit)? = null, ends: ((Int, Int) -> Unit)? = null, ungroup: (() -> Unit)? = null,
                         /** Gradient, transparency, outline weight and dash, and shadow ([ShapeLookEditor]), given whether the shape takes fills and lines. */
                         look: (@Composable (Boolean, Boolean) -> Unit)? = null) {
    val name = kindName(o.kind)
    Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                ExIconButton(onClick = duplicate) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.duplicate_x, name)) }
                ExIconButton(onClick = delete) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete_x, name)) }
            }
            // Drawing order, flips and ungroup
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.arrange), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                if (orderAll != null) ExIconButton(onClick = { orderAll(3) }) { Icon(Icons.Rounded.VerticalAlignBottom, stringResource(R.string.send_to_back)) }
                ExIconButton(onClick = { order(false) }) { Icon(Icons.Rounded.FlipToBack, stringResource(R.string.send_backward)) }
                ExIconButton(onClick = { order(true) }) { Icon(Icons.Rounded.FlipToFront, stringResource(R.string.bring_forward)) }
                if (orderAll != null) ExIconButton(onClick = { orderAll(2) }) { Icon(Icons.Rounded.VerticalAlignTop, stringResource(R.string.bring_to_front)) }
                if (flip != null) {
                    ExIconButton(onClick = { flip(true) }) { Icon(Icons.Rounded.Flip, stringResource(R.string.flip_horizontal)) }
                    ExIconButton(onClick = { flip(false) }) { Icon(Icons.Rounded.Flip, stringResource(R.string.flip_vertical), Modifier.rotate(90f)) }
                }
                if (ungroup != null) ExTextButton(onClick = ungroup) { Text(stringResource(R.string.ungroup)) }
            }
            if (ends != null) LineEnds(o.head, o.tail, ends)
            // Align to the slide: two rows of three, so every button fits the panel width
            // (a 72dp label plus six 48dp icon buttons overflows it and clips the last ones).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.align_on_slide), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                ExIconButton(onClick = { move(0f, o.y, o.w, o.h) }) { Icon(Icons.AutoMirrored.Rounded.AlignHorizontalLeft, stringResource(R.string.align_slide_left)) }
                ExIconButton(onClick = { move((1f - o.w) / 2f, o.y, o.w, o.h) }) { Icon(Icons.Rounded.AlignHorizontalCenter, stringResource(R.string.align_slide_hcentre)) }
                ExIconButton(onClick = { move(1f - o.w, o.y, o.w, o.h) }) { Icon(Icons.AutoMirrored.Rounded.AlignHorizontalRight, stringResource(R.string.align_slide_right)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(72.dp))
                ExIconButton(onClick = { move(o.x, 0f, o.w, o.h) }) { Icon(Icons.Rounded.AlignVerticalTop, stringResource(R.string.align_slide_top)) }
                ExIconButton(onClick = { move(o.x, (1f - o.h) / 2f, o.w, o.h) }) { Icon(Icons.Rounded.AlignVerticalCenter, stringResource(R.string.align_slide_vcentre)) }
                ExIconButton(onClick = { move(o.x, 1f - o.h, o.w, o.h) }) { Icon(Icons.Rounded.AlignVerticalBottom, stringResource(R.string.align_slide_bottom)) }
            }
            @Composable fun row(label: String, v: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium); ExSlider(v.coerceIn(range), set, Modifier.weight(1f), range) }
            }
            row(stringResource(R.string.left_pos), o.x, 0f..(1f - o.w).coerceAtLeast(0.01f)) { move(it, o.y, o.w, o.h) }
            row(stringResource(R.string.top_pos), o.y, 0f..(1f - o.h).coerceAtLeast(0.01f)) { move(o.x, it, o.w, o.h) }
            row(stringResource(R.string.width), o.w, 0.03f..1f) { move(o.x, o.y, it, if (o.kind == "picture") it * o.h / o.w.coerceAtLeast(0.001f) else o.h) }
            if (o.kind != "picture") row(stringResource(R.string.height), o.h, 0.03f..1f) { move(o.x, o.y, o.w, it) }
            if (d.supportsRotation && o.kind != "table" && o.kind != "chart") row(stringResource(R.string.rotation_deg, o.rotation.roundToInt()), ((o.rotation + 180f) % 360f + 360f) % 360f - 180f, -180f..180f) { rotate(((it.roundToInt() + 360) % 360).toFloat()) }
            val fills = o.kind !in setOf("picture", "line", "group", "table", "chart")
            val lines = o.kind !in setOf("group", "table", "chart")
            if (table != null && cells != null) TableCells(cells, fixedSize, table)
            if (fills) ColourRow(stringResource(R.string.fill), o.color, stringResource(R.string.no_fill), fill)
            if (lines) ColourRow(stringResource(R.string.outline_colour), o.outline, stringResource(R.string.no_outline), outline)
            look?.invoke(fills, lines)
        }
    }
}

@Composable
private fun ColourRow(label: String, current: Int?, noneLabel: String, set: (Int?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(40.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).clickable(onClickLabel = noneLabel) { set(null) }.semantics { contentDescription = noneLabel; selected = current == null }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(28.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch).border(if (current == null) 3.dp else 1.dp, if (current == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FormatColorReset, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ObjColors.forEach { c -> Swatch(c, current == c, label) { set(c) } }
    }
}

/**
 * A slide table's cells as text fields, row by row, with buttons to add or remove the last row and column. Every change rewrites
 * the table in the file ([set]'s second argument: typing, so keystrokes share one undo step). A table with merged cells
 * ([fixedSize]) keeps its size, so it shows a note in place of the row and column buttons.
 */
@Composable
private fun TableCells(cells: List<List<String>>, fixedSize: Boolean, set: (List<List<String>>, Boolean) -> Unit) {
    val cols = cells.maxOfOrNull { it.size } ?: 0
    val grid = cells.map { r -> r + List(cols - r.size) { "" } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
        Text(stringResource(R.string.table_rows_cols, grid.size, cols), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                grid.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEachIndexed { c, v ->
                            val label = stringResource(R.string.cell_rc, r + 1, c + 1)
                            OutlinedTextField(v, { nv -> set(grid.mapIndexed { ri, rr -> if (ri == r) rr.mapIndexed { ci, x -> if (ci == c) nv else x } else rr }, true) },
                                Modifier.width(120.dp).semantics { contentDescription = label },
                                textStyle = MaterialTheme.typography.bodyMedium.let { if (r == 0) it.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else it })
                        }
                    }
                }
            }
        }
        if (fixedSize) Text(stringResource(R.string.table_merged_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExOutlinedButton(onClick = { set(grid + listOf(List(cols) { "" }), false) }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add_row)) }
            ExOutlinedButton(enabled = grid.size > 1, onClick = { set(grid.dropLast(1), false) }) { Icon(Icons.Rounded.Remove, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.remove_row)) }
            ExOutlinedButton(onClick = { set(grid.map { it + "" }, false) }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add_column)) }
            ExOutlinedButton(enabled = cols > 1, onClick = { set(grid.map { it.dropLast(1) }, false) }) { Icon(Icons.Rounded.Remove, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.remove_column)) }
        }
    }
}


/** A preset's name for screen readers and tooltips: "flowChartDecision" reads "Flow chart decision". */
internal fun presetName(k: String): String =
    k.replace(Regex("([a-z])([A-Z0-9])"), "$1 $2").replace(Regex("([A-Z])([A-Z][a-z])"), "$1 $2").lowercase().replaceFirstChar { it.uppercase() }

@Composable
internal fun shapeGroupName(g: String) = stringResource(when (g) {
    "lines" -> R.string.shapes_lines; "arrows" -> R.string.shapes_arrows; "flowchart" -> R.string.shapes_flowchart
    "stars" -> R.string.shapes_stars; "callouts" -> R.string.shapes_callouts; else -> R.string.shapes_basic })

/** The arrow ends of a line or connector: none, triangle, stealth, diamond, oval or open arrow at each end. */
@Composable
private fun LineEnds(head: Int, tail: Int, set: (Int, Int) -> Unit) {
    val names = listOf(R.string.end_none, R.string.end_triangle, R.string.end_stealth, R.string.end_diamond, R.string.end_oval, R.string.end_arrow).map { stringResource(it) }
    @Composable fun row(label: String, v: Int, pick: (Int) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
        names.forEachIndexed { i, n -> FilterChip(v == i, { pick(i) }, label = { Text(n) }) }
    }
    row(stringResource(R.string.line_start), head) { set(it, tail) }
    row(stringResource(R.string.line_end), tail) { set(head, it) }
}

/**
 * Several selected objects: align them to each other (or to the slide), space them evenly, move them to the front or back
 * together, or put them in one group. The positions come from the shared arrange logic.
 */
@Composable
internal fun ArrangeSeveral(d: DeckDoc, sel: List<SObject>, place: (List<documents.core.SlideRect>) -> Unit, order: (Int) -> Unit, group: () -> Unit) {
    val rects = sel.map { documents.core.SlideRect(it.x, it.y, it.w, it.h) }
    fun align(how: Int) = place(documents.core.slideAlign(rects, how.toUByte(), false))
    Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(pluralStringResource(R.plurals.objects_selected, sel.size, sel.size), style = MaterialTheme.typography.titleSmall)
            // Two rows of three, as in ShapeEditor, so no button is clipped by the panel width.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.align_on_slide), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                ExIconButton(onClick = { align(0) }) { Icon(Icons.AutoMirrored.Rounded.AlignHorizontalLeft, stringResource(R.string.align_slide_left)) }
                ExIconButton(onClick = { align(1) }) { Icon(Icons.Rounded.AlignHorizontalCenter, stringResource(R.string.align_slide_hcentre)) }
                ExIconButton(onClick = { align(2) }) { Icon(Icons.AutoMirrored.Rounded.AlignHorizontalRight, stringResource(R.string.align_slide_right)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(72.dp))
                ExIconButton(onClick = { align(3) }) { Icon(Icons.Rounded.AlignVerticalTop, stringResource(R.string.align_slide_top)) }
                ExIconButton(onClick = { align(4) }) { Icon(Icons.Rounded.AlignVerticalCenter, stringResource(R.string.align_slide_vcentre)) }
                ExIconButton(onClick = { align(5) }) { Icon(Icons.Rounded.AlignVerticalBottom, stringResource(R.string.align_slide_bottom)) }
            }
            if (sel.size >= 3) Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.distribute), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                ExIconButton(onClick = { place(documents.core.slideDistribute(rects, true, false)) }) { Icon(Icons.Rounded.HorizontalDistribute, stringResource(R.string.distribute_across)) }
                ExIconButton(onClick = { place(documents.core.slideDistribute(rects, false, false)) }) { Icon(Icons.Rounded.VerticalDistribute, stringResource(R.string.distribute_down)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.arrange), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                ExIconButton(onClick = { order(3) }) { Icon(Icons.Rounded.VerticalAlignBottom, stringResource(R.string.send_to_back)) }
                ExIconButton(onClick = { order(2) }) { Icon(Icons.Rounded.VerticalAlignTop, stringResource(R.string.bring_to_front)) }
                if (d.supportsGroups) ExTextButton(onClick = group) { Text(stringResource(R.string.group_objects)) }
            }
        }
    }
}

/**
 * Playing the slide's transition and build steps in the editor, without presenting: the previous slide gives way to this
 * one the way its transition moves, then each click's shapes come in with their effect. A preview only — nothing is
 * changed. (Motion-path animations travel in the show itself; here their click is shown as the shape arriving.)
 */
@Composable
internal fun FxPreview(deck: Deck, current: Int) {
    val slide = deck.slides.getOrNull(current) ?: return
    val prev = deck.slides.getOrNull(current - 1)
    val kind = slide.fx?.kind?.toInt() ?: slide.transition
    val dir = slide.fx?.direction?.toInt() ?: SlideFx.LEFT
    var playing by remember(current, slide) { mutableStateOf(false) }
    var phase by remember(current, slide) { mutableIntStateOf(0) } // 0 still, 1 transition, 2 builds
    var step by remember(current, slide) { mutableIntStateOf(0) }
    var t by remember(current, slide) { mutableFloatStateOf(0f) }
    LaunchedEffect(playing, current, slide) {
        if (!playing) { phase = 0; step = 0; t = 0f; return@LaunchedEffect }
        suspend fun run(ms: Long) {
            val start = withFrameMillis { it }
            while (true) {
                val now = withFrameMillis { it }
                t = ((now - start).toFloat() / ms).coerceIn(0f, 1f)
                if (t >= 1f) break
            }
        }
        if (prev != null && kind != Transitions.NONE && kind != Transitions.CUT) {
            phase = 1
            val ms = (slide.fx?.durationMs?.toInt()?.takeIf { it > 0 }
                ?: runCatching { documents.core.slideTransitionDefaultMs(kind.toUInt()).toInt() }.getOrDefault(700)).coerceIn(200, 2500)
            run(ms.toLong())
        }
        phase = 2
        for (s in 1..slide.clicks) { step = s; run(650) }
        step = slide.clicks; t = 1f
        kotlinx.coroutines.delay(400)
        playing = false
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExTonalButton(onClick = { playing = !playing }) {
            Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp))
            Text(if (playing) stringResource(R.string.stop_preview) else stringResource(R.string.play_preview))
        }
        if (phase == 2 && slide.clicks > 0) Text(pageOf(step.coerceAtLeast(1), slide.clicks),
            style = MaterialTheme.typography.labelMedium.counterDirection(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (phase != 0) Box(Modifier.fillMaxWidth().aspectRatio(deck.wPt / deck.hPt).clip(MaterialTheme.shapes.small)) {
        val e = t * t * (3f - 2f * t)
        if (phase == 1 && prev != null) {
            SlideCanvas(prev, deck, Modifier.fillMaxSize())
            val dx = when (kind) { Transitions.PUSH, Transitions.COVER, Transitions.WIPE, Transitions.REVEAL ->
                if (dir == SlideFx.LEFT) (1f - e) else if (dir == SlideFx.RIGHT) -(1f - e) else 0f; else -> 0f }
            val dy = when (kind) { Transitions.PUSH, Transitions.COVER, Transitions.WIPE ->
                if (dir == SlideFx.UP) (1f - e) else if (dir == SlideFx.DOWN) -(1f - e) else 0f; else -> 0f }
            SlideCanvas(slide.atStep(0), deck, Modifier.fillMaxSize().graphicsLayer {
                alpha = if (kind in listOf(Transitions.FADE, Transitions.DISSOLVE, Transitions.MORPH, Transitions.RANDOM, Transitions.SPLIT)) e else 1f
                translationX = dx * size.width; translationY = dy * size.height
                if (kind == Transitions.ZOOM || kind == Transitions.MORPH) { scaleX = 0.85f + 0.15f * e; scaleY = scaleX }
            })
        } else {
            SlideCanvas(slide.atStep((step - 1).coerceAtLeast(0)), deck, Modifier.fillMaxSize())
            if (step >= 1) {
                val effect = slide.effectAt(step)
                SlideCanvas(slide.layerAt(step), deck, Modifier.fillMaxSize().graphicsLayer {
                    alpha = if (effect == Effects.APPEAR) 1f else e
                    if (effect == Effects.FLY_IN) translationY = (1f - e) * size.height * 0.25f
                    if (effect == Effects.ZOOM) { scaleX = 0.7f + 0.3f * e; scaleY = scaleX }
                })
            }
        }
    }
}

/**
 * The slides as a strip of thumbnails that can be reordered by long-press dragging one along the strip; the slide it
 * would land on is outlined while dragging. (The stage's own filmstrip and sorter live in DeckScreen.)
 */
@Composable
internal fun SlideFilmstrip(deck: Deck, current: Int, go: (Int) -> Unit, move: (Int, Int) -> Unit) {
    if (deck.slides.size < 2) return
    val density = LocalDensity.current
    val itemPx = with(density) { 80.dp.toPx() }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var lastDragEnd by remember { mutableLongStateOf(0L) }
    val target = dragging?.let { (it + (dragX / itemPx).roundToInt()).coerceIn(0, deck.slides.lastIndex) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        deck.slides.forEachIndexed { i, s ->
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(72.dp)
                    .graphicsLayer {
                        if (dragging == i) { translationX = dragX; alpha = 0.85f }
                    }
                    .pointerInput(i, deck.slides.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragging = i; dragX = 0f },
                            onDragEnd = {
                                val from = dragging; val to = target
                                dragging = null; dragX = 0f; lastDragEnd = System.currentTimeMillis()
                                if (from != null && to != null && from != to) { move(from, to); go(to) }
                            },
                            onDragCancel = { dragging = null; dragX = 0f }
                        ) { ch, d -> ch.consume(); dragX += d.x }
                    }
                    .clickable { if (System.currentTimeMillis() - lastDragEnd > 350) go(i) }) {
                Box(Modifier.fillMaxWidth().border(
                    if (target == i && dragging != null && dragging != i) 3.dp else if (i == current) 2.dp else 0.dp,
                    if (target == i && dragging != null && dragging != i) MaterialTheme.colorScheme.tertiary
                    else if (i == current) MaterialTheme.colorScheme.primary else Color.Transparent,
                    MaterialTheme.shapes.small)) {
                    SlideCanvas(s, deck, Modifier.fillMaxWidth().graphicsLayer { alpha = if (s.hidden) 0.45f else 1f }, border = false)
                }
                Text("${i + 1}", style = MaterialTheme.typography.labelSmall,
                    color = if (i == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Alternative text for the selected object (what a screen reader says for it), applied or removed. */
@Composable
internal fun AltTextEditor(d: DeckDoc, current: Int, sel: SObject, edit: (Boolean, (DeckDoc) -> Unit) -> Unit) {
    val existing = remember(d, d.version, current, sel.id) { runCatching { d.altTextOf(current, sel.id) }.getOrNull() }
    var text by remember(existing) { mutableStateOf(existing ?: "") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = false,
            label = { Text(stringResource(R.string.alt_text)) },
            leadingIcon = { Icon(Icons.Rounded.Accessibility, null) })
        ExTonalButton(enabled = text.trim() != (existing ?: ""),
            onClick = { edit(false) { it.setAltText(current, sel.id, text.trim().ifBlank { null }) } }) { Text(stringResource(R.string.apply)) }
    }
}

/**
 * A picture's own details: crop each side with a slider (fractions of the whole picture), show it whole again, or
 * replace the picture keeping its place, size, crop and alternative text.
 */
@Composable
internal fun PictureDetails(d: DeckDoc, current: Int, sel: SObject, edit: (Boolean, (DeckDoc) -> Unit) -> Unit) {
    if (sel.kind != "picture") return
    val crop = remember(d, d.version, current, sel.id) { runCatching { d.cropOf(current, sel.id) }.getOrNull() } ?: SCrop()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val replace = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val img = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(u)!!.use { ImageBlock.from(it.readBytes(), maxSide = 2000) } }.getOrNull()
            }
            if (img != null) edit(false) { it.replacePicture(current, sel.id, img) }
            else android.widget.Toast.makeText(ctx, R.string.cant_add_picture, android.widget.Toast.LENGTH_LONG).show()   // it failed with no word
        }
    }
    Text(stringResource(R.string.crop), style = MaterialTheme.typography.labelMedium)
    @Composable fun side(label: String, v: Float, changed: (Float) -> SCrop) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
            ExSlider(v.coerceIn(0f, 0.9f), { nv -> edit(true) { dd -> dd.setCrop(current, sel.id, changed(nv)) } },
                Modifier.weight(1f), 0f..0.9f)
            Text("${(v * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
    }
    side(stringResource(R.string.side_left), crop.left) { crop.copy(left = it) }; side(stringResource(R.string.side_top), crop.top) { crop.copy(top = it) }
    side(stringResource(R.string.side_right), crop.right) { crop.copy(right = it) }; side(stringResource(R.string.side_bottom), crop.bottom) { crop.copy(bottom = it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!crop.isEmpty) ExOutlinedButton(onClick = { edit(false) { it.setCrop(current, sel.id, null) } }) {
            Icon(Icons.Rounded.CropFree, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.show_whole))
        }
        ExOutlinedButton(onClick = { replace.launch(arrayOf("image/*")) }) {
            Icon(Icons.Rounded.SwapHoriz, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.replace_picture))
        }
    }
}

/**
 * Connecting shapes: attach an elbow connector from the selected object to another (it re-routes when either moves),
 * or, when the selected object is a connector, see and detach its ends.
 */
@Composable
internal fun ConnectorEditor(d: DeckDoc, current: Int, sel: SObject, objs: List<SObject>,
                             edit: (Boolean, (DeckDoc) -> Unit) -> Unit, onSelect: (Int?) -> Unit) {
    if (!d.supportsConnectors) return
    val conn = remember(d, d.version, current, sel.id) { runCatching { d.connectorOf(current, sel.id) }.getOrNull() }
    if (conn != null) {
        val from = objs.firstOrNull { it.id == conn.startId }; val to = objs.firstOrNull { it.id == conn.endId }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Timeline, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(listOfNotNull(from?.let { objectName(it) }, to?.let { objectName(it) }).joinToString(" → ").ifBlank { stringResource(R.string.connector) },
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            ExTextButton(onClick = { edit(false) { it.setConnectorEnds(current, sel.id, null, conn.startSide, null, conn.endSide) } }) {
                Text(stringResource(R.string.detach))
            }
        }
        return
    }
    val others = objs.filter { it.id != sel.id && it.kind != "group" }
    if (others.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        ExOutlinedButton(onClick = { open = true }) {
            Icon(Icons.Rounded.Timeline, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.connect_to))
        }
        DropdownMenu(open, { open = false }) {
            others.forEach { o ->
                DropdownMenuItem(text = { Text(objectName(o), maxLines = 1) }, onClick = {
                    open = false
                    var id: Int? = null
                    edit(false) { id = it.connectShapes(current, sel.id, o.id) }
                    onSelect(id)
                })
            }
        }
    }
}

/** Embedding audio or video from a file, drawn with its poster (or a placeholder) in the middle of the slide. */
private const val MaxMediaBytes = 100L * 1024 * 1024

@Composable
internal fun MediaInsertButton(d: DeckDoc, current: Int, edit: (Boolean, (DeckDoc) -> Unit) -> Unit, onSelect: (Int?) -> Unit) {
    if (!d.supportsMedia) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val mime = ctx.contentResolver.getType(u) ?: "video/mp4"
            // The size is checked first: reading a large video whole could stop the app. A refused or failed file is said.
            val bytes = withContext(Dispatchers.IO) {
                val size = runCatching { ctx.queryMeta(u).size }.getOrDefault(-1L)
                if (size > MaxMediaBytes) null
                else runCatching { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() } }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) android.widget.Toast.makeText(ctx, R.string.cant_add_media, android.widget.Toast.LENGTH_LONG).show()
            if (bytes != null && bytes.isNotEmpty()) {
                var id: Int? = null
                val kind = if (mime.startsWith("audio/")) MediaKinds.AUDIO else MediaKinds.VIDEO
                edit(false) { id = it.addMedia(current, bytes, mime, kind) }
                onSelect(id)
            }
        }
    }
    ExOutlinedButton(onClick = { pick.launch(arrayOf("audio/*", "video/*")) }) {
        Icon(Icons.Rounded.Movie, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.audio_video))
    }
}
