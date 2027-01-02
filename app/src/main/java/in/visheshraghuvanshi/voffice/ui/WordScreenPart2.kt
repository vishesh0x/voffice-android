package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.Drafts
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.material3.AssistChip
import `in`.visheshraghuvanshi.voffice.office.Runs
import `in`.visheshraghuvanshi.voffice.office.Templates
import androidx.compose.material.icons.automirrored.rounded.*
import `in`.visheshraghuvanshi.voffice.office.DocHistory
import `in`.visheshraghuvanshi.voffice.core.Printing
import androidx.compose.ui.input.key.isShiftPressed
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.res.pluralStringResource
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.readDoc

@Composable
internal fun ToggleIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, on: Boolean, onClick: () -> Unit) {
    ExIconToggle(checked = on, onCheckedChange = { onClick() }) { Icon(icon, desc) }
}

/** Compose draws a tab as nothing, so "1<tab>What we will build" read "1What we will build". A tab shows as an em space made
 *  one em wider (about Word's gap after a short label); the text keeps its length, so cursor positions stay put. */
internal fun showTabs(s: String): String = s.replace('\t', '\u2003')

/** The tabs of a paragraph as they show now: their widths go into the text, and what fills them is drawn over it. */
internal class TabsNow {
    var gaps: List<TabGap> = emptyList(); private set
    inner class Fill(private val shown: androidx.compose.ui.text.AnnotatedString, private val text: String, private val measure: (androidx.compose.ui.text.AnnotatedString) -> Float) {
        fun apply(unit: Float, place: documents.core.DocParaPlace, from: Float, every: Float, width: Float): androidx.compose.ui.text.AnnotatedString {
            gaps = if (!text.contains('\t') || !(unit > 0f)) emptyList() else tabGaps(text, place, from, every, width, maxOf(1f, 3f / unit)) { a, b -> measure(shown.subSequence(a, b)) / unit }
            if (gaps.isEmpty()) return shown
            return buildAnnotatedString {
                append(shown)
                // The em space that stands for the tab is drawn as wide as the tab. Small letters have whole pixels for their widths, so
                // the width that comes out is measured once and put right.
                for (g in gaps) {
                    fun wide(by: Float) = androidx.compose.ui.text.SpanStyle(textGeometricTransform = androidx.compose.ui.text.style.TextGeometricTransform(scaleX = by))
                    val want = g.width * unit; val tab = shown.subSequence(g.at, g.at + 1); val em = measure(tab)
                    if (!(em > 0f)) continue
                    val by = want / em; val got = measure(buildAnnotatedString { append(tab); addStyle(wide(by), 0, 1) })
                    addStyle(wide(if (got > 0f) by * want / got else by), g.at, g.at + 1)
                }
            }
        }
    }
    fun fill(shown: androidx.compose.ui.text.AnnotatedString, text: String, measure: (androidx.compose.ui.text.AnnotatedString) -> Float) = Fill(shown, text, measure)
}

/** Where the number of a list item and its text stand, in points from the edge of the column. [wide] is the width of the number. */
internal class NumberAt(place: documents.core.DocParaPlace, mark: documents.core.DocMark, wide: Float, every: Float, column: Float) {
    /** The start of the number. */
    val number = place.left + place.first - when (mark.align) { 1 -> wide / 2; 2 -> wide; else -> 0f }
    /** The start of the text of the first line. */
    val text = (number + wide).let { end ->
        when (mark.after.toInt()) { 0 -> documents.core.docTabEnd(place, end + mark.gap, every, column, 0f, 0f).to; 1 -> end + wide.coerceIn(2f, 4f); else -> end }
    }
}

/** The look of the number of a list: that of the text, and what the list of the file says besides. */
internal fun markStyle(text: TextStyle, mark: documents.core.DocMark, r: DocRender): TextStyle = text.copy(
    textIndent = null, textAlign = TextAlign.Start,
    fontFamily = if (mark.font.isNotEmpty()) fontFamilyOf(mark.font) else text.fontFamily,
    fontSize = if (mark.size > 0f) (mark.size.safePt(1638f) * r.scale.safePt(8f)).sp else text.fontSize,
    color = if (mark.color != 0) r.readable(mark.color) else text.color,
    fontWeight = when (mark.bold) { true -> androidx.compose.ui.text.font.FontWeight.Bold; false -> androidx.compose.ui.text.font.FontWeight.Normal; else -> text.fontWeight },
    fontStyle = when (mark.italic) { true -> androidx.compose.ui.text.font.FontStyle.Italic; false -> androidx.compose.ui.text.font.FontStyle.Normal; else -> text.fontStyle },
)

// The paragraph editor needs onValueChange to see each edit before it is applied (Enter splits the paragraph, Track Changes keeps deleted
// text, Backspace at the start joins paragraphs). The TextFieldState API has no direct match for that yet, so it stays on TextFieldValue.
@Suppress("DEPRECATION")
@Composable
internal fun ParaField(
    p: Para, label: String, requestFocus: Boolean, onFocused: () -> Unit, onFocusHandled: () -> Unit, hint: Boolean, onTyping: (Boolean) -> Unit,
    onEdited: () -> Unit, onSplit: (List<Run>) -> Unit, onBackspaceAtStart: () -> Unit, track: Boolean = false, onComment: (() -> Unit)? = null,
) {
    var tfv by remember(p) { mutableStateOf(TextFieldValue(p.text)) }
    var wasFocused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (wasFocused) onTyping(false) } }   // a focused paragraph scrolled away or deleted
    // Text changed from outside (undo, replace, change case): keep the selection when the length is the same.
    LaunchedEffect(p.runs) { if (tfv.text != p.text) tfv = TextFieldValue(p.text, if (p.text.length == tfv.text.length) tfv.selection else TextRange(p.text.length)) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(p.jump) { p.jump?.let { j -> val r = TextRange(j.start.coerceIn(0, p.text.length), j.end.coerceIn(0, p.text.length)); tfv = TextFieldValue(p.text, r); p.sel = r; quietly { fr.requestFocus() }; p.jump = null } }
    LaunchedEffect(requestFocus) { if (requestFocus) { tfv = tfv.copy(selection = TextRange(tfv.text.length)); p.sel = tfv.selection; quietly { fr.requestFocus() }; onFocusHandled() } }
    // The paragraph looks as it does in the document: its style's font, size, colour and spacing, with run formatting on top.
    val render = LocalDocRender.current
    val look = render.looks.of(p)
    val place = p.place(render.kept)
    val own = docTextStyle(look, p, render)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val screen = androidx.compose.ui.platform.LocalDensity.current
    val unit = render.scale.safePt(8f) * screen.density   // pixels for a point of the page
    val column = render.looks.page.sane().textWidth
    // A list of the file says where its number and its text stand.
    val mark = place?.mark?.takeIf { label.isNotEmpty() }
    val markStyle = mark?.let { k -> markStyle(own, k, render) }
    val numberAt = remember(place, label, markStyle, render, column) {
        if (mark == null) null else NumberAt(place, mark, if (unit > 0f) measurer.measure(label, markStyle!!, softWrap = false).size.width / unit else 0f, render.tabEvery, column)
    }
    val style: TextStyle = if (place == null) own else own.copy(textIndent = androidx.compose.ui.text.style.TextIndent(
        firstLine = (((numberAt?.text ?: (place.left + place.first)) - place.start).coerceAtLeast(0f) * render.scale.safePt(8f)).sp, restLine = ((place.left - place.start) * render.scale.safePt(8f)).sp))
    val tabs = remember(p) { TabsNow() }
    val rich = remember(p.runs, render, p.dropCap, style, numberAt) {
        VisualTransformation { txt ->
            val a = buildAnnotatedString {
                // Small caps shown as capitals (same length, so offsets stay put) for fonts without an smcp feature; all caps too.
                val shown = StringBuilder(txt.text); var o = 0
                for (r in p.runs) {
                    val e = minOf(o + r.text.length, txt.text.length)
                    if (r.smallCaps || r.caps) for (k in o until e) { val up = shown[k].uppercaseChar(); if (up.toString().length == 1) shown[k] = up }
                    o += r.text.length
                }
                append(showTabs(shown.toString())); o = 0
                for (r in p.runs) {
                    val e = minOf(o + r.text.length, txt.text.length)
                    if (o < e) runSpan(r, render)?.let { addStyle(it, o, e) }
                    o += r.text.length
                }
                // Drop cap: the first letters large (inline; the editor does not float text around it).
                if (p.dropCap && txt.text.isNotEmpty() && style.fontSize.isSpecified)
                    addStyle(androidx.compose.ui.text.SpanStyle(fontSize = style.fontSize * 2.6f), 0, documents.core.docDropLen(place?.drop ?: documents.core.docDrop(), txt.text).toInt().coerceIn(0, txt.text.length))
            }.let { a -> tabs.fill(a, txt.text) { part -> measurer.measure(part, style.copy(textIndent = null), softWrap = false).multiParagraph.maxIntrinsicWidth }.apply(unit,
                place ?: plainPlace(), numberAt?.text ?: place?.let { it.left + it.first } ?: p.firstLine.safePt(), render.tabEvery, if (place != null) column else column - p.indent.safePt() - (if (label.isNotEmpty()) 18f + 18f * p.level.coerceIn(0, DocLists.MAX) else 0f)) }
            TransformedText(asianRoom(a, p.runs, unit, screen, look.sizePt) { part -> measurer.measure(part, style.copy(textIndent = null), softWrap = false).multiParagraph.maxIntrinsicWidth }, OffsetMapping.Identity)
        }
    }
    // Spelling: checked a moment after typing stops; wavy lines are drawn under the words from the text's own layout.
    val speller = LocalSpeller.current
    val round = LocalSpellRound.current
    var misspelt by remember(p) { mutableStateOf<List<Misspelling>>(emptyList()) }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    LaunchedEffect(speller, p.text, round) {
        if (speller == null) { misspelt = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(600)
        val t = p.text
        // Deleted (tracked) text is not checked.
        misspelt = speller.check(t).filter { x -> Runs.slice(p.runs, x.start, x.end).none { it.rev == 2 } }
    }
    val rule = if (place != null) 0 else look.ruleBelow   // the box of the paragraph has that line too
    Row(Modifier.fillMaxWidth().then(if (rule != 0) Modifier.drawBehind {
        // A paragraph border under the text (Word's Title style), 4 pt below it.
        val y = size.height + 4f * render.scale.safePt(8f) * density
        drawLine(Color(rule), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = (0.75f * render.scale.safePt(8f) * density).coerceAtLeast(1f))
    }.padding(bottom = (5f * render.scale.safePt(8f)).dp.safePad()) else Modifier)) {
        // List labels hang in the indent, as in Word (0.25" for the label).
        val labelRoom = (18f * render.scale.safePt(8f)).dp.safePad()
        if (numberAt == null && label.isNotEmpty()) {
            // Each level indents a further 0.25"; numbers wider than the label (iii., 10.) widen it rather than wrap.
            if (p.level > 0) Spacer(Modifier.width((18f * render.scale.safePt(8f) * p.level.coerceIn(0, DocLists.MAX)).dp.safePad()))
            Text(label, style = style.copy(textAlign = TextAlign.Start, textIndent = null), maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = labelRoom).padding(end = 2.dp))
        }
        // A mark (a small square before a label) sits on the first line, before the text.
        p.mark?.let { mk ->
            val markW = ((if (mk.frac.isFinite()) mk.frac.coerceIn(0.01f, 1f) else 0.6f) * render.looks.page.sane().textWidth * render.scale.safePt(8f)).coerceAtLeast(3f).dp.safePad()
            val markH = (markW / mk.aspect.let { if (it.isFinite()) it.coerceIn(0.1f, 20f) else 1f }).safePad()
            val bmp = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, mk) {
                value = withContext(Dispatchers.Default) { ImageProc.decodeBytes(mk.bytes, 200)?.asImageBitmap() }
            }.value
            val lineH = with(androidx.compose.ui.platform.LocalDensity.current) { (style.fontSize.takeIf { it.isSpecified }?.toDp() ?: 14.dp) * 1.25f }
            val top = ((lineH - markH) / 2).coerceAtLeast(0.dp)
            if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.padding(top = top, end = 2.dp).width(markW).height(markH),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
            else Spacer(Modifier.padding(top = top, end = 2.dp).width(markW).height(markH))
        }
        // A right-click opens cut, copy, paste and select all, with the paragraph's format and a comment (a long press keeps the
        // system's selection toolbar).
        var menuAt by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
        val change: (TextFieldValue) -> Unit = { nv ->
                val typedEnter = nv.text.count { it == '\n' } > p.text.count { it == '\n' }
                if (nv.text != p.text && track && !typedEnter) {
                    // Track Changes: what is typed is marked inserted, what is removed stays, struck through, until accepted.
                    val (nr, at) = Runs.editTracked(p.runs, nv.text, p.pending, tfv.selection.end); p.pending = null
                    p.runs = nr; tfv = TextFieldValue(p.text, TextRange(at.coerceIn(0, p.text.length))); p.sel = tfv.selection; onEdited()
                } else if (nv.text != p.text) {
                    val newRuns = Runs.edit(p.runs, nv.text, p.pending); p.pending = null
                    // Only an Enter typed now splits the paragraph; line breaks that came from the file stay inside it.
                    var common = 0; while (common < p.text.length && common < nv.text.length && p.text[common] == nv.text[common]) common++
                    val nl = if (nv.text.count { it == '\n' } > p.text.count { it == '\n' }) nv.text.indexOf('\n', common) else -1
                    if (nl >= 0) {
                        val before = Runs.slice(newRuns, 0, nl); val after = Runs.slice(newRuns, nl + 1, Runs.plain(newRuns).length)
                        p.runs = Runs.norm(before); tfv = TextFieldValue(p.text, TextRange(p.text.length)); p.sel = tfv.selection; onSplit(Runs.norm(after))
                    } else { p.runs = newRuns; tfv = nv; p.sel = nv.selection; onEdited() }
                } else { if (nv.selection != tfv.selection) p.pending = null; tfv = nv; p.sel = nv.selection }
            }
        Box(Modifier.weight(1f)) {
        if (numberAt != null && place != null) {
            val far = ((numberAt.number - place.start) * render.scale.safePt(8f)).dp; val right = place.rtl == true
            Text(label, style = markStyle!!, maxLines = 1, softWrap = false, modifier = Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).absoluteOffset(x = if (right) -far else far).wrapContentWidth(if (right) Alignment.End else Alignment.Start, unbounded = true))
        }
        BasicTextField(
            value = tfv,
            onValueChange = change,
            textStyle = style, cursorBrush = SolidColor(render.accent), visualTransformation = rich, onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().onRightClick { menuAt = it }.drawWithContent { drawContent(); val l = layout; if (l != null && tabs.gaps.any { it.lead != null } && l.layoutInput.text.length == tfv.text.length) drawTabLeads(l, tabs.gaps, style.color); if (l != null && misspelt.isNotEmpty() && l.layoutInput.text.length == tfv.text.length) drawSquiggles(l, misspelt, tfv.text.length, render.revision)
                    if (l != null && l.layoutInput.text.length == tfv.text.length && p.runs.any { it.asian != null }) drawSmallLetters(l, p.runs, render, look.sizePt, style.color)
                    // Double strikethrough: two lines that Compose cannot draw as a text decoration.
                    if (l != null && l.layoutInput.text.length == tfv.text.length && p.runs.any { it.doubleStrike })
                        drawDoubleStrikes(l, p.runs, render) { run -> if (run.size > 0f && run.size.isFinite()) (run.size.safePt(200f) * render.scale.safePt(8f)).sp.toPx() else if (style.fontSize.isSpecified) style.fontSize.toPx() else 14.sp.toPx() } }.focusRequester(fr).onFocusChanged { f -> if (f.isFocused != wasFocused) { wasFocused = f.isFocused; onTyping(f.isFocused) }; if (f.isFocused) onFocused() }
                .onPreviewKeyEvent { e ->
                    when {
                        e.type == KeyEventType.KeyDown && e.key == Key.Backspace && tfv.selection.collapsed && tfv.selection.start == 0 -> { onBackspaceAtStart(); true }
                        // Tab / Shift+Tab in a list item: one level deeper / shallower, as in Word.
                        e.type == KeyEventType.KeyDown && e.key == Key.Tab && DocLists.isList(p) -> { p.level = (p.level + if (e.isShiftPressed) -1 else 1).coerceIn(0, DocLists.MAX); onEdited(); true }
                        else -> false
                    } },
            decorationBox = { inner ->
                // The text gets the full width: a line in the middle or at the right was as wide as its words only, so it stood at the left.
                Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { if (p.text.isEmpty() && hint) Text(when (p.style) { PStyle.TITLE -> stringResource(R.string.title); PStyle.BODY -> stringResource(R.string.write_something); else -> p.style.localLabel() }, style = style.copy(color = render.muted)); inner() }
            })
        TextEditMenu(menuAt, tfv, { v -> change(v); quietly { fr.requestFocus() } }, onDismiss = { menuAt = null }) { close ->
            // Bold, italic and underline act on the selected text (or what is typed next), as the toolbar buttons do.
            MenuRow(R.string.bold, Icons.Rounded.FormatBold) { close(); p.toggle(0); onEdited() }
            MenuRow(R.string.italic, Icons.Rounded.FormatItalic) { close(); p.toggle(1); onEdited() }
            MenuRow(R.string.underline, Icons.Rounded.FormatUnderlined) { close(); p.toggle(2); onEdited() }
            onComment?.let { add -> MenuRow(R.string.add_comment, Icons.AutoMirrored.Rounded.Comment) { close(); add() } }
        }
        }
    }
}

/** Headings as a navigable outline. */
@Composable
internal fun OutlineList(m: DocModel, onGo: (Int) -> Unit) {
    val heads = m.paras.withIndex().filter { (it.value.style == PStyle.TITLE || it.value.style.isHeading) && it.value.text.isNotBlank() }
    androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { Text(stringResource(R.string.outline), style = MaterialTheme.typography.titleMedium, modifier = Modifier.screenTitle().padding(horizontal = 8.dp, vertical = 8.dp)) }
        if (heads.isEmpty()) item { Text(stringResource(R.string.add_headings_heading_13_to), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
        items(heads.size) { k ->
            val (idx, p) = heads[k]
            val level = (p.style.outline - 1).coerceAtLeast(0)
            // At least 48dp high (rows were about 36dp), and a long heading ends in "…" (it was cut in the middle of a line).
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).clickable(onClickLabel = stringResource(R.string.go_to_heading)) { onGo(idx) }
                .padding(start = (8 + 14 * level).dp, end = 8.dp, top = 6.dp, bottom = 6.dp), contentAlignment = Alignment.CenterStart) {
                Text(p.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = if (level == 0) MaterialTheme.typography.titleSmallEmphasized else MaterialTheme.typography.bodyMedium)
            }
        }
    }
}


@Composable
internal fun PStyle.localLabel(): String {
    val id = when (this) {
        PStyle.BODY -> R.string.style_body; PStyle.TITLE -> R.string.title; PStyle.SUBTITLE -> R.string.style_subtitle
        PStyle.H1 -> R.string.style_heading_1; PStyle.H2 -> R.string.style_heading_2; PStyle.H3 -> R.string.style_heading_3; PStyle.H4 -> R.string.style_heading_4
        PStyle.H5 -> R.string.style_heading_5; PStyle.H6 -> R.string.style_heading_6
        PStyle.BULLET -> R.string.bulleted_list; PStyle.NUMBER -> R.string.style_numbered_list; PStyle.QUOTE -> R.string.style_quote; PStyle.CODE -> R.string.style_code
    }
    return stringResource(id)
}
