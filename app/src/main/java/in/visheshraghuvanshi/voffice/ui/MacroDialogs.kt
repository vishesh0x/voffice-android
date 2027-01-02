package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import documents.core.*
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.core.quietly

/**
 * A dialog that a macro shows. The macro keeps it: here it gets controls, and what the person does goes back to the macro. The
 * controls stand in lines as the core puts them ([macroFlow]), because the places in a file are for a wide window and a mouse.
 */
@Stable
internal class MacroDialogState(val id: UInt, d: MacroDialog) {
    var now by mutableStateOf(d)
        private set
    var pieces by mutableStateOf(macroFlow(d))
        private set
    /** The control that the macro gives the keys to. */
    var focus by mutableStateOf<Int?>(null)

    /** The macro changed something. */
    fun change(c: MacroDialogChange) {
        val l = now.controls.toMutableList()
        for (x in c.controls) { val i = x.at.toInt(); if (i < l.size) l[i] = x.control else l += x.control }
        now = c.dialog.copy(controls = l); pieces = macroFlow(now)
        c.focus?.let { focus = it.toInt() }
    }

    /** A new value from the person. The dialog here knows it too, so that the next change of the macro starts from it. Null: nothing new. */
    fun given(i: Int, g: MacroGiven): MacroDialogEvent? {
        val c = now.controls.getOrNull(i) ?: return null
        val n = when (g) {
            is MacroGiven.Text -> if (g.now == c.value) return null else c.copy(value = g.now)
            is MacroGiven.On -> c.copy(on = g.on)
            is MacroGiven.Picked -> c.copy(picked = g.rows, value = if (c.kind == MacroControlKind.COMBO) g.rows.firstOrNull()?.let { c.items.getOrNull(it.toInt())?.firstOrNull() } ?: c.value else c.value)
            is MacroGiven.Number -> c.copy(now = g.now)
        }
        val l = now.controls.mapIndexed { k, x -> when {
            k == i -> n
            // Of some radio buttons one is on.
            c.kind == MacroControlKind.RADIO && g is MacroGiven.On && g.on == true && x.kind == MacroControlKind.RADIO && x.group == c.group && x.parent == c.parent -> x.copy(on = false)
            else -> x
        } }
        now = now.copy(controls = l)
        if (c.kind == MacroControlKind.TABS) pieces = macroFlow(now)
        return MacroDialogEvent(id, i.toUInt(), MacroAct.CHANGE, g)
    }

    /** What the back key does: the Cancel button of the dialog, or its close button, and the macro decides. */
    fun leave(): MacroDialogEvent {
        val i = pieces.firstNotNullOfOrNull { p -> p.control?.toInt()?.takeIf { now.controls[it].let { c -> c.cancel && c.kind == MacroControlKind.BUTTON && c.enabled } } }
        return MacroDialogEvent(id, i?.toUInt(), if (i == null) MacroAct.CLOSE else MacroAct.CLICK, null)
    }

    /** The words that name control [i] for a screen reader: the text before a field, or its own name. */
    fun nameOf(i: Int): String {
        val c = now.controls[i]
        val at = pieces.indexOfFirst { it.control == i.toUInt() }
        val before = pieces.take(at.coerceAtLeast(0)).lastOrNull { it.control != null }?.control?.let { now.controls[it.toInt()] }
        return before?.takeIf { it.kind == MacroControlKind.LABEL }?.text?.trim()?.trimEnd(':')?.ifBlank { null } ?: c.tip.ifBlank { c.name }
    }
}

@Composable
internal fun MacroDialogWindow(st: MacroDialogState, work: MacroWork, file: String) {
    val d = st.now
    Dialog(onDismissRequest = { work.run.event(st.leave()) }, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        // As wide as in the file, when the screen has the room.
        Surface(Modifier.padding(16.dp).widthIn(max = (d.w * 0.075f).coerceIn(360f, 840f).dp).fillMaxWidth().imePadding(), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(vertical = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (d.title.isNotBlank()) Text(d.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        FromMacro(file)
                    }
                    ExTextButton(onClick = { work.stop() }) { Text(stringResource(R.string.macro_stop)) }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val kids = remember(st.pieces) { st.pieces.indices.groupBy { st.pieces[it].parent?.toInt() } }
                    kids[null].orEmpty().forEach { Under(st, work, kids, it) }
                }
            }
        }
    }
}

/** A piece on a line of its own, as far from the left side as in the file. */
@Composable
private fun Under(st: MacroDialogState, work: MacroWork, kids: Map<Int?, List<Int>>, i: Int) {
    val p = st.pieces[i]; val c = p.control?.let { st.now.controls.getOrNull(it.toInt()) }
    if (p.across) return Across(st, work, kids, i)
    // Words take the room that is free beside them, and a button stands where the file has it.
    val open = c == null || c.kind in WORDS && c.align.toInt() == 0
    Row(Modifier.fillMaxWidth()) {
        if (p.from > 0.12f) Spacer(Modifier.weight(p.from))
        val from = if (p.from > 0.12f) p.from else 0f
        val rest = 1f - from - p.share - (p.from - from)
        Box(Modifier.weight(if (open || rest < 0.12f) 1f - from else p.share)) { Piece(st, work, kids, i) }
        if (!open && rest >= 0.12f) Spacer(Modifier.weight(rest))
    }
}

private val WORDS = setOf(MacroControlKind.LABEL, MacroControlKind.CHECK, MacroControlKind.RADIO)

/** The pieces that stand side by side in the file. */
@Composable
private fun Across(st: MacroDialogState, work: MacroWork, kids: Map<Int?, List<Int>>, i: Int) {
    val l = kids[i].orEmpty()
    // One that is as high as some of the others together has them beside it from the top.
    val high = l.any { st.pieces[it].control == null || st.now.controls[st.pieces[it].control!!.toInt()].kind in HIGH }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = if (high) Alignment.Top else Alignment.CenterVertically) {
        var end = 0f
        for (k in l) {
            val p = st.pieces[k]
            if (p.from - end > 0.12f) Spacer(Modifier.weight(p.from - end))
            Box(Modifier.weight(p.share)) { Piece(st, work, kids, k) }
            end = p.from + p.share
        }
        if (1f - end > 0.12f) Spacer(Modifier.weight(1f - end))
    }
}

private val HIGH = setOf(MacroControlKind.LIST, MacroControlKind.FRAME, MacroControlKind.TABS, MacroControlKind.PICTURE)

@Composable
private fun Inside(st: MacroDialogState, work: MacroWork, kids: Map<Int?, List<Int>>, i: Int, modifier: Modifier = Modifier) {
    val l = kids[i].orEmpty()
    if (l.isNotEmpty()) Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { Under(st, work, kids, it) } }
}

@Composable
private fun Piece(st: MacroDialogState, work: MacroWork, kids: Map<Int?, List<Int>>, i: Int) {
    val p = st.pieces[i]
    if (p.across) return Across(st, work, kids, i)
    val n = p.control?.toInt() ?: return Inside(st, work, kids, i)
    val c = st.now.controls.getOrNull(n) ?: return
    if (c.kind == MacroControlKind.FRAME) {
        OutlinedCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent)) {
            if (c.text.isNotBlank()) Text(c.text, Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Inside(st, work, kids, i, Modifier.padding(12.dp))
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Control(st, work, n, c)
        Inside(st, work, kids, i)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Control(st: MacroDialogState, work: MacroWork, i: Int, c: MacroControl) {
    fun send(a: MacroAct) = work.run.event(MacroDialogEvent(st.id, i.toUInt(), a, null))
    fun give(g: MacroGiven) { st.given(i, g)?.let { work.run.event(it) } }
    val text = c.text.replace("\r\n", "\n").replace('\r', '\n')
    when (c.kind) {
        MacroControlKind.LABEL, MacroControlKind.LINE -> if (text.isBlank()) { if (c.kind == MacroControlKind.LINE) HorizontalDivider() } else {
            val theme = MaterialTheme.colorScheme.onSurface; val behind = MaterialTheme.colorScheme.surfaceContainerHigh
            // Most dialogs have black letters, and those follow the light or dark look of the app.
            val own = c.ink?.takeIf { it and 0xFFFFFF != 0 }?.let { Color(it or (0xFF shl 24)) }?.takeIf { contrast(it, behind) >= 3f }
            Text(text, Modifier.fillMaxWidth().pointerInput(i) { detectTapGestures { send(MacroAct.CLICK) } },
                // The usual letters of a dialog have 8 or 9 points; larger ones are a title.
                style = when { c.size > 15f -> MaterialTheme.typography.headlineSmall; c.size > 10f -> MaterialTheme.typography.titleMedium; else -> MaterialTheme.typography.bodyMedium },
                fontWeight = if (c.bold) FontWeight.Bold else null, fontStyle = if (c.italic) FontStyle.Italic else null, color = own ?: theme,
                textAlign = when (c.align.toInt()) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start })
        }
        MacroControlKind.BUTTON -> {
            val m = Modifier.fillMaxWidth()
            val words: @Composable RowScope.() -> Unit = { Text(text.ifBlank { c.name }, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            if (c.default) ExButton(onClick = { send(MacroAct.CLICK) }, m, enabled = c.enabled, content = words)
            else ExTonalButton(onClick = { send(MacroAct.CLICK) }, m, enabled = c.enabled, content = words)
        }
        MacroControlKind.TOGGLE -> FilterChip(c.on == true, { give(MacroGiven.On(c.on != true)) }, { Text(text.ifBlank { c.name }) }, Modifier.heightIn(min = 48.dp), enabled = c.enabled)
        MacroControlKind.CHECK -> {
            val state = when (c.on) { true -> ToggleableState.On; false -> ToggleableState.Off; null -> ToggleableState.Indeterminate }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).triStateToggleable(state, c.enabled && !c.locked, Role.Checkbox) { give(MacroGiven.On(when (c.on) { true -> if (c.three) null else false; false -> true; null -> false })) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { TriStateCheckbox(state, null, enabled = c.enabled); Text(text) }
        }
        MacroControlKind.RADIO -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(c.on == true, c.enabled && !c.locked, Role.RadioButton) { give(MacroGiven.On(true)) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { RadioButton(c.on == true, null, enabled = c.enabled); Text(text) }
        MacroControlKind.TEXT -> Field(st, i, c, ::send) { give(MacroGiven.Text(c.value, it)) }
        MacroControlKind.LIST -> OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent)) {
            val name = st.nameOf(i)
            LazyColumn(Modifier.fillMaxWidth().height((c.h * 0.075f).coerceIn(112f, 280f).dp).semantics { contentDescription = name }) {
                itemsIndexed(c.items) { k, row ->
                    val on = k.toUInt() in c.picked
                    Row(Modifier.fillMaxWidth().semantics { selected(on) }.combinedClickable(enabled = c.enabled, onDoubleClick = { send(MacroAct.DOUBLE) }, role = if (c.many) Role.Checkbox else Role.RadioButton) {
                        give(MacroGiven.Picked(when { !c.many -> listOf(k.toUInt()); on -> c.picked - k.toUInt(); else -> (c.picked + k.toUInt()).sorted() }))
                    }.then(if (on) Modifier.rowInk() else Modifier).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        row.forEach { Text(it, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        MacroControlKind.COMBO -> {
            var open by remember { mutableStateOf(false) }
            val name = st.nameOf(i)
            ExposedDropdownMenuBox(open, { if (c.enabled && !c.locked) open = it }) {
                val shown = if (c.typed) c.value else c.picked.firstOrNull()?.let { c.items.getOrNull(it.toInt())?.joinToString("   ") } ?: c.value
                OutlinedTextField(shown, { if (c.typed) give(MacroGiven.Text(c.value, it)) },
                    Modifier.fillMaxWidth().menuAnchor(if (c.typed) ExposedDropdownMenuAnchorType.PrimaryEditable else ExposedDropdownMenuAnchorType.PrimaryNotEditable).semantics { contentDescription = name }
                        .onFocusChanged(rememberFocus(::send)), enabled = c.enabled, readOnly = !c.typed || c.locked, singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
                ExposedDropdownMenu(open, { open = false }) {
                    // A list of many thousand rows is for a field where the person types.
                    c.items.take(500).forEachIndexed { k, row -> DropdownMenuItem(text = { Text(row.joinToString("   ")) }, onClick = { open = false; give(MacroGiven.Picked(listOf(k.toUInt()))) }) }
                }
            }
        }
        MacroControlKind.TABS -> {
            val titles = st.now.controls.filter { it.kind == MacroControlKind.PAGE && it.parent == i.toUInt() && it.name.isNotEmpty() }.map { it.text } + c.items.mapNotNull { it.firstOrNull() }
            if (titles.isNotEmpty()) PrimaryScrollableTabRow(c.now.coerceIn(0, titles.size - 1), edgePadding = 0.dp, containerColor = Color.Transparent) {
                titles.forEachIndexed { k, t -> Tab(k == c.now, { give(MacroGiven.Number(k)) }, text = { Text(t) }) }
            }
        }
        MacroControlKind.PICTURE -> {
            val pic by produceState<Bitmap?>(null, c.picture) { value = if (c.picture.isEmpty()) null else runCatching { ImageProc.decodeBytes(c.picture, 1600) }.getOrNull() }
            pic?.let { Image(it.asImageBitmap(), c.tip.ifBlank { null }, Modifier.fillMaxWidth().heightIn(max = 240.dp).pointerInput(i) { detectTapGestures { send(MacroAct.CLICK) } }, contentScale = ContentScale.Fit) }
        }
        MacroControlKind.SPIN -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ExIconButton(onClick = { send(MacroAct.DOWN) }, enabled = c.enabled) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.macro_less)) }
            ExIconButton(onClick = { send(MacroAct.UP) }, enabled = c.enabled) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.macro_more)) }
        }
        MacroControlKind.SCROLL -> {
            val low = minOf(c.min, c.max).toFloat(); val top = maxOf(c.min, c.max).toFloat(); val name = st.nameOf(i)
            ExSlider(c.now.toFloat().coerceIn(low, top), { v -> Math.round(v).let { if (it != c.now) give(MacroGiven.Number(it)) } }, Modifier.fillMaxWidth().semantics { contentDescription = name }, enabled = c.enabled, valueRange = low..maxOf(top, low + 1f))
        }
        MacroControlKind.PROGRESS -> LinearProgressIndicator(progress = { ((c.now.toLong() - c.min).toFloat() / (c.max.toLong() - c.min).coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        MacroControlKind.FRAME, MacroControlKind.PAGE -> {}
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.selected(on: Boolean) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }

@Composable
private fun Modifier.rowInk() = this.then(Modifier.background(MaterialTheme.colorScheme.secondaryContainer))

/** Tells the macro that a field got the keys, and that it lost them. */
@Composable
private fun rememberFocus(send: (MacroAct) -> Unit): (androidx.compose.ui.focus.FocusState) -> Unit {
    var had by remember { mutableStateOf(false) }
    return { f -> if (f.isFocused != had) { had = f.isFocused; send(if (had) MacroAct.ENTER else MacroAct.LEAVE) } }
}

@Composable
private fun Field(st: MacroDialogState, i: Int, c: MacroControl, send: (MacroAct) -> Unit, write: (String) -> Unit) {
    val name = st.nameOf(i); val keys = remember { FocusRequester() }
    LaunchedEffect(st.focus) { if (st.focus == i) { quietly { keys.requestFocus() }; st.focus = null } }
    if (c.password) {
        // The hidden field has a state of its own: it gives what the person types to the macro, and takes what the macro puts in.
        val state = remember { androidx.compose.foundation.text.input.TextFieldState(c.value) }; val give by rememberUpdatedState(write); val now by rememberUpdatedState(c)
        LaunchedEffect(c.value) { if (state.text.toString() != c.value) state.edit { replace(0, length, c.value) } }
        LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { if (it != now.value) give(it) } }
        OutlinedSecureTextField(state, Modifier.fillMaxWidth().focusRequester(keys).onFocusChanged(rememberFocus(send)).semantics { contentDescription = name }, enabled = c.enabled && !c.locked,
            textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
            inputTransformation = if (c.limit > 0u) androidx.compose.foundation.text.input.InputTransformation { if (length > c.limit.toInt()) replace(c.limit.toInt(), length, "") } else null)
        return
    }
    OutlinedTextField(c.value.replace("\r\n", "\n"), { t -> write(if (c.limit > 0u) t.take(c.limit.toInt()) else t) },
        Modifier.fillMaxWidth().focusRequester(keys).onFocusChanged(rememberFocus(send)).semantics { contentDescription = name },
        enabled = c.enabled, readOnly = c.locked, singleLine = !c.lines, minLines = if (c.lines) 3 else 1, maxLines = if (c.lines) 8 else 1,
        textStyle = LocalTextStyle.current.copy(textAlign = when (c.align.toInt()) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start }))
}
