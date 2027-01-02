package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import `in`.visheshraghuvanshi.voffice.office.DocLooks
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Look
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.office.place
import `in`.visheshraghuvanshi.voffice.office.space

/** The page a document is drawn on: its looks, [scale] (dp and sp per point) and the page margins on screen. */
/** [mode] is the view-only reading mode: 0 paper (white), 1 sepia, 2 dark. It is never saved in the document. */
class DocRender(val looks: DocLooks, val scale: Float, val marginL: Dp, val marginR: Dp, val marginT: Dp, val marginB: Dp, val mode: Int = 0,
                /** The document as its file has it ([DocModel.kept]): it places the paragraphs. */ val kept: documents.core.DocKept? = null) {
    /** The distance of the tab stops that no paragraph sets, in points. */
    val tabEvery: Float by lazy { kept?.spacing()?.tab ?: 36f }
    /** The document's own page colour on the paper view; the sepia and dark reading modes keep theirs. */
    val paper: Color get() = when (mode) { 1 -> Color(0xFFF4E8D0); 2 -> Color(0xFF1C1B1A); else -> if (looks.page.color != 0) Color(looks.page.color) else PaperColor }
    val ink: Color get() = when (mode) { 1 -> Color(0xFF3E2F1C); 2 -> Color(0xFFE8E2D8); else -> InkColor }
    val muted: Color get() = when (mode) { 1 -> Color(0xFF7A6A50); 2 -> Color(0xFFA79E92); else -> Color(0xFF6B6B6B) }
    val accent: Color get() = if (mode == 2) Color(0xFF8AB4F8) else PageAccent
    /** Tracked changes: a light red on the dark page (the dark red was 2.6:1 there). */
    val revision: Color get() = if (mode == 2) Color(0xFFF2B8B5) else RevisionColor
    /** For what sits on a colour of the document itself (a shaded cell): the inks as printed, in every reading mode. */
    fun asPrinted(): DocRender = if (mode == 0) this else DocRender(looks, scale, marginL, marginR, marginT, marginB, kept = kept)
    /** A document colour made readable on this mode's paper (dark ink is lightened on the dark page, and the reverse). */
    fun readable(argb: Int): Color {
        val c = Color(argb); if (mode == 0) return c
        val lum = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        return when {
            mode == 2 && lum < 0.45f -> Color(c.red + (1f - c.red) * 0.65f, c.green + (1f - c.green) * 0.65f, c.blue + (1f - c.blue) * 0.65f, c.alpha)
            mode == 1 && lum > 0.85f -> Color(c.red * 0.35f, c.green * 0.3f, c.blue * 0.2f, c.alpha)
            else -> c
        }
    }
}

val LocalDocRender = staticCompositionLocalOf { DocRender(DocLooks.Default, 1.4f, 24.dp, 24.dp, 24.dp, 24.dp) }

/** The largest text of Word, in points, and its largest indent or space (22 inches). */
private const val MAX_TEXT_PT = 1638f
private const val MAX_SPACE_PT = 1584f

/**
 * A padding value from a document file, made safe for Compose: padding must be finite and
 * non-negative, and a hostile file must not push text off the page with a huge value.
 * The limit is that of Word at the largest zoom, so a real file keeps its spaces at each zoom.
 */
internal fun Dp.safePad(max: Dp = (MAX_SPACE_PT * 8f).dp): Dp = if (value.isFinite()) coerceIn(0.dp, max) else 0.dp

/** The same guard for a point value from the file, before it becomes dp. */
internal fun Float.safePt(max: Float = MAX_SPACE_PT): Float = if (isFinite()) coerceIn(0f, max) else 0f

/**
 * Where the text of a paragraph starts from the edge of the paper: the margin and the indent. A negative indent puts the text into
 * the margin, as in Word; it stops at the edge of the paper.
 */
internal fun textStart(margin: Dp, indentPt: Float, scale: Float): Dp =
    (margin.safePad() + ((if (indentPt.isFinite()) indentPt.coerceIn(-MAX_SPACE_PT, MAX_SPACE_PT) else 0f) * scale.safePt(8f)).dp).safePad()

/** Pages are paper: white, with the document's own (black by default) ink, whatever the app theme. */
val PaperColor = Color.White
val InkColor = Color(0xFF000000)
/** The editor's own marks on the page (cursor, selected picture): the app's document ink, fixed because the page is always white. */
val PageAccent = Color(0xFF2B5BA6)

/**
 * The tools that show on the page itself (under a selected table, picture or text box) in colours for that page: in dark mode the
 * theme's near-white labels, icons and sliders could not be seen on the white page, nor ink ones on the dark reading page.
 */
@androidx.compose.runtime.Composable
fun OnPage(content: @androidx.compose.runtime.Composable () -> Unit) {
    val cs = if (LocalDocRender.current.mode == 2) `in`.visheshraghuvanshi.voffice.ui.theme.DarkScheme else `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current
    MaterialTheme(colorScheme = cs, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides cs.onSurface, content = content)
    }
}

/**
 * The text cursor's handles and the selected text on a page. In dark mode the theme's near-white could not be seen on the white page, so
 * they take the light colours; on the dark reading page ([DocRender.mode] 2) the dark theme's.
 */
@androidx.compose.runtime.Composable
fun pageSelection(mode: Int): androidx.compose.foundation.text.selection.TextSelectionColors {
    val c = if (mode == 2) `in`.visheshraghuvanshi.voffice.ui.theme.DarkScheme.primary else `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current.primary
    return androidx.compose.foundation.text.selection.TextSelectionColors(handleColor = c, backgroundColor = c.copy(alpha = 0.4f))
}

fun fontFamilyOf(name: String?): FontFamily = `in`.visheshraghuvanshi.voffice.office.DocFonts.family(name) ?: when (DocLooks.family(name)) { 1 -> FontFamily.Serif; 2 -> FontFamily.Monospace; else -> FontFamily.SansSerif }

/** The text style of a paragraph from its look (and its own direct spacing / alignment). */
fun docTextStyle(look: Look, p: Para?, r: DocRender): TextStyle {
    val place = p?.place(r.kept)
    val size = (look.sizePt.safePt(MAX_TEXT_PT) * r.scale.safePt(8f)).coerceAtLeast(1f)
    val line = (p?.line ?: look.line).let { if (it.isFinite()) it.coerceIn(0.5f, 4f) else 1.08f }
    // Small letters over the text need room over each line.
    val small = (p?.runs?.maxOfOrNull { run -> (run.asian?.look as? documents.core.DocAsianLook.Ruby)?.let { smallLetters(it, run, look.sizePt).run { up + down } } ?: 0f } ?: 0f).let { if (it > 0f) (it + look.sizePt.safePt(MAX_TEXT_PT) * 0.25f) * r.scale.safePt(8f) else 0f }
    return TextStyle(
        fontFamily = fontFamilyOf(look.font), fontSize = size.sp,
        fontWeight = if (look.bold) FontWeight.Bold else if (DocLooks.isLight(look.font)) FontWeight.Light else FontWeight.Normal,
        fontStyle = if (look.italic) FontStyle.Italic else FontStyle.Normal,
        // Text without a colour of its own is white on a dark colour behind its paragraph, as in Word.
        color = if (look.color != 0) r.readable(look.color) else if (r.mode == 0 && place != null && isDark(place.shade)) Color.White else r.ink,
        // Word's single line is about 1.17 em for most fonts, and on a page with a grid it is as high as one or more lines of that.
        lineHeight = (if (place != null && place.lineKind.toInt() == 1) place.line.coerceIn(1f, MAX_SPACE_PT) * r.scale.safePt(8f)
            else if (place != null && place.lineKind.toInt() == 2) maxOf(size * 1.17f, place.line.safePt() * r.scale.safePt(8f)) else if (place != null && place.grid > 0f && place.grid.isFinite()) (place.grid * r.scale.safePt(8f)).let { g -> kotlin.math.ceil(maxOf(size * 1.17f, small) / g - 0.01f).coerceIn(1f, 50f) * g * maxOf(line, 1f) }
            else maxOf(size * line * 1.17f, small)).sp,
        lineHeightStyle = LineHeightStyle(if (small > 0f) LineHeightStyle.Alignment.Bottom else LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        textAlign = when (p?.align ?: look.align) { 1 -> TextAlign.Center; 2 -> TextAlign.End; 3 -> TextAlign.Justify; else -> TextAlign.Start },
        textIndent = if (p != null && p.firstLine > 0f) TextIndent(firstLine = (p.firstLine.safePt() * r.scale.safePt(8f)).sp) else null,
        // Each paragraph reads in the direction of its own text (Arabic or Hebrew right to left), whatever the phone's language.
        textDirection = when (place?.rtl) { true -> androidx.compose.ui.text.style.TextDirection.Rtl; false -> androidx.compose.ui.text.style.TextDirection.Ltr; else -> androidx.compose.ui.text.style.TextDirection.Content },
    )
}

private fun smallLetters(look: documents.core.DocAsianLook.Ruby, run: Run, size: Float) = `in`.visheshraghuvanshi.voffice.office.SmallLetters(look, (if (run.size > 0f) run.size else size).safePt(MAX_TEXT_PT))

/** The stretches of [runs] with a look of Japanese or Chinese text: the look, the first run, and where the text starts and ends. */
private inline fun asianParts(runs: List<Run>, n: Int, f: (documents.core.DocAsianLook, Run, Int, Int) -> Unit) {
    var o = 0; var i = 0
    while (i < runs.size) {
        val r = runs[i]; val s = o; o += r.text.length; i++
        val a = r.asian ?: continue
        while (i < runs.size && runs[i].asian == a) { o += runs[i].text.length; i++ }
        if (!r.hidden && s < minOf(o, n)) f(a.look, r, s, minOf(o, n))
    }
}

/** [text] with the room between its letters that small letters over it, or the width that it has to fit, ask for. [unit]: the pixels of a point. */
internal fun asianRoom(text: androidx.compose.ui.text.AnnotatedString, runs: List<Run>, unit: Float, density: androidx.compose.ui.unit.Density, size: Float, measure: (androidx.compose.ui.text.AnnotatedString) -> Float): androidx.compose.ui.text.AnnotatedString {
    if (runs.none { it.asian != null }) return text
    return androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        asianParts(runs, text.length) { look, run, s, e ->
            val want = when (look) {
                is documents.core.DocAsianLook.Fit -> look.width * unit
                is documents.core.DocAsianLook.Ruby -> android.text.TextPaint().apply { textSize = smallLetters(look, run, size).size * unit }.measureText(look.text)
                else -> return@asianParts
            }
            val got = measure(text.subSequence(s, e))
            if (want > got || look is documents.core.DocAsianLook.Fit) addStyle(SpanStyle(letterSpacing = with(density) { ((want - got) / (e - s)).coerceAtLeast(-got / (e - s) / 2).toSp() }), s, e)
        }
    }
}

/** The small letters over Japanese and Chinese text, drawn from the layout of the text. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSmallLetters(layout: androidx.compose.ui.text.TextLayoutResult, runs: List<Run>, r: DocRender, size: Float, ink: Color) {
    val unit = r.scale.safePt(8f) * density * fontScale
    asianParts(runs, layout.layoutInput.text.length) { look, run, s, e ->
        if (look !is documents.core.DocAsianLook.Ruby) return@asianParts
        val k = smallLetters(look, run, size)
        val p = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = k.size * unit; color = (if (run.rev != 0) r.revision else if (run.color != 0) r.readable(run.color) else ink).toArgb() }
        var done = 0
        for (l in layout.getLineForOffset(s)..layout.getLineForOffset(e - 1)) {
            val a = maxOf(s, layout.getLineStart(l)); val b = minOf(e, layout.getLineEnd(l, visibleEnd = true)); if (a >= b) continue
            val first = layout.getBoundingBox(a); val last = layout.getBoundingBox(b - 1); val x1 = minOf(first.left, last.left); val x2 = maxOf(first.right, last.right)
            // Over two lines each one has its part of them.
            val to = if (b == e) look.text.length else look.text.length * (b - s) / (e - s)
            if (to > done) `in`.visheshraghuvanshi.voffice.office.place(drawContext.canvas.nativeCanvas, look.text.substring(done, to), x1, layout.getLineBaseline(l) - k.raise * unit, x2 - x1, p, look.align)
            done = maxOf(done, to)
        }
    }
}

/** Whether white text reads better on [argb] than black (0: no colour). */
internal fun isDark(argb: Int): Boolean = (argb ushr 24) > 127 && (0.299f * ((argb shr 16) and 255) + 0.587f * ((argb shr 8) and 255) + 0.114f * (argb and 255)) < 90f

/** Direct run formatting drawn over the paragraph style (null when the run has none). */
/** The colour of tracked insertions and deletions on the page. */
val RevisionColor = Color(0xFFB3261E)

fun runSpan(run: Run, r: DocRender): SpanStyle? {
    if (!run.formatted) return null
    // Hidden text keeps its place in the paragraph's text, but does not show.
    if (run.hidden) return SpanStyle(fontSize = 0.01.sp, letterSpacing = 0.sp, color = Color.Transparent)
    // Tracked changes look as in Word: insertions underlined, deletions struck through, both in the reviewer colour.
    val deco = listOfNotNull(if (run.u || run.link != null || run.rev == 1) TextDecoration.Underline else null, if (run.strike || run.rev == 2) TextDecoration.LineThrough else null)
    val base = if (run.size > 0f && run.size.isFinite()) (run.size.safePt(MAX_TEXT_PT) * r.scale.safePt(8f)).sp else androidx.compose.ui.unit.TextUnit.Unspecified
    return SpanStyle(
        fontWeight = if (run.b) FontWeight.Bold else if (run.off and Run.NOT_BOLD != 0) FontWeight.Normal else null, fontStyle = if (run.i) FontStyle.Italic else if (run.off and Run.NOT_ITALIC != 0) FontStyle.Normal else null,
        textDecoration = if (deco.isEmpty()) null else TextDecoration.combine(deco),
        // Superscript and subscript sit above or below the line at about 60% of the size, as Word draws them.
        fontSize = if (run.va != 0) (if (base.isSpecified) base * 0.6f else 0.6.em) else base,
        baselineShift = when (run.va) { 1 -> androidx.compose.ui.text.style.BaselineShift.Superscript; 2 -> androidx.compose.ui.text.style.BaselineShift.Subscript; else -> null },
        color = if (run.rev != 0) r.revision else if (run.color != 0) (if (run.hl != 0) Color(run.color) else r.readable(run.color))   // on a highlight: as printed
            else if (run.link != null) r.readable(0xFF1155CC.toInt()) else if (run.hl != 0) Color.Black else if (run.off and Run.NOT_COLOR != 0) r.ink else Color.Unspecified,
        background = if (run.hl != 0) Color(run.hl) else Color.Unspecified,
        fontFamily = run.font?.let { fontFamilyOf(it) },
        // Character spacing in points at the page scale; small caps via the font's smcp feature where it has one.
        letterSpacing = if (run.spacing != 0f && run.spacing.isFinite()) (run.spacing.coerceIn(-10f, 50f) * r.scale.safePt(8f)).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
        fontFeatureSettings = if (run.smallCaps) "smcp" else null,
    )
}

/** [text] as a run shows it: in capitals where the run has [Run.caps] (or small caps), one character for one, so that
 *  offsets in the text stay put. */
fun shownCase(text: String, run: Run): String {
    if (!run.caps && !run.smallCaps) return text
    val sb = StringBuilder(text)
    for (k in sb.indices) { val up = sb[k].uppercaseChar(); if (up.toString().length == 1) sb[k] = up }
    return sb.toString()
}

/**
 * Two lines through each double-struck run (Compose draws only one line through text), from the text's own [layout]. The
 * runs start at offset 0 of the laid-out text; [emPx] is the font size of a run in pixels.
 */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDoubleStrikes(layout: androidx.compose.ui.text.TextLayoutResult, runs: List<Run>,
                                                                       r: DocRender, emPx: (Run) -> Float) {
    val n = layout.layoutInput.text.length
    var o = 0
    for (run in runs) {
        val s = o; val e = minOf(o + run.text.length, n); o += run.text.length
        if (!run.doubleStrike || run.hidden || s >= e) continue
        val color = if (run.rev != 0) r.revision else if (run.color != 0) r.readable(run.color) else r.ink
        val em = (emPx(run) * if (run.va != 0) 0.6f else 1f).let { if (it.isFinite()) it.coerceIn(0f, 65_536f) else 0f }
        val w = (em * 0.05f).coerceAtLeast(1f)
        for (l in layout.getLineForOffset(s)..layout.getLineForOffset(e - 1)) {
            val a = maxOf(s, layout.getLineStart(l)); val b = minOf(e, layout.getLineEnd(l, visibleEnd = true))
            if (a >= b) continue
            val first = layout.getBoundingBox(a); val last = layout.getBoundingBox(b - 1)
            val x1 = minOf(first.left, last.left); val x2 = maxOf(first.right, last.right)
            val base = layout.getLineBaseline(l) - when (run.va) { 1 -> em * 0.5f; 2 -> -em * 0.2f; else -> 0f }
            for (h in floatArrayOf(0.38f, 0.22f)) drawLine(color, androidx.compose.ui.geometry.Offset(x1, base - em * h), androidx.compose.ui.geometry.Offset(x2, base - em * h), w)
        }
    }
}

/**
 * Space above or below paragraph [i], as Word lays it out: the paragraph's own spacing or its style's, except that "contextual
 * spacing" styles (list items) leave no gap between neighbours of the same style.
 */
@Composable
fun spacing(m: DocModel, i: Int, top: Boolean): Dp {
    val r = LocalDocRender.current
    val p = m.paras[i]
    if (p.isBlock) return (6f * r.scale.safePt(8f)).dp.safePad()
    return (m.space(i, top).safePt() * r.scale.safePt(8f)).dp.safePad()
}

/**
 * One block of the page: white paper with the page margins left and right. With [newSheet] a new sheet starts here: the rest of the
 * sheet before ([restBefore], its bottom margin included), a gap that shows the desk, and the top margin of this one. [top] is the
 * top margin over the first block of the document. [ink], [inkTop] and [inkRest]: the objects that lie on the sheet under this block,
 * under its top margin and under the rest of the sheet before. [onHeight] gets the height of the block with its spacing, without these.
 */
@Composable
internal fun PaperRow(newSheet: Boolean, restBefore: () -> Dp, top: Dp, spaceTop: Dp, spaceBottom: Dp, indent: Float, lineNo: Int? = null, onHeight: (Int) -> Unit = {},
             ink: SheetInk? = null, inkTop: SheetInk? = null, inkRest: SheetInk? = null, onOpen: (Para) -> Unit = {}, indentEnd: Float = 0f, frame: ParaFrame? = null, content: @Composable () -> Unit) {
    val r = LocalDocRender.current
    Column(Modifier.fillMaxWidth()) {
        if (newSheet) {
            BarePaper(restBefore(), inkRest, onOpen)
            Spacer(Modifier.fillMaxWidth().height(16.dp))
            BarePaper(r.marginT, inkTop, onOpen)
        } else if (top > 0.dp) BarePaper(top, inkTop, onOpen)
        Box(Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }.background(r.paper).sheetInk(ink, r)) {
            SheetArtTaps(ink, behind = true, onOpen)
            Box(Modifier.fillMaxWidth().padding(start = textStart(r.marginL, indent, r.scale), end = textStart(r.marginR, indentEnd, r.scale))
                .then(if (frame == null) Modifier.padding(top = spaceTop.safePad(), bottom = spaceBottom.safePad()) else Modifier.paraFrame(frame, r, spaceTop.safePad(), spaceBottom.safePad()))) {
                content()
            }
            SheetArtTaps(ink, behind = false, onOpen)
            // Line numbers (view only) sit in the left margin, level with their paragraph.
            if (lineNo != null) androidx.compose.material3.Text(lineNo.toString(), color = r.muted,
                fontSize = (8f * r.scale.safePt(8f)).coerceIn(9f, 13f).sp,
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(start = (r.marginL - 30.dp).safePad().coerceAtLeast(2.dp), top = spaceTop.safePad()))
        }
    }
}

/** Paper without text, with the objects that lie on it. */
@Composable
private fun BarePaper(height: Dp, ink: SheetInk?, onOpen: (Para) -> Unit, modifier: Modifier = Modifier) {
    val r = LocalDocRender.current
    Box(Modifier.fillMaxWidth().height(height.safePad(4096.dp)).background(r.paper).sheetInk(ink, r).then(modifier)) {
        SheetArtTaps(ink, behind = true, onOpen); SheetArtTaps(ink, behind = false, onOpen)
    }
}

/** The empty paper from the end of the text to the end of its sheet. A tap puts the cursor at the end of the text, as in Word. */
@Composable
internal fun SheetEnd(height: () -> Dp, ink: SheetInk? = null, onOpen: (Para) -> Unit = {}, onTap: () -> Unit) {
    val r = LocalDocRender.current
    val tap = androidx.compose.runtime.rememberUpdatedState(onTap)
    BarePaper(height(), ink, onOpen, Modifier.pointerInput(Unit) { detectTapGestures { tap.value() } })
}

/** A header or footer on the paper, as on every printed page ({PAGE} shown as 1); tap to edit. [art] adds the file's logo and
 *  its line (under a header, over a footer). */
@Composable
internal fun HeaderFooterStrip(text: String, art: `in`.visheshraghuvanshi.voffice.office.HfArt = `in`.visheshraghuvanshi.voffice.office.HfArt(),
                      header: Boolean = true, ink: SheetInk? = null, onEdit: () -> Unit) {
    val r = LocalDocRender.current
    val notes = `in`.visheshraghuvanshi.voffice.office.Notes
    val pic = art.pic
    val bmp = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pic) {
        value = pic?.let { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { `in`.visheshraghuvanshi.voffice.core.ImageProc.decodeBytes(it.bytes, 800)?.asImageBitmap() } }
    }.value
    val picW = pic?.let { ((if (it.frac.isFinite()) it.frac.coerceIn(0.01f, 1f) else 0.6f) * r.looks.page.sane().textWidth * r.scale.safePt(8f)).coerceAtLeast(8f).dp.safePad() }
    val rule = art.ruleColor?.let { r.readable(it) }
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().background(r.paper).sheetInk(ink, r)
            .clickable(onClickLabel = androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.header_footer), role = androidx.compose.ui.semantics.Role.Button, onClick = onEdit)   // TalkBack said only "double tap to activate"
            .padding(start = r.marginL.safePad(), end = r.marginR.safePad(), top = 10.dp, bottom = 10.dp)) {
        if (!header && rule != null) Spacer(Modifier.fillMaxWidth().height(1.dp).background(rule))
        if (!header && rule != null) Spacer(Modifier.height(6.dp))
        // Each line puts its text at the tab stops: left, centre and right, as in Word; the logo starts its tab place.
        val lines = notes.fields(text, 1, 1).split("\n")
        lines.forEachIndexed { i, line ->
            // Each part has its own cell, so long left and right texts are cut with "…" and no longer overlap. With a centre
            // part the three cells are equal, so the centre stays in the middle of the page.
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                val parts = notes.tabParts(line)
                val aligns = listOf(androidx.compose.ui.Alignment.CenterStart, androidx.compose.ui.Alignment.Center, androidx.compose.ui.Alignment.CenterEnd)
                fun hasPic(k: Int) = i == 0 && pic != null && picW != null && art.slot.coerceIn(0, 2) == k
                val centre = parts[1].isNotEmpty() || hasPic(1)
                for (k in 0..2) {
                    val t = parts[k]
                    val withPic = i == 0 && pic != null && picW != null && art.slot.coerceIn(0, 2) == k
                    if (t.isEmpty() && !withPic) { if (centre) Spacer(Modifier.weight(1f)); continue }
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f), contentAlignment = aligns[k]) {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (withPic) {
                            val h = (picW / pic.aspect.let { if (it.isFinite()) it.coerceIn(0.1f, 20f) else 1f }).safePad()
                            if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.width(picW).height(h), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                            else Spacer(Modifier.width(picW).height(h))
                            if (t.isNotEmpty()) Spacer(Modifier.width(6.dp))
                        }
                        if (t.isNotEmpty()) androidx.compose.material3.Text(t, color = art.textColor?.let { r.readable(it) } ?: r.muted,
                            fontSize = ((if (art.size > 0f && art.size.isFinite()) art.size.safePt(72f) else 9f) * r.scale.safePt(8f)).coerceIn(9f, 96f).sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            fontFamily = art.font.takeIf { it.isNotEmpty() }?.let { fontFamilyOf(it) })
                    }
                    }
                }
            }
        }
        if (header && rule != null) Spacer(Modifier.height(6.dp))
        if (header && rule != null) Spacer(Modifier.fillMaxWidth().height(1.dp).background(rule))
    }
}

/** The document's footnotes after its text: number, editable text, remove. */
@Composable
fun FootnotesBlock(m: `in`.visheshraghuvanshi.voffice.office.DocModel, onChange: () -> Unit) {
    val r = LocalDocRender.current
    val ink = r.ink
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(r.paper).padding(start = r.marginL.safePad(), end = r.marginR.safePad(), top = 8.dp, bottom = 4.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        Spacer(Modifier.width(80.dp).height(1.dp).background(r.muted))
        m.footnotes.forEachIndexed { k, t ->
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
                androidx.compose.material3.Text(`in`.visheshraghuvanshi.voffice.office.Notes.sup(k + 1), color = ink, fontSize = 13.sp)
                ModelTextField(t, { v -> if (k < m.footnotes.size) { m.footnotes[k] = v; onChange() } }, Modifier.weight(1f).padding(start = 4.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = (9f * r.scale.safePt(8f)).coerceIn(13f, 96f).sp),
                    placeholder = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.footnote_hint), color = r.muted, fontSize = 13.sp) })
                ExIconButton(onClick = { m.removeFootnote(k + 1); onChange() }) {   // the app's button, at full touch size (32dp was small)
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.remove_footnote, k + 1), Modifier.size(16.dp), tint = ink)
                }
            }
        }
    }
}

/** The document's endnotes at its end, under their title: mark (i, ii, iii...), editable text, remove. */
@Composable
fun EndnotesBlock(m: `in`.visheshraghuvanshi.voffice.office.DocModel, onChange: () -> Unit) {
    val r = LocalDocRender.current
    val ink = r.ink
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(r.paper).padding(start = r.marginL.safePad(), end = r.marginR.safePad(), top = 8.dp, bottom = 4.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.endnotes), color = ink, fontSize = 13.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        Spacer(Modifier.width(80.dp).height(1.dp).background(r.muted))
        m.endnotes.forEachIndexed { k, t ->
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
                androidx.compose.material3.Text(`in`.visheshraghuvanshi.voffice.office.Notes.endSup(k + 1), color = ink, fontSize = 13.sp)
                ModelTextField(t, { v -> if (k < m.endnotes.size) { m.endnotes[k] = v; onChange() } }, Modifier.weight(1f).padding(start = 4.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = (9f * r.scale.safePt(8f)).coerceIn(13f, 96f).sp),
                    placeholder = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.endnote_hint), color = r.muted, fontSize = 13.sp) })
                androidx.compose.material3.IconButton(onClick = { m.removeEndnote(k + 1); onChange() }, modifier = Modifier.size(32.dp)) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.remove_endnote, k + 1), Modifier.size(16.dp), tint = ink)
                }
            }
        }
    }
}

/** A ruler across the top of the page: inch marks at the document's scale, margin zones shaded. Takes no touches. */
@Composable
fun DocRuler(pageWPt: Float, marginLPt: Float, marginRPt: Float, scale: Float, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val shade = MaterialTheme.colorScheme.surfaceVariant
    val inch = androidx.compose.runtime.remember { usesInches() }
    androidx.compose.foundation.Canvas(modifier.height(22.dp).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        // Page values from a file: bound them, and cap the mark loop.
        val pageW = pageWPt.safePt(4320f)
        val marginL = marginLPt.safePt(4320f)
        val marginR = marginRPt.safePt(4320f)
        val pxPerPt = scale.safePt(8f) * density
        drawRect(shade, size = androidx.compose.ui.geometry.Size(marginL * pxPerPt, size.height))
        drawRect(shade, topLeft = androidx.compose.ui.geometry.Offset((pageW - marginR) * pxPerPt, 0f),
            size = androidx.compose.ui.geometry.Size(marginR * pxPerPt, size.height))
        // Half-inch marks where people measure in inches, half-centimetre marks elsewhere (as the page setup's unit).
        val stepPt = if (inch) 36f else 14.1732f
        var half = 0
        while (half * stepPt <= pageW && half < 400) {
            val x = half * stepPt * pxPerPt
            val tall = half % 2 == 0
            drawLine(ink, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x, size.height - if (tall) 12f else 7f), strokeWidth = 1f)
            half++
        }
    }
}

/** Faint half-inch gridlines over the page, as Word's gridlines view. Takes no touches. */
@Composable
fun DocGridlines(scale: Float, modifier: Modifier = Modifier) {
    val line = (if (LocalDocRender.current.mode == 2) MaterialTheme.colorScheme else `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current).outlineVariant.copy(alpha = 0.55f)
    androidx.compose.foundation.Canvas(modifier) {
        val step = 36f * scale.safePt(8f) * density
        if (step < 8f) return@Canvas
        var x = step
        while (x < size.width) { drawLine(line, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 1f); x += step }
        var y = step
        while (y < size.height) { drawLine(line, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f); y += step }
    }
}
