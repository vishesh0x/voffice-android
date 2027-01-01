package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.semantics.selected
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
 * The sheet editor's format bar: bold, italic, underline, text and fill colour, alignment, number format, format
 * painter, borders, wrap and shrink, rotation, vertical alignment and cell lock. It applies to the selected range,
 * else to the selected cell, its column or its row (the scope chip).
 */
@Composable
internal fun SheetFormatBar(st: SheetState, s: Sheet, modifier: Modifier) {
    val selR = st.selR; val selC = st.selC; val ancR = st.ancR
    val r1 = st.r1; val r2 = st.r2; val c1 = st.c1; val c2 = st.c2
    var fmtScope by st::fmtScope
    var borderStyle by st::borderStyle
    var inkMenu by st::inkMenu
    var numMenu by st::numMenu
    var fillMenu by st::fillMenu
    var painter by st::painter
    var borderMenu by st::borderMenu
    var rotateMenu by st::rotateMenu
    var valignMenu by st::valignMenu
    var customFmtText by st::customFmtText
    var dirty by st::dirty
    fun push() = st.push()
    fun blocked(): Boolean = st.blocked()
    val cf = s.fmtOf(selR, selC)
    val fmtTargets = when {
        ancR >= 0 -> (r1..r2).flatMap { r -> (c1..c2).map { r to it } }   // a selected range wins over the scope chip
        fmtScope == 0 -> listOf(selR to selC)
        fmtScope == 1 -> (0 until maxOf(s.rows, selR + 1)).map { it to selC }
        else -> (0 until maxOf(s.cols, selC + 1)).map { selR to it }
    }
    fun applyFmt(allowProtected: Boolean = false, change: (CellFmt) -> CellFmt) {
        if (!allowProtected && blocked()) return
        push()
        fmtTargets.forEach { (r, c) -> s.setFmt(r, c, change(s.fmtOf(r, c))) }
        dirty = true
    }
    /** Borders on the selection: 0 none, 1 all sides of every cell, 2 only the selection's outer edge. */
    fun applyBorders(mode: Int) {
        if (blocked()) return
        push()
        val b = BorderFmt(if (mode == 0) 0 else borderStyle, 0); val none = BorderFmt(0, 0)
        fmtTargets.forEach { (r, c) ->
            val f = s.fmtOf(r, c)
            s.setFmt(r, c, f.copy(
                borderLeft = if (mode == 1 || mode == 2 && c == c1) b else none,
                borderRight = if (mode == 1 || mode == 2 && c == c2) b else none,
                borderTop = if (mode == 1 || mode == 2 && r == r1) b else none,
                borderBottom = if (mode == 1 || mode == 2 && r == r2) b else none))
        }
        dirty = true
    }
    val scroll = rememberScrollState()
    // The row fades at an edge with more tools that way (on a tablet "Vertical align" looked cut off).
    Row(modifier.scrollFade(scroll).horizontalScroll(scroll).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        // What the format applies to: a menu with the three choices (a tap used to cycle them with no sign that there were three).
        Box {
            var scopeMenu by remember { mutableStateOf(false) }
            val scopes = listOf(stringResource(R.string.cell), stringResource(R.string.column), stringResource(R.string.row))
            FilterChip(selected = fmtScope != 0, onClick = { scopeMenu = true }, label = { Text(scopes[fmtScope]) },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(scopeMenu, { scopeMenu = false }) {
                scopes.forEachIndexed { k, nm -> DropdownMenuItem(text = { Text(nm) }, onClick = { scopeMenu = false; fmtScope = k },
                    trailingIcon = { if (k == fmtScope) Icon(Icons.Rounded.Check, null) }) }
            }
        }
        ExIconToggle(checked = cf.bold, onCheckedChange = { applyFmt { c -> c.copy(bold = !cf.bold) } }) { Icon(Icons.Rounded.FormatBold, stringResource(R.string.bold)) }
        ExIconToggle(checked = cf.italic, onCheckedChange = { applyFmt { c -> c.copy(italic = !cf.italic) } }) { Icon(Icons.Rounded.FormatItalic, stringResource(R.string.italic)) }
        ExIconToggle(checked = cf.underline, onCheckedChange = { applyFmt { c -> c.copy(underline = !cf.underline) } }) { Icon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline)) }
        Box {
            ExIconButton(onClick = { inkMenu = true }) { Icon(Icons.Rounded.FormatColorText, stringResource(R.string.text_color),
                tint = if (cf.color == 0) LocalContentColor.current else if (onDarkPage()) cellLine(cf.color, MaterialTheme.colorScheme.surface, LocalContentColor.current) else Color(cf.color)) }
            DropdownMenu(inkMenu, { inkMenu = false }) {
                FlowRow(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), maxItemsInEachRow = 5) {   // 48dp each, in two lines: one line of nine was wider than a phone
                    (listOf(0) + TextColors).forEach { argb ->
                        val spokenColour = if (argb == 0) stringResource(R.string.auto) else colourName(argb)   // TalkBack read "#C00000"
                        ColourSwatch(argb, spokenColour, cf.color == argb, stringResource(R.string.text_color), { inkMenu = false; applyFmt { c -> c.copy(color = argb) } },
                            modifier = Modifier.testTag(if (argb == 0) "auto" else "#%06X".format(argb and 0xFFFFFF))) {
                            if (argb == 0) Text("A", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        Box {
            ExIconButton(onClick = { fillMenu = true }) { Icon(Icons.Rounded.FormatColorFill, stringResource(R.string.fill_colour)) }
            DropdownMenu(fillMenu, { fillMenu = false }) {
                FlowRow(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), maxItemsInEachRow = 4) {
                    listOf(0, 0xFFFFF3C4, 0xFFCDEFD1, 0xFFCFE3FF, 0xFFFFD6D6, 0xFFE8D5FF, 0xFFE0E0E0).forEach { col ->
                        val argb = col.toInt()
                        // Each colour is said by its name (the swatches had no name for TalkBack), and the cell's own fill is marked.
                        ColourSwatch(argb, if (argb == 0) stringResource(R.string.no_fill) else colourName(argb), cf.fill == argb, stringResource(R.string.fill_colour),
                            { fillMenu = false; applyFmt { c -> c.copy(fill = argb) } }) {
                            if (argb == 0) Icon(Icons.Rounded.Close, null, Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Box {
            AssistChip(onClick = { borderMenu = true }, label = { Text(stringResource(R.string.sheet_borders)) },
                leadingIcon = { Icon(Icons.Rounded.BorderAll, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(borderMenu, { borderMenu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_all)) }, onClick = { borderMenu = false; applyBorders(1) })
                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_outer)) }, onClick = { borderMenu = false; applyBorders(2) })
                DropdownMenuItem(text = { Text(stringResource(R.string.sheet_border_none)) }, onClick = { borderMenu = false; applyBorders(0) })
                HorizontalDivider()
                listOf(1 to R.string.sheet_border_thin, 2 to R.string.sheet_border_medium, 3 to R.string.sheet_border_thick,
                    5 to R.string.sheet_border_dashed, 6 to R.string.sheet_border_dotted, 4 to R.string.sheet_border_double).forEach { (style, res) ->
                    DropdownMenuItem(modifier = Modifier.semantics { selected = borderStyle == style }, text = { Text(stringResource(res)) }, trailingIcon = { if (borderStyle == style) Icon(Icons.Rounded.Check, null) },
                        onClick = { borderStyle = style; borderMenu = false; applyBorders(1) })
                }
            }
        }
        ExIconToggle(checked = cf.align == 1, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 1) 0 else 1) } }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, stringResource(R.string.align_left)) }
        ExIconToggle(checked = cf.align == 2, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 2) 0 else 2) } }) { Icon(Icons.Rounded.FormatAlignCenter, stringResource(R.string.align_centre)) }
        ExIconToggle(checked = cf.align == 3, onCheckedChange = { applyFmt { c -> c.copy(align = if (cf.align == 3) 0 else 3) } }) { Icon(Icons.AutoMirrored.Rounded.FormatAlignRight, stringResource(R.string.align_right)) }
        Box {
            val numNames = listOf(stringResource(R.string.general), stringResource(R.string.number_0_00), stringResource(R.string.percent),
                stringResource(R.string.thousands_1234), stringResource(R.string.thousands_1234_00), stringResource(R.string.date_format),
                stringResource(R.string.sheet_num_rupee), stringResource(R.string.sheet_num_dollar), stringResource(R.string.sheet_num_time),
                stringResource(R.string.sheet_num_datetime), stringResource(R.string.sheet_num_fraction), stringResource(R.string.sheet_num_scientific),
                stringResource(R.string.sheet_num_text), stringResource(R.string.sheet_num_percent2), stringResource(R.string.sheet_num_accounting),
                stringResource(R.string.sheet_num_red_neg), stringResource(R.string.sheet_num_custom))
            AssistChip(onClick = { numMenu = true }, label = { Text(if (cf.num == 16 && cf.numFmt.isNotBlank()) cf.numFmt else numNames.getOrElse(cf.num) { "" }, maxLines = 1) },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(numMenu, { numMenu = false }) {
                numNames.forEachIndexed { k, nm -> DropdownMenuItem(text = { Text(nm) }, onClick = {
                    numMenu = false
                    if (k == 16) customFmtText = cf.numFmt.ifBlank { "₹#,##0.00" } else applyFmt { c -> c.copy(num = k) }
                }) }
            }
        }
        // Format painter: arm it on the selected cell, then tap the cell that should look the same.
        ExIconToggle(checked = painter != null, onCheckedChange = { painter = if (painter != null) null else cf }) {
            Icon(Icons.Rounded.FormatPaint, stringResource(if (painter != null) R.string.paste_formatting else R.string.copy_formatting)) }
        FilterChip(selected = cf.wrap, onClick = { applyFmt { c -> c.copy(wrap = !cf.wrap, shrink = if (!cf.wrap) false else c.shrink) } },
            label = { Text(stringResource(R.string.sheet_wrap_text)) })
        FilterChip(selected = cf.shrink, onClick = { applyFmt { c -> c.copy(shrink = !cf.shrink, wrap = if (!cf.shrink) false else c.wrap) } },
            label = { Text(stringResource(R.string.sheet_shrink_to_fit)) })
        Box {
            AssistChip(onClick = { rotateMenu = true }, label = { Text(stringResource(R.string.sheet_rotation) + if (cf.rotation != 0) " ${cf.rotation}°" else "") },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(rotateMenu, { rotateMenu = false }) {
                listOf(0, 45, -45, 90, -90, 255).forEach { deg ->
                    DropdownMenuItem(text = { Text(if (deg == 0) stringResource(R.string.sheet_rotate_none) else if (deg == 255) stringResource(R.string.sheet_rotate_vertical) else "$deg°") },
                        onClick = { rotateMenu = false; applyFmt { c -> c.copy(rotation = deg) } })
                }
            }
        }
        Box {
            AssistChip(onClick = { valignMenu = true }, label = { Text(stringResource(R.string.sheet_valign)) },
                leadingIcon = { Icon(when (cf.valign) { 1 -> Icons.Rounded.AlignVerticalTop; 3 -> Icons.Rounded.AlignVerticalBottom; else -> Icons.Rounded.AlignVerticalCenter }, null, Modifier.size(18.dp)) },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(valignMenu, { valignMenu = false }) {
                listOf(1 to R.string.sheet_valign_top, 2 to R.string.sheet_valign_middle, 3 to R.string.sheet_valign_bottom).forEach { (k, res) ->
                    DropdownMenuItem(modifier = Modifier.semantics { selected = cf.valign == k }, text = { Text(stringResource(res)) }, trailingIcon = { if (cf.valign == k) Icon(Icons.Rounded.Check, null) },
                        onClick = { valignMenu = false; applyFmt { c -> c.copy(valign = k) } })
                }
            }
        }
        // Unlocking is allowed on a protected sheet too (there is no password; anyone can unprotect).
        FilterChip(selected = cf.unlocked, onClick = { applyFmt(allowProtected = true) { c -> c.copy(unlocked = !cf.unlocked) } },
            leadingIcon = { Icon(if (cf.unlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, null, Modifier.size(18.dp)) },
            label = { Text(stringResource(if (cf.unlocked) R.string.sheet_unlock_cell else R.string.sheet_lock_cell)) })
    }
}
