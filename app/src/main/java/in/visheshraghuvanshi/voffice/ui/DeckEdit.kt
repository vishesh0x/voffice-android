package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewQuilt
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.*
import kotlin.math.roundToInt

/** Slide text colours: black and white first (for light and dark slides), then Word's standard row. */
internal val SlideTextColors = listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt()) + TextColors
/** Slide backgrounds. */
private val SlideBgColors = listOf(0xFFFFFFFF, 0xFFF3F1EC, 0xFFFFF3E7, 0xFFEAF6EC, 0xFFE8F0FE, 0xFF203040, 0xFF161512, 0xFF5B2A86).map { it.toInt() }

/** Layout names, in [SlideLayouts] order. */
@Composable private fun layoutName(l: Int) = stringResource(when (l) {
    SlideLayouts.TITLE -> R.string.layout_title; SlideLayouts.CONTENT -> R.string.layout_content; SlideLayouts.SECTION -> R.string.layout_section
    SlideLayouts.TITLE_ONLY -> R.string.layout_title_only; SlideLayouts.TWO_CONTENT -> R.string.layout_two_content
    SlideLayouts.COMPARISON -> R.string.layout_comparison; SlideLayouts.CONTENT_CAPTION -> R.string.layout_content_caption
    SlideLayouts.PICTURE_CAPTION -> R.string.layout_picture_caption; else -> R.string.layout_blank })
@Composable private fun transitionName(t: Int) = stringResource(when (t) {
    Transitions.FADE -> R.string.tr_fade; Transitions.PUSH -> R.string.tr_push; Transitions.WIPE -> R.string.tr_wipe; Transitions.COVER -> R.string.tr_cover
    Transitions.ZOOM -> R.string.tr_zoom; Transitions.MORPH -> R.string.tr_morph; Transitions.SPLIT -> R.string.tr_split; Transitions.REVEAL -> R.string.tr_reveal
    Transitions.CUT -> R.string.tr_cut; Transitions.DISSOLVE -> R.string.tr_dissolve; Transitions.RANDOM -> R.string.tr_random; else -> R.string.tr_none })

/**
 * Editing an opened presentation in place: new slides from layouts, the slide's text (each line with its own format row), text
 * boxes, pictures and shapes (position, size, colour, order), background, transition and speaker notes, and the slide order.
 * [edit] runs a change (recording an undo step first; [edit]'s first argument is true for typing, which groups keystrokes).
 */
@Composable
fun SlideEditPanel(d: DeckDoc, deck: Deck, current: Int, modifier: Modifier, edit: (Boolean, (DeckDoc) -> Unit) -> Unit, go: (Int) -> Unit,
                   selected: Int? = null, onSelect: (Int?) -> Unit = {}, onBgPicture: (() -> Unit)? = null,
                   // Slide add/duplicate/delete/move; DeckScreen routes these through the core edit layer
                   // while CoreEditFlags.deckHistory is on. Null: the DeckDoc edit, as before.
                   slideCommand: ((DeckSlideCommand, (DeckDoc) -> Unit) -> Unit)? = null, onPicture: () -> Unit) {
    val slideCmd: (DeckSlideCommand, (DeckDoc) -> Unit) -> Unit = slideCommand ?: { _, fallback -> edit(false, fallback) }
    val slide = deck.slides.getOrNull(current) ?: return
    val count = deck.slides.size
    // The canvas overlay edits this slide's text in place and marquee-selects on it (see SlideCanvasBridge).
    SideEffect {
        SlideCanvasBridge.register(current, slide.shapes,
            { l, text -> edit(true) { it.setText(l, text) } },
            { l, f -> edit(false) { it.formatLine(l, f) } })
    }
    val theme = remember(d, d.version) { if (d.supportsStyles) d.theme() else null }
    val swatches = rememberThemeSwatches(theme)
    var themes by remember { mutableStateOf(false) }
    var sizing by remember { mutableStateOf(false) }
    if (themes) ThemeDialog(theme, { themes = false }) { t -> edit(false) { it.applyTheme(t) }; themes = false }
    if (sizing) SlideSizeDialog(deck.wPt, deck.hPt, { sizing = false }) { w, h, fit -> edit(false) { it.setSlideSize(w, h, fit) }; sizing = false }
    val titleT = stringResource(R.string.ph_title); val subT = stringResource(R.string.ph_subtitle); val bodyT = stringResource(R.string.ph_body); val textT = stringResource(R.string.ph_text)
    val headingT = stringResource(R.string.ph_heading); val pictureT = stringResource(R.string.ph_picture)
    // The panel is one long scroll (text, insert, design, transition, animations, notes): a row of chips at the top jumps to each part.
    val panelScroll = rememberScrollState()
    val jumpScope = rememberCoroutineScope()
    val partY = remember { mutableStateMapOf<Int, Int>() }
    fun Modifier.part(k: Int) = onPlaced { partY[k] = it.positionInParent().y.toInt() }
    Column(modifier.verticalScroll(panelScroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.slide_n, current + 1), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            var layouts by remember { mutableStateOf(false) }
            Box {
                ExTonalButton(onClick = { layouts = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.new_slide)) }
                DropdownMenu(layouts, { layouts = false }) {
                    SlideLayouts.ALL.forEach { l ->
                        DropdownMenuItem(text = { Text(layoutName(l)) }, leadingIcon = { LayoutGlyph(l) }, onClick = {
                            layouts = false; slideCmd(DeckSlideCommand.Add(current, l)) { it.addSlide(current, l, listOf(titleT, subT, bodyT, bodyT, headingT, headingT, pictureT)) }; go(current + 1)
                        })
                    }
                }
            }
        }

        // Reorder by long-press dragging a thumbnail along the strip.
        SlideFilmstrip(deck, current, go) { from, to -> slideCmd(DeckSlideCommand.Move(from, to)) { it.move(from, to) } }
        val jumpLabel = stringResource(R.string.jump_to_part)
        Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = jumpLabel }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOfNotNull(0 to R.string.text, (1 to R.string.insert).takeIf { d.supportsObjects }, 2 to R.string.design, 3 to R.string.transition,
                (4 to R.string.animations).takeIf { d.supportsBuilds }, 5 to R.string.speaker_notes).forEach { (k, res) ->
                AssistChip(onClick = { partY[k]?.let { y -> jumpScope.launch { panelScroll.animateScrollTo(y) } } }, label = { Text(stringResource(res)) })
            }
        }

        // Text, line by line
        Spacer(Modifier.part(0))
        val lines = slide.shapes.flatMap { it.lines }.filter { it.ref != null }
        if (lines.isEmpty()) Text(stringResource(R.string.this_slide_has_no_editable), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        var open by remember(current) { mutableStateOf<Int?>(null) }
        lines.forEachIndexed { i, l ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(l.words, { v -> edit(true) { it.setText(l, v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.text_n, i + 1)) },
                    prefix = if (l.numbered) ({ Text(l.prefix, color = MaterialTheme.colorScheme.onSurfaceVariant) }) else if (l.bullet) ({ Text(l.bulletChar + " ", color = MaterialTheme.colorScheme.onSurfaceVariant) }) else null,
                    trailingIcon = { ExIconToggle(open == i, { open = if (it) i else null }) { Icon(Icons.Rounded.TextFormat, stringResource(R.string.format_line)) } })
                if (open == i) LineFormatRow(l) { f -> edit(false) { it.formatLine(l, f) } }
            }
        }

        if (d.supportsObjects) {
            HorizontalDivider(Modifier.part(1))
            Text(stringResource(R.string.pictures_shapes), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExOutlinedButton(onClick = { edit(false) { it.addTextBox(current, textT) } }) { Icon(Icons.Rounded.TextFields, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.text_box)) }
                ExOutlinedButton(onClick = onPicture) { Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.picture)) }
                MediaInsertButton(d, current, edit, onSelect)
                if (d.supportsTables) {
                    var tables by remember { mutableStateOf(false) }
                    Box {
                        ExOutlinedButton(onClick = { tables = true }) { Icon(Icons.Rounded.TableChart, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.insert_table)) }
                        DropdownMenu(tables, { tables = false }) {
                            listOf(2 to 2, 3 to 2, 3 to 3, 4 to 3, 5 to 4, 6 to 5).forEach { (r, c) ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.table_rows_cols, r, c)) }, leadingIcon = { TableGlyph(r, c) }, onClick = {
                                    tables = false; var id: Int? = null; edit(false) { id = it.addTable(current, r, c) }; onSelect(id)
                                })
                            }
                        }
                    }
                }
                if (d.supportsCharts) {
                    var chartDlg by remember { mutableStateOf(false) }
                    ExOutlinedButton(onClick = { chartDlg = true }) { Icon(Icons.Rounded.BarChart, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add_chart)) }
                    if (chartDlg) ChartInsertDialog({ chartDlg = false }) { kind, cats, series, title ->
                        chartDlg = false; var id: Int? = null; edit(false) { id = it.addChart(current, kind, cats, series, title) }; onSelect(id)
                    }
                }
                var shapes by remember { mutableStateOf(false) }
                Box {
                    ExOutlinedButton(onClick = { shapes = true }) { Icon(Icons.Rounded.Category, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.insert_shape)) }
                    DropdownMenu(shapes, { shapes = false }) {
                        // Every preset of the shared shape engine, in groups; each is shown as its own small drawing.
                        SlideShapes.menu.forEach { (group, kinds) ->
                            Text(shapeGroupName(group), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            FlowRow(Modifier.widthIn(max = 336.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                kinds.forEach { k ->
                                    val label = presetName(k)
                                    Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = label) {
                                        shapes = false
                                        var id: Int? = null
                                        edit(false) { dd -> id = if (SlideShapes.isLine(k)) dd.addLine(current, k, ObjColors[5], 0, if (k == "line") 0 else 1) else { dd.addShape(current, k, ObjColors[0]); null } }
                                        onSelect(id ?: d.objects(current).lastOrNull()?.id)
                                    }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) { ShapeGlyph(k) }
                                }
                            }
                        }
                    }
                }
            }
            val objs = remember(d, d.version, current) { d.objects(current) }
            var several by remember(current) { mutableStateOf(false) }
            // A marquee on the canvas picks several too: the same selection the chips below show.
            val picked = SlideCanvasBridge.multi.toList()
            fun setPicked(ids: List<Int>) { SlideCanvasBridge.multi = ids.toSet() }
            // On while the chip is on, or while a marquee selection stands (clearing it on the canvas leaves the mode).
            val severalOn = several || picked.size >= 2
            if (objs.isNotEmpty()) {
                // Every shape on the slide, so a small or covered one can be picked too; "Select several" picks more than one.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (objs.size > 1) FilterChip(severalOn, {
                        if (severalOn) { several = false; setPicked(emptyList()) } else { several = true; setPicked(listOfNotNull(selected)) }
                    },
                        label = { Text(stringResource(R.string.select_several)) }, leadingIcon = { Icon(Icons.Rounded.DoneAll, null, Modifier.size(18.dp)) })
                    objs.forEach { o ->
                        if (severalOn) FilterChip(o.id in picked, { setPicked(if (o.id in picked) picked - o.id else picked + o.id) }, label = { Text(objectName(o), maxLines = 1) })
                        else FilterChip(selected == o.id, { onSelect(if (selected == o.id) null else o.id) }, label = { Text(objectName(o), maxLines = 1) })
                    }
                }
                if (severalOn) {
                    val sel = objs.filter { it.id in picked }
                    if (sel.size >= 2) ArrangeSeveral(d, sel,
                        place = { rects -> edit(false) { dd -> sel.zip(rects).forEach { (o, r) -> dd.updateObject(current, o.id, r.x, r.y, r.w, r.h, null) } } },
                        order = { how -> edit(false) { it.orderObjects(current, sel.map { o -> o.id }, how) } },
                        group = { var id: Int? = null; edit(false) { id = it.groupObjects(current, sel.map { o -> o.id }) }; several = false; setPicked(emptyList()); onSelect(id) })
                    if (sel.size >= 2) ExOutlinedButton(onClick = {
                        edit(false) { dd -> sel.forEach { dd.removeObject(current, it.id) } }
                        several = false; setPicked(emptyList()); onSelect(null)
                    }) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.delete)) }
                    else Text(stringResource(R.string.tap_shape_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    return@Column
                }
                val sel = objs.firstOrNull { it.id == selected }
                if (sel == null) Text(stringResource(R.string.tap_shape_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                ShapeEditor(d, sel,
                    move = { x, y, w, h -> edit(true) { it.updateObject(current, sel.id, x, y, w, h, null) } },
                    fill = { c -> edit(false) { it.setFill(current, sel.id, c) } },
                    outline = { c -> edit(false) { it.setOutline(current, sel.id, c) } },
                    rotate = { r -> edit(true) { it.setRotation(current, sel.id, r) } },
                    duplicate = { var id: Int? = null; edit(false) { id = it.duplicateObject(current, sel.id) }; onSelect(id) },
                    table = if (sel.kind == "table" && d.supportsTables) ({ cells: List<List<String>>, typing: Boolean -> edit(typing) { it.setTable(current, sel.id, cells) } }) else null,
                    cells = if (sel.kind == "table") d.tableCells(current, sel.id) else null,
                    fixedSize = sel.kind == "table" && d.tableHasMergedCells(current, sel.id),
                    delete = { edit(false) { it.removeObject(current, sel.id) }; onSelect(null) },
                    order = { fwd -> edit(false) { it.reorderObject(current, sel.id, fwd) } },
                    orderAll = { how -> edit(false) { it.orderObjects(current, listOf(sel.id), how) } },
                    flip = if (d.supportsFlip && sel.kind !in setOf("table", "chart", "group")) ({ h: Boolean -> edit(false) { it.flipObject(current, sel.id, h) } }) else null,
                    ends = if (sel.kind == "line" || SlideShapes.isLine(sel.kind)) ({ h: Int, t: Int -> edit(false) { it.setLineEnds(current, sel.id, h, t) } }) else null,
                    ungroup = if (sel.kind == "group" && d.supportsGroups) ({ edit(false) { it.ungroupObject(current, sel.id) }; onSelect(null) }) else null,
                    look = if (d.supportsStyles && sel.kind !in setOf("table", "chart", "group")) ({ fills: Boolean, lines: Boolean ->
                        val style = remember(d, d.version, current, sel.id) { d.shapeStyle(current, sel.id) }
                        ShapeLookEditor(style, swatches, fills, lines) { st, typing -> edit(typing) { it.setShapeStyle(current, sel.id, st) } }
                    }) else null)
                if (d.supportsLinks) LinkEditor(sel.link) { url -> edit(false) { it.setLink(current, sel.id, url) } }
                PictureDetails(d, current, sel, edit)
                AltTextEditor(d, current, sel, edit)
                ConnectorEditor(d, current, sel, objs, edit, onSelect)
                }
            }
        }

        // Background and transition
        HorizontalDivider(Modifier.part(2))
        Text(stringResource(R.string.background), style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(slide.bg == null, { edit(false) { it.setBackground(current, null) } }, label = { Text(stringResource(R.string.default_bg)) })
            (swatches.take(10) + SlideBgColors).distinct().forEach { c -> Swatch(c, slide.bg == c, stringResource(R.string.background)) { edit(false) { it.setBackground(current, c) } } }
        }
        if (d.supportsStyles) BackgroundLookRow(theme, { f -> edit(false) { it.setBackgroundFill(current, f) } }, onBgPicture)
        if (count > 1) ExTextButton(onClick = { edit(false) { dd -> if (dd.supportsStyles) dd.applyBackgroundToAll(current) else deck.slides.indices.forEach { dd.setBackground(it, slide.bg) } } }) {
            Icon(Icons.Rounded.DoneAll, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.apply_to_all_slides))
        }
        if (d.supportsStyles) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExTonalButton(onClick = { themes = true }) { Icon(Icons.Rounded.Palette, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.themes)) }
            ExTonalButton(onClick = { sizing = true }) { Icon(Icons.Rounded.AspectRatio, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.slide_size)) }
        }
        if (d.supportsLayoutChange) {
            var layouts by remember { mutableStateOf(false) }
            Box {
                ExTonalButton(onClick = { layouts = true }) { Icon(Icons.AutoMirrored.Rounded.ViewQuilt, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.change_layout)) }
                DropdownMenu(layouts, { layouts = false }) {
                    SlideLayouts.ALL.forEach { l ->
                        DropdownMenuItem(text = { Text(layoutName(l)) }, leadingIcon = { LayoutGlyph(l) }, onClick = {
                            layouts = false; edit(false) { it.changeLayout(current, l) }
                        })
                    }
                }
            }
        }
        Spacer(Modifier.part(3))
        TransitionPicker(slide, count > 1, set = { t -> edit(false) { it.setTransitionFx(current, t) } },
            all = { t -> edit(false) { dd -> deck.slides.indices.forEach { dd.setTransitionFx(it, t) } } })
        FxPreview(deck, current)
        if (d.supportsObjects) {
            // Slide show setup: skip this slide when presenting; a number on every slide.
            SwitchRow(Icons.Rounded.VisibilityOff, stringResource(R.string.hide_slide), slide.hidden) { on -> edit(false) { it.setHidden(current, on) } }
            SwitchRow(Icons.Rounded.Numbers, stringResource(R.string.slide_numbers), d.hasSlideNumbers) { on -> edit(false) { it.setSlideNumbers(on) } }
        }
        if (d.supportsBuilds) Spacer(Modifier.part(4))
        if (d.supportsBuilds) BuildList(slide) { anims -> edit(false) { it.setAnims(current, anims) } }

        // Speaker notes (kept as typed; the file gets them on every change)
        var notes by remember(d, current) { mutableStateOf(slide.notes) }
        OutlinedTextField(notes, { v -> notes = v; edit(true) { it.setNotes(current, v) } }, Modifier.fillMaxWidth().part(5), label = { Text(stringResource(R.string.speaker_notes)) }, minLines = 2)

        HorizontalDivider()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExOutlinedButton(onClick = { slideCmd(DeckSlideCommand.Duplicate(current)) { it.duplicate(current) }; go(current + 1) }) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.duplicate)) }
            ExOutlinedButton(enabled = current > 0, onClick = { slideCmd(DeckSlideCommand.Move(current, current - 1)) { it.move(current, current - 1) }; go(current - 1) }) { Icon(Icons.Rounded.ArrowUpward, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.move_earlier)) }
            ExOutlinedButton(enabled = current < count - 1, onClick = { slideCmd(DeckSlideCommand.Move(current, current + 1)) { it.move(current, current + 1) }; go(current + 1) }) { Icon(Icons.Rounded.ArrowDownward, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.move_later)) }
            ExOutlinedButton(enabled = count > 1, onClick = { slideCmd(DeckSlideCommand.Delete(current)) { it.delete(current) }; go((current).coerceAtMost(count - 2).coerceAtLeast(0)) }) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.delete)) }
        }
    }
}

@Composable
private fun SwitchRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = set),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.weight(1f))
        BoxSwitch(on, null)
    }
}

/** Lengths offered for transitions and effects, in ms. */
private val FxLengths = listOf(500, 1000, 1500, 2000, 3000)
/** Waits offered before the next slide comes by itself, in seconds. */
private val AdvanceSteps = listOf(1, 2, 3, 5, 8, 10, 15, 20, 30, 45, 60, 90, 120)

@Composable internal fun seconds(ms: Int) = stringResource(R.string.seconds_x, fmtSpacing(ms / 1000f))

/**
 * The transition into the slide: its kind, the way it moves (for the kinds that move), how long it takes, and whether the slide
 * moves on by itself after a time. "Apply to all slides" gives every slide the same.
 */
@Composable
private fun TransitionPicker(slide: SlideM, many: Boolean, set: (documents.core.SlideTransition) -> Unit, all: (documents.core.SlideTransition) -> Unit) {
    val t = slide.fx ?: SlideFx.transition(slide.transition)
    val kind = t.kind.toInt(); val dir = t.direction.toInt(); val ms = t.durationMs.toInt(); val adv = t.advanceAfterMs?.toInt()
    fun put(k: Int = kind, d: Int = dir, len: Int = ms, after: Int? = adv) = set(SlideFx.transition(k, len, d, after))
    Text(stringResource(R.string.transition), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Transitions.KINDS.forEach { k -> FilterChip(kind == k, { put(k = k, d = if (k == Transitions.REVEAL && dir > SlideFx.RIGHT) SlideFx.LEFT else dir, len = 0) }, label = { Text(transitionName(k)) }) }
    }
    if (remember(kind) { runCatching { documents.core.slideTransitionHasDirection(kind.toUInt()) }.getOrDefault(false) }) {
        val dirs = if (kind == Transitions.REVEAL) listOf(SlideFx.LEFT, SlideFx.RIGHT) else listOf(SlideFx.LEFT, SlideFx.RIGHT, SlideFx.UP, SlideFx.DOWN)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dirs.forEach { d ->
                val label = stringResource(if (kind == Transitions.SPLIT) when (d) { SlideFx.LEFT -> R.string.split_vert_in; SlideFx.RIGHT -> R.string.split_vert_out; SlideFx.UP -> R.string.split_horz_in; else -> R.string.split_horz_out }
                    else when (d) { SlideFx.LEFT -> R.string.dir_left; SlideFx.RIGHT -> R.string.dir_right; SlideFx.UP -> R.string.dir_up; else -> R.string.dir_down })
                val icon = when (d) { SlideFx.LEFT -> Icons.AutoMirrored.Rounded.ArrowBack; SlideFx.RIGHT -> Icons.AutoMirrored.Rounded.ArrowForward; SlideFx.UP -> Icons.Rounded.ArrowUpward; else -> Icons.Rounded.ArrowDownward }
                FilterChip(dir == d, { put(d = d) }, label = { Text(label) }, leadingIcon = if (kind == Transitions.SPLIT) null else ({ Icon(icon, null, Modifier.size(18.dp)) }))
            }
        }
    }
    if (kind != Transitions.NONE && kind != Transitions.CUT) {
        val def = remember(kind) { runCatching { documents.core.slideTransitionDefaultMs(kind.toUInt()).toInt() }.getOrDefault(1000) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Timelapse, stringResource(R.string.tr_duration), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            FilterChip(ms == 0, { put(len = 0) }, label = { Text(stringResource(R.string.default_length) + " · " + seconds(def)) })
            FxLengths.forEach { l -> FilterChip(ms == l, { put(len = l) }, label = { Text(seconds(l)) }) }
        }
    }
    // Moving on by itself: a switch, and the wait in steps when it is on.
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.tr_auto_advance), Modifier.weight(1f))
        if (adv != null) {
            val secs = (adv + 500) / 1000
            val at = AdvanceSteps.indexOfFirst { it >= secs }.let { if (it < 0) AdvanceSteps.lastIndex else it }
            ExIconButton(enabled = at > 0 || secs > AdvanceSteps.first(), onClick = { put(after = AdvanceSteps[(if (AdvanceSteps[at] > secs) at else at - 1).coerceAtLeast(0)] * 1000) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.wait_less)) }
            Text(seconds(adv), style = MaterialTheme.typography.titleSmall)
            ExIconButton(enabled = secs < AdvanceSteps.last(), onClick = { put(after = AdvanceSteps[(if (AdvanceSteps[at] > secs) at else at + 1).coerceAtMost(AdvanceSteps.lastIndex)] * 1000) }) { Icon(Icons.Rounded.Add, stringResource(R.string.wait_more)) }
        }
        val advLabel = stringResource(R.string.tr_auto_advance)
        BoxSwitch(adv != null, { on -> put(after = if (on) 5000 else null) }, modifier = Modifier.semantics { contentDescription = advLabel })
    }
    if (many) ExTextButton(onClick = { all(t) }) {
        Icon(Icons.Rounded.DoneAll, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.apply_to_all_slides))
    }
}

private val EntranceNames = listOf(R.string.tr_fade, R.string.fx_appear, R.string.fx_fly_in, R.string.fx_zoom, R.string.fx_wipe, R.string.fx_float_in,
    R.string.tr_split, R.string.fx_wheel, R.string.fx_grow_turn, R.string.fx_bounce)
private val EmphasisNames = listOf(R.string.fx_pulse, R.string.fx_grow_shrink, R.string.fx_spin, R.string.fx_transparency, R.string.fx_color_pulse,
    R.string.fx_teeter, R.string.fx_bold_flash)
private val ExitNames = listOf(R.string.tr_fade, R.string.fx_disappear, R.string.fx_fly_out, R.string.fx_zoom, R.string.fx_wipe, R.string.fx_float_out,
    R.string.tr_split, R.string.fx_shrink_turn)
private fun effectNames(cls: Int) = when (cls) { SlideFx.EMPHASIS -> EmphasisNames; SlideFx.EXIT -> ExitNames; else -> EntranceNames }
/** Motion paths are class 3 in the Rust core (SlideFx names only the first three); their presets carry their geometry. */
private const val MOTION_CLASS = 3
private val MotionNames = listOf(R.string.motion_right, R.string.motion_down, R.string.motion_arc, R.string.motion_loop, R.string.motion_diagonal)
@Composable private fun effectLabel(cls: Int, effect: Int): String =
    if (cls == MOTION_CLASS) stringResource(MotionNames.getOrElse(effect) { MotionNames[0] })
    else stringResource(effectNames(cls).getOrElse(effect) { effectNames(cls)[0] })
@Composable private fun classLabel(cls: Int): String =
    if (cls == MOTION_CLASS) stringResource(R.string.motion_path) else stringResource(className(cls))
private fun className(cls: Int) = when (cls) { SlideFx.EMPHASIS -> R.string.anim_emphasis; SlideFx.EXIT -> R.string.anim_exit; else -> R.string.anim_entrance }
private fun triggerName(t: Int) = when (t) { SlideFx.WITH_PREVIOUS -> R.string.trig_with; SlideFx.AFTER_PREVIOUS -> R.string.trig_after; else -> R.string.trig_click }

/**
 * The slide's animations, in the order they play: entrance, emphasis and exit effects on its own shapes (master and layout artwork
 * belongs to every slide and is not offered). Each has a trigger (on click, with or after the one before), a length and a delay, and
 * can be moved earlier or later or removed. The number is the click it plays on.
 */
@Composable
private fun BuildList(slide: SlideM, set: (List<documents.core.SlideAnim>) -> Unit) {
    val groups = slide.shapes.filter { it.key != null }.groupBy { it.key!! }
    if (groups.isEmpty()) return
    val picture = stringResource(R.string.picture); val table = stringResource(R.string.anim_table); val chart = stringResource(R.string.anim_chart); val shape = stringResource(R.string.anim_shape)
    val labels = groups.mapValues { (_, g) -> g.firstNotNullOfOrNull { sh -> sh.lines.firstOrNull { it.text.isNotBlank() }?.text }
        ?: when { g.any { it.image != null } -> picture; g.any { it.table != null } -> table; g.any { it.chart != null } -> chart; else -> shape } }
    val anims = remember(slide) { SlideFx.animsOf(slide) }
    fun change(i: Int, f: (documents.core.SlideAnim) -> documents.core.SlideAnim) = set(anims.mapIndexed { j, a -> if (j == i) f(a.copy()) else a })
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.animations), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        var add by remember { mutableStateOf(false) }
        Box {
            ExTonalButton(onClick = { add = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.add_effect)) }
            DropdownMenu(add, { add = false }) {
                labels.forEach { (k, l) -> DropdownMenuItem(text = { Text(l, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }, onClick = {
                    add = false; set(anims + SlideFx.anim(k, SlideFx.ENTRANCE, Effects.FADE))
                }) }
            }
        }
    }
    Text(stringResource(R.string.animations_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (anims.isEmpty()) Text(stringResource(R.string.no_animations), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    var click = 0
    anims.forEachIndexed { i, a ->
        val trigger = a.trigger.toInt(); val cls = a.`class`.toInt(); val effect = a.effect.toInt()
        if (trigger == SlideFx.ON_CLICK) click++
        val label = labels[a.key.toInt()] ?: shape
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val own = trigger == SlideFx.ON_CLICK
                    Box(Modifier.size(28.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.dot).background(if (own) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        Text("$click", style = MaterialTheme.typography.labelLarge, color = if (own) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(label, Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    ExIconButton(enabled = i > 0, onClick = { set(anims.toMutableList().also { it.add(i - 1, it.removeAt(i)) }) }) { Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.move_earlier)) }
                    ExIconButton(enabled = i < anims.lastIndex, onClick = { set(anims.toMutableList().also { it.add(i + 1, it.removeAt(i)) }) }) { Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.move_later)) }
                    ExIconButton(onClick = { set(anims.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove_effect)) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Effect: class and effect in one menu.
                    var fx by remember { mutableStateOf(false) }
                    Box {
                        AssistChip({ fx = true }, label = { Text(classLabel(cls) + " · " + effectLabel(cls, effect)) },
                            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                        DropdownMenu(fx, { fx = false }) {
                            for (c in listOf(SlideFx.ENTRANCE, SlideFx.EMPHASIS, SlideFx.EXIT, MOTION_CLASS)) {
                                Text(classLabel(c), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                val count = if (c == MOTION_CLASS) MotionNames.size else effectNames(c).size
                                for (e in 0 until count) {
                                    DropdownMenuItem(text = { Text(effectLabel(c, e)) }, onClick = { fx = false; change(i) { it.`class` = c.toUByte(); it.effect = e.toUShort(); it.durationMs = 0u; it } },
                                        trailingIcon = if (c == cls && e == effect) ({ Icon(Icons.Rounded.Check, null) }) else null)
                                }
                            }
                        }
                    }
                    var trig by remember { mutableStateOf(false) }
                    Box {
                        AssistChip({ trig = true }, label = { Text(stringResource(triggerName(trigger))) }, trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                        DropdownMenu(trig, { trig = false }) {
                            listOf(SlideFx.ON_CLICK, SlideFx.WITH_PREVIOUS, SlideFx.AFTER_PREVIOUS).forEach { t -> DropdownMenuItem(text = { Text(stringResource(triggerName(t))) },
                                onClick = { trig = false; change(i) { it.trigger = t.toUByte(); it } }, trailingIcon = if (t == trigger) ({ Icon(Icons.Rounded.Check, null) }) else null) }
                        }
                    }
                    val len = a.durationMs.toInt()
                    val def = remember(cls, effect) { runCatching { documents.core.slideEffectDefaultMs(cls.toUByte(), effect.toUShort()).toInt() }.getOrDefault(500) }
                    if (def > 0) TimeChip(Icons.Rounded.Timelapse, stringResource(R.string.tr_duration), len, def, FxLengths) { v -> change(i) { it.durationMs = v.toUInt(); it } }
                    TimeChip(Icons.Rounded.HourglassEmpty, stringResource(R.string.anim_delay), a.delayMs.toInt(), null, listOf(0, 250, 500, 1000, 2000, 3000)) { v -> change(i) { it.delayMs = v.toUInt(); it } }
                }
            }
        }
    }
}


/** The selected object's hyperlink: a web address a click on it opens, applied or removed. */
@Composable
private fun LinkEditor(link: String?, set: (String?) -> Unit) {
    var text by remember(link) { mutableStateOf(link ?: "") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true,
            label = { Text(stringResource(R.string.link_address)) },
            leadingIcon = { Icon(Icons.Rounded.Link, stringResource(R.string.link)) })
        ExTonalButton(enabled = text.trim() != (link ?: ""), onClick = { set(text.trim().ifBlank { null }) }) { Text(stringResource(R.string.apply)) }
    }
    if (link != null) ExTextButton(onClick = { text = ""; set(null) }) {
        Icon(Icons.Rounded.LinkOff, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.remove_link))
    }
}

/**
 * Inserting a chart: its kind, title, the categories as one comma-separated line, and one series per line
 * ("Name: 1, 2, 3"; a line without a name is numbered). Values line up with the categories.
 */
@Composable
private fun ChartInsertDialog(onDismiss: () -> Unit, onInsert: (Int, List<String>, List<Pair<String, List<Double>>>, String) -> Unit) {
    var kind by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var cats by remember { mutableStateOf("Q1, Q2, Q3") }
    var series by remember { mutableStateOf("Sales: 4, 7, 9") }
    val seriesWord = stringResource(R.string.series_n).replace("%1\$d", "%d")
    val categories = cats.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val parsed = series.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { i, line ->
        val name = line.substringBefore(':', "").trim()
        val values = line.substringAfter(':', line).split(',').mapNotNull { it.trim().toDoubleOrNull() }
        (name.ifBlank { seriesWord.format(i + 1) }) to values
    }.filter { it.second.isNotEmpty() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.add_chart)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.string.column_chart, R.string.bar_chart, R.string.line_chart, R.string.pie_chart).forEachIndexed { k, label ->
                        FilterChip(kind == k, { kind = k }, label = { Text(stringResource(label)) })
                    }
                }
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.title)) })
                OutlinedTextField(cats, { cats = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.chart_categories_hint)) })
                // What the text reads as, and the lines it leaves out (it said nothing, so a typo dropped a series in silence).
                val lines = series.lines().count { it.isNotBlank() }
                OutlinedTextField(series, { series = it }, Modifier.fillMaxWidth(), minLines = 3,
                    label = { Text(stringResource(R.string.chart_series_hint)) },
                    supportingText = { Text(stringResource(R.string.chart_parsed, parsed.size, categories.size) +
                        if (lines > parsed.size) " · " + stringResource(R.string.chart_lines_dropped, lines - parsed.size) else "") },
                    isError = lines > parsed.size)
            }
        },
        confirmButton = {
            ExTextButton(enabled = categories.isNotEmpty() && parsed.isNotEmpty(),
                onClick = { onInsert(kind, categories, parsed, title.trim()) }) { Text(stringResource(R.string.insert)) }
        },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
