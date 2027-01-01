package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import documents.core.SlideFill
import documents.core.SlideLine
import documents.core.SlideShapeStyle
import documents.core.SlideStop
import documents.core.SlideTheme
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.SlideFonts
import `in`.visheshraghuvanshi.voffice.office.SlideLook
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls
import kotlin.math.roundToInt

// Shape look, slide backgrounds, themes and slide size in the slide editor. The look itself is read and written in Rust
// (rust/core/src/slides/style.rs, paint.rs); these screens only show it and pass changes to DeckDoc.

private val emptyLook = SlideShapeStyle(null, null, null, false, false)

/** Opacity of a fill: its first colour's alpha, 0..1. */
private fun alphaOf(f: SlideFill?): Float = ((SlideLook.colorOf(f) ?: -1) ushr 24) / 255f
private fun withAlpha(c: Int, a: Float) = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)
private fun SlideFill.alpha(a: Float) = copy(color = withAlpha(color, a), stops = stops.map { it.copy(color = withAlpha(it.color, a)) })
private fun SlideFill.stop(i: Int, c: Int): SlideFill {
    val s = stops.ifEmpty { listOf(SlideStop(0f, color), SlideStop(1f, -1)) }
    val a = s.getOrNull(i)?.color?.let { it ushr 24 } ?: 0xFF
    return copy(stops = s.mapIndexed { k, st -> if (k == i) st.copy(color = (c and 0xFFFFFF) or (a shl 24)) else st })
}

/** The 12 slots of the deck's theme as the colour picker grid (6 rows of 10), or nothing. */
@Composable
internal fun rememberThemeSwatches(theme: SlideTheme?): List<Int> = remember(theme) { theme?.let { runCatching { documents.core.slideThemeSwatches(it) }.getOrNull() }.orEmpty() }

@Composable
private fun LookSwatch(c: Int, on: Boolean, label: String, size: androidx.compose.ui.unit.Dp = 28.dp, onClick: () -> Unit) {
    val shape = LocalControls.current.swatch
    val spoken = colourName(c)   // TalkBack read the hex code
    Box(Modifier.size(size + 8.dp).clip(shape).clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = spoken; selected = on }.testTag("#%06X".format(c and 0xFFFFFF)),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(shape).background(Color(c)).pickRing(on, shape))
    }
}

/** A row of colours: the deck's theme colours first (when it has a theme), then the editor's own. */
@Composable
private fun LookColours(label: String, current: Int?, theme: List<Int>, set: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            (theme.take(10) + ObjColors).distinct().forEach { c -> LookSwatch(c, current != null && (current and 0xFFFFFF) == (c and 0xFFFFFF), label) { set(c) } }
        }
    }
}

/** The theme colour grid (each theme colour with its lighter and darker shades), as PowerPoint's picker shows it. */
@Composable
internal fun ThemeSwatchGrid(swatches: List<Int>, current: Int?, label: String, set: (Int) -> Unit) {
    if (swatches.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(stringResource(R.string.theme_colours), style = MaterialTheme.typography.labelMedium)
        swatches.chunked(10).forEach { row ->
            Row(Modifier.horizontalScroll(rememberScrollState())) { row.forEach { c -> LookSwatch(c, current != null && (current and 0xFFFFFF) == (c and 0xFFFFFF), label, 20.dp) { set(c) } } }
        }
    }
}

/** A short line drawn with dash pattern [dash] (for the dash menu). */
@Composable
private fun DashGlyph(dash: Int, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurface
    val pattern = remember(dash) { runCatching { documents.core.slideDashPattern(dash.toUByte()) }.getOrDefault(emptyList()) }
    Canvas(modifier.size(56.dp, 16.dp)) {
        val w = 3.dp.toPx()
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w,
            pathEffect = if (pattern.isEmpty()) null else PathEffect.dashPathEffect(pattern.map { it * w }.toFloatArray()))
    }
}

@Composable private fun dashName(d: Int) = stringResource(when (d) { 1 -> R.string.dash_dot; 2 -> R.string.dash_dash; 3 -> R.string.dash_long; 4 -> R.string.dash_dash_dot
    5 -> R.string.dash_long_dot; 6 -> R.string.dash_long_dot_dot; else -> R.string.dash_solid })
/** A labelled drop-down of choices. */
@Composable
private fun <T> LookMenu(label: String, value: String, items: List<T>, name: @Composable (T) -> String, glyph: (@Composable (T) -> Unit)? = null, pick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium)
        Box {
            AssistChip({ open = true }, label = { Text(value, maxLines = 1) }, trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
            DropdownMenu(open, { open = false }) {
                items.forEach { it -> DropdownMenuItem(text = { Text(name(it)) }, leadingIcon = glyph?.let { g -> { g(it) } }, onClick = { open = false; pick(it) }) }
            }
        }
    }
}

/**
 * Fill kind (none, solid, linear or radial gradient) with its colours, angle and transparency; outline weight and dash; drop
 * shadow (line ends are set in the shape editor). [set]'s second argument is true while a slider moves (keystroke-like undo grouping).
 */
@Composable
internal fun ShapeLookEditor(style: SlideShapeStyle?, theme: List<Int>, fills: Boolean, lines: Boolean, set: (SlideShapeStyle, Boolean) -> Unit) {
    val s = style ?: emptyLook
    val fill = s.fill
    val kind = fill?.kind?.toInt() ?: SlideLook.NONE
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (fills) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val base = SlideLook.colorOf(fill) ?: theme.getOrNull(4) ?: ObjColors[0]
                val second = fill?.stops?.getOrNull(1)?.color ?: -1
                FilterChip(fill != null && kind == SlideLook.NONE, { set(s.copy(fill = SlideLook.noFill), false) }, label = { Text(stringResource(R.string.no_fill)) })
                FilterChip(kind == SlideLook.SOLID, { set(s.copy(fill = SlideLook.solid(base)), false) }, label = { Text(stringResource(R.string.look_solid)) })
                FilterChip(kind == SlideLook.LINEAR, { set(s.copy(fill = SlideLook.linear(base, second, fill?.angleDeg?.takeIf { kind == SlideLook.LINEAR } ?: 90f)), false) }, label = { Text(stringResource(R.string.look_gradient)) })
                FilterChip(kind == SlideLook.RADIAL, { set(s.copy(fill = SlideLook.radial(base, second)), false) }, label = { Text(stringResource(R.string.look_radial)) })
            }
            if (fill != null && (kind == SlideLook.LINEAR || kind == SlideLook.RADIAL)) {
                val stops = fill.stops
                LookColours(stringResource(R.string.look_gradient_start), stops.firstOrNull()?.color, theme) { c -> set(s.copy(fill = fill.stop(0, c)), false) }
                LookColours(stringResource(R.string.look_gradient_end), stops.lastOrNull()?.color, theme) { c -> set(s.copy(fill = fill.stop(stops.lastIndex.coerceAtLeast(1), c)), false) }
                if (kind == SlideLook.LINEAR) Row(verticalAlignment = Alignment.CenterVertically) {
                    val a = (((if (fill.angleDeg.isFinite()) fill.angleDeg else 0f).roundToInt() % 360) + 360) % 360
                    Text(stringResource(R.string.look_angle, a), Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium)
                    ExSlider(a.toFloat(), { v -> set(s.copy(fill = fill.copy(angleDeg = ((v / 15f).roundToInt() * 15f) % 360f)), true) }, Modifier.weight(1f), 0f..345f, steps = 22)
                }
            }
            if (fill != null && kind in SlideLook.SOLID..SlideLook.RADIAL) Row(verticalAlignment = Alignment.CenterVertically) {
                val t = ((1f - alphaOf(fill)) * 100f).let { if (it.isFinite()) it.roundToInt().coerceIn(0, 100) else 0 }
                Text(stringResource(R.string.look_transparency, t), Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium)
                ExSlider(t.toFloat(), { v -> set(s.copy(fill = fill.alpha(1f - (v / 5f).roundToInt() * 5f / 100f)), true) }, Modifier.weight(1f), 0f..100f, steps = 19)
            }
        }
        val line = s.line
        if (lines && line?.color != null) {
            val widths = remember { runCatching { documents.core.slideLineWidths() }.getOrDefault(listOf(0.75f, 1.5f, 3f)) }
            fun fmt(wIn: Float): String { val w = if (wIn.isFinite()) wIn.coerceIn(0f, 100f) else 0f; return if (w == w.roundToInt().toFloat()) "${w.roundToInt()}" else "%s".format(java.util.Locale.getDefault(), w.toString()) }
            LookMenu(stringResource(R.string.look_weight), stringResource(R.string.look_weight_pt, fmt(line.widthPt)), widths, { stringResource(R.string.look_weight_pt, fmt(it)) }) { w ->
                set(s.copy(line = line.copy(widthPt = w)), false) }
            LookMenu(stringResource(R.string.look_dash), dashName(line.dash.toInt()), (0..6).toList(), { dashName(it) }, { DashGlyph(it) }) { d ->
                set(s.copy(line = line.copy(dash = d.toUByte())), false) }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(s.shadow != null, role = Role.Switch) {
            set(s.copy(shadow = if (s.shadow != null) null else runCatching { documents.core.slideDefaultShadow() }.getOrNull()), false)
        }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Layers, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.look_shadow), Modifier.weight(1f))
            BoxSwitch(s.shadow != null, null)
        }
    }
}

/** Gradient backgrounds offered beside the plain colours: each theme accent fading to the theme's light colour, and a few fixed pairs. */
private fun bgGradients(theme: SlideTheme?): List<SlideFill> {
    val c = theme?.colors
    val pairs = if (c != null && c.size >= 10) listOf(c[4] to c[1], c[5] to c[1], c[2] to c[4], c[0] to c[2]) else emptyList()
    return (pairs + listOf(0xFF0B1020.toInt() to 0xFF5B8DEF.toInt(), 0xFFFFF3E7.toInt() to 0xFFF2CC8F.toInt(), 0xFFEAF6EC.toInt() to 0xFF81B29A.toInt()))
        .map { (a, b) -> SlideLook.linear(a, b, 90f) }
}

/** Gradient and picture backgrounds, under the plain colours of the slide editor. */
@Composable
internal fun BackgroundLookRow(theme: SlideTheme?, setFill: (SlideFill) -> Unit, pickPicture: (() -> Unit)?) {
    val grads = remember(theme) { bgGradients(theme) }
    val label = stringResource(R.string.look_gradient)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        grads.forEach { f ->
            val shape = LocalControls.current.swatch
            Box(Modifier.size(40.dp).clip(shape).clickable(onClickLabel = label) { setFill(f) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp).clip(shape).background(Brush.verticalGradient(f.stops.map { Color(it.color) })).border(1.dp, MaterialTheme.colorScheme.outline, shape))
            }
        }
        if (pickPicture != null) AssistChip(pickPicture, label = { Text(stringResource(R.string.picture)) }, leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)) })
    }
}

// Saved custom themes, one per line: name, the 12 colours, heading font, body font (tab separated).
private const val THEME_PREFS = "slide_themes"
private fun loadSavedThemes(ctx: android.content.Context): List<SlideTheme> =
    ctx.getSharedPreferences(THEME_PREFS, android.content.Context.MODE_PRIVATE).getString("themes", "").orEmpty()
        .lines().mapNotNull { line ->
            val parts = line.split("\t")
            val colors = parts.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
            if (parts.size < 4 || colors.size != 12) null else SlideTheme(parts[0], colors, parts[2], parts[3])
        }
private fun storeSavedThemes(ctx: android.content.Context, themes: List<SlideTheme>) {
    val text = themes.joinToString("\n") { t ->
        listOf(t.name.replace("\t", " ").replace("\n", " "), t.colors.joinToString(","), t.majorFont, t.minorFont).joinToString("\t")
    }
    ctx.getSharedPreferences(THEME_PREFS, android.content.Context.MODE_PRIVATE).edit { putString("themes", text) }
}

/** The 12 theme colour slots, in the order [SlideTheme.colors] holds them. */
private val ThemeSlotNames = listOf("Dark 1", "Light 1", "Dark 2", "Light 2",
    "Accent 1", "Accent 2", "Accent 3", "Accent 4", "Accent 5", "Accent 6", "Link", "Followed link")

/**
 * Making a theme of one's own: start from the deck's theme (or the first built-in), change any of its 12 colours and its
 * heading and body fonts, then apply it to the presentation or save it as a preset for other decks.
 */
@Composable
private fun CustomThemeEditor(start: SlideTheme, apply: (SlideTheme) -> Unit, save: (SlideTheme) -> Unit) {
    var draft by remember(start) { mutableStateOf(start.copy(name = if (start.name.endsWith(" (custom)")) start.name else start.name + " (custom)")) }
    var slot by remember { mutableIntStateOf(4) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.custom_theme), style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.theme_name)) })
        // The 12 slots as swatches; the picked one is recoloured from the row below.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            draft.colors.forEachIndexed { i, c ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LookSwatch(c, slot == i, ThemeSlotNames[i]) { slot = i }
                    Text(ThemeSlotNames[i].substringBefore(" "), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(ThemeSlotNames[slot], style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            (SlideTextColors + ObjColors + draft.colors).distinct().forEach { c ->
                LookSwatch(c, draft.colors[slot] == c, ThemeSlotNames[slot]) {
                    draft = draft.copy(colors = draft.colors.mapIndexed { i, old -> if (i == slot) c else old })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(true, false).forEach { major ->
                var open by remember(major) { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    AssistChip({ open = true },
                        label = { Text(stringResource(if (major) R.string.heading_font_x else R.string.body_font_x, if (major) draft.majorFont else draft.minorFont), maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) })
                    DropdownMenu(open, { open = false }) {
                        SlideFonts.forEach { f ->
                            DropdownMenuItem(text = { Text(f) }, onClick = {
                                open = false
                                draft = if (major) draft.copy(majorFont = f) else draft.copy(minorFont = f)
                            })
                        }
                    }
                }
            }
        }
        // A taste of it: light ground, dark title, the accents.
        if (draft.colors.size >= 10) Box(Modifier.fillMaxWidth().height(44.dp).clip(MaterialTheme.shapes.small)
            .background(Color(draft.colors[1])).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)) {
            Box(Modifier.padding(start = 10.dp, top = 8.dp).size(90.dp, 7.dp).background(Color(draft.colors[0])))
            Row(Modifier.align(Alignment.BottomStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                draft.colors.subList(4, 10).forEach { c -> Box(Modifier.size(10.dp, 12.dp).background(Color(c))) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExTonalButton(onClick = { apply(draft) }) { Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.apply)) }
            ExOutlinedButton(onClick = { save(draft) }) { Icon(Icons.Rounded.BookmarkAdd, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.save_preset)) }
        }
    }
}

/** The built-in themes: each shows its colours and fonts; picking one applies it to the whole presentation. */
@Composable
internal fun ThemeDialog(current: SlideTheme?, onDismiss: () -> Unit, apply: (SlideTheme) -> Unit) {
    val themes = remember { runCatching { documents.core.slideBuiltinThemes() }.getOrDefault(emptyList()) }
    val ctx = LocalContext.current
    var saved by remember { mutableStateOf(loadSavedThemes(ctx)) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.themes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.apply_theme_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                (saved + themes).forEach { t ->
                    val on = current != null && current.colors.map { it and 0xFFFFFF } == t.colors.map { it and 0xFFFFFF }
                    Surface(onClick = { apply(t) }, shape = MaterialTheme.shapes.large, color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().semantics { selected = on }) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // a small slide: light background, dark title bar, the six accents
                            Box(Modifier.size(64.dp, 36.dp).clip(MaterialTheme.shapes.extraSmall).background(Color(t.colors[1])).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)) {
                                Box(Modifier.padding(start = 6.dp, top = 6.dp).size(36.dp, 5.dp).background(Color(t.colors[0])))
                                Row(Modifier.align(Alignment.BottomStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    t.colors.subList(4, 10).forEach { c -> Box(Modifier.size(6.dp, 8.dp).background(Color(c))) }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(t.name, style = MaterialTheme.typography.titleSmall)
                                Text(listOf(t.majorFont, t.minorFont).distinct().filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (on) Icon(Icons.Rounded.Check, null)
                            if (t in saved) ExIconButton(onClick = {
                                saved = saved - t; storeSavedThemes(ctx, saved)
                            }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                        }
                    }
                }
                HorizontalDivider()
                (current ?: themes.firstOrNull())?.takeIf { it.colors.size == 12 }?.let { start ->
                    CustomThemeEditor(start, apply) { t ->
                        saved = saved.filter { it.name != t.name } + t; storeSavedThemes(ctx, saved)
                    }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } })
}

/** One size the slide size dialog offers. */
private class SizeChoice(val id: String, val wPt: Float, val hPt: Float)

@Composable private fun sizeName(id: String) = when (id) {
    "16:9" -> stringResource(R.string.size_widescreen); "4:3" -> stringResource(R.string.size_standard); "16:10" -> stringResource(R.string.size_16_10)
    "16:9-screen" -> stringResource(R.string.size_screen169); "A4" -> stringResource(R.string.size_a4); "letter" -> stringResource(R.string.size_letter)
    else -> stringResource(R.string.size_custom)
}

/**
 * Slide size: the presets (16:9, 4:3, 16:10, A4, Letter...) or a custom width and height in points, and how the objects follow
 * (stretch, ensure fit, maximize). Shows the current size and ratio.
 */
@Composable
internal fun SlideSizeDialog(wPt: Float, hPt: Float, onDismiss: () -> Unit, apply: (Float, Float, Int) -> Unit) {
    val presets = remember { runCatching { documents.core.slideSizePresets().map { SizeChoice(it.id, it.wPt, it.hPt) } }.getOrDefault(emptyList()) }
    val now = remember(wPt, hPt) { runCatching { documents.core.slideSizeMatch(wPt, hPt)?.id }.getOrNull() }
    var pick by remember { mutableStateOf(now ?: "custom") }
    var w by remember { mutableStateOf(wPt.roundToInt().toString()) }; var h by remember { mutableStateOf(hPt.roundToInt().toString()) }
    var fit by remember { mutableIntStateOf(1) }
    val ratio = remember(wPt, hPt) { runCatching { documents.core.slideRatioLabel(wPt, hPt) }.getOrDefault("") }
    val newW = if (pick == "custom") w.toFloatOrNull() else presets.firstOrNull { it.id == pick }?.wPt
    val newH = if (pick == "custom") h.toFloatOrNull() else presets.firstOrNull { it.id == pick }?.hPt
    val ok = newW != null && newH != null && newW in 72f..4000f && newH in 72f..4000f
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.slide_size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.slide_size_current, ratio, wPt.roundToInt(), hPt.roundToInt()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                (presets.map { it.id } + "custom").forEach { id ->
                    val p = presets.firstOrNull { it.id == id }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(pick == id, role = Role.RadioButton) { pick = id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(pick == id, null)
                        Text(sizeName(id), Modifier.weight(1f).padding(start = 8.dp))
                        if (p != null) Text(runCatching { documents.core.slideRatioLabel(p.wPt, p.hPt) }.getOrDefault(""), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (pick == "custom") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(w, { w = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text(stringResource(R.string.width)) }, suffix = { Text("pt") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(h, { h = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text(stringResource(R.string.height)) }, suffix = { Text("pt") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                listOf(1 to R.string.fit_ensure, 2 to R.string.fit_maximize, 0 to R.string.fit_stretch).forEach { (f, label) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(fit == f, role = Role.RadioButton) { fit = f }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(fit == f, null); Text(stringResource(label), Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = { if (ok) apply(newW, newH, fit) }, enabled = ok) { Text(stringResource(R.string.apply)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
