package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.NRect
import `in`.visheshraghuvanshi.voffice.core.PageChars
import `in`.visheshraghuvanshi.voffice.core.PdfMarkup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Selected text on one page: the word under the long press ([anchor]) joined with the character under the finger now ([focus]). */
class TextSel(val page: Int, val chars: PageChars, val anchor: IntRange, val focus: Int) {
    val range: IntRange get() = if (focus < 0) anchor else minOf(anchor.first, focus)..maxOf(anchor.last, focus)
    val text: String get() = chars.text(range)
    val boxes: List<NRect> get() = chars.lineBoxes(range)
}

/**
 * Text selection in the PDF viewer. A long press selects the word under the finger and a drag extends the selection, on the
 * page where the press started. The characters of a page are read from the Rust core the first time ([load]) and kept until the
 * file changes; [onNoText] runs when the page has no text layer (for example a scan that was not recognised).
 */
class TextSelection(private val scope: CoroutineScope, private val zoom: ZoomState, private val load: suspend (Int) -> PageChars?, private val onNoText: () -> Unit) {
    var sel by mutableStateOf<TextSel?>(null)
        private set
    private val cache = HashMap<Int, PageChars>()
    private var press: Triple<Int, Float, Float>? = null
    private var last: Pair<Float, Float>? = null

    fun start(page: Int, x: Float, y: Float) {
        zoom.selecting = true
        press = Triple(page, x, y); last = x to y
        val c = cache[page]
        if (c != null) { pick(page, c); return }
        scope.launch {
            val loaded = load(page) ?: return@launch
            cache[page] = loaded
            if (press?.first == page) pick(page, loaded)
        }
    }

    fun drag(page: Int, x: Float, y: Float) {
        if (press?.first != page) return
        last = x to y
        val s = sel ?: return
        if (s.page != page) return
        val f = s.chars.nearest(x, y)
        if (f >= 0 && f != s.focus) sel = TextSel(page, s.chars, s.anchor, f)
    }

    fun end() { zoom.selecting = false }

    fun clear() { sel = null; press = null; zoom.selecting = false; menu = null }

    /** The page and the point (0..1 of the page) where a right-click opened the menu, or null. */
    var menu by mutableStateOf<Triple<Int, Float, Float>?>(null)

    /** What a mark does (set by the viewer, which owns the file): highlight, underline or strike through the selection. */
    var onMark: (kind: String, rgb: Int) -> Unit = { _, _ -> }

    /** Adds a comment at a point of a page (set by the viewer); null where the file cannot be changed. */
    var onComment: ((page: Int, x: Float, y: Float) -> Unit)? = null

    fun openMenu(page: Int, x: Float, y: Float) { menu = Triple(page, x, y) }

    /** Selects all the text of [page]. */
    fun selectAll(page: Int) {
        val c = cache[page]
        if (c != null) { all(page, c); return }
        scope.launch {
            val loaded = load(page) ?: return@launch
            cache[page] = loaded
            all(page, loaded)
        }
    }

    private fun all(page: Int, c: PageChars) {
        if (c.size == 0 || (0 until c.size).none { c.boxes[it] != null }) { onNoText(); return }
        sel = TextSel(page, c, 0 until c.size, -1)
    }

    /** Copies the selected text to the clipboard and clears the selection. */
    fun copy(ctx: android.content.Context) { copyText(ctx, sel?.text.orEmpty()); clear() }

    private fun pick(page: Int, c: PageChars) {
        val p = press ?: return
        val i = c.nearest(p.second, p.third)
        if (i < 0) { press = null; zoom.selecting = false; onNoText(); return }
        val word = c.wordAt(i)
        val (lx, ly) = last ?: (p.second to p.third)
        val f = c.nearest(lx, ly)
        sel = TextSel(page, c, word, if (f in word) -1 else f)
    }
}

/** Draws the text markup annotations of a page as a reader expects them: highlights under the text, lines under or through it. */
fun DrawScope.drawMarkups(list: List<PdfMarkup>) {
    for (m in list) {
        val c = Color(0xFF000000.toInt() or (m.rgb and 0xFFFFFF))
        for (b in m.boxes) {
            val l = b.l * size.width; val t = b.t * size.height; val r = b.r * size.width; val bt = b.b * size.height
            val h = bt - t
            val w = maxOf(h * 0.07f, 1.2f)
            when (m.kind) {
                "Highlight" -> drawRect(c.copy(alpha = 0.45f), Offset(l, t), Size(r - l, h), blendMode = BlendMode.Multiply)
                "Underline" -> drawLine(c, Offset(l, bt - h * 0.06f), Offset(r, bt - h * 0.06f), w)
                "StrikeOut" -> drawLine(c, Offset(l, t + h / 2), Offset(r, t + h / 2), w)
                else -> { // Squiggly: a wave along the bottom of the line
                    val step = maxOf(h / 4f, 2f); val y0 = bt - step
                    val p = Path().apply {
                        moveTo(l, y0); var x = l; var up = true
                        while (x < r) { x = minOf(x + step, r); lineTo(x, if (up) y0 - step / 2 else y0); up = !up }
                    }
                    drawPath(p, c, style = Stroke(w))
                }
            }
        }
    }
}

/** The selection's own colour, drawn over the page while the user selects. */
fun DrawScope.drawSelection(boxes: List<NRect>, color: Color) {
    for (b in boxes) drawRect(color, Offset(b.l * size.width, b.t * size.height), Size((b.r - b.l) * size.width, (b.b - b.t) * size.height))
}

const val HIGHLIGHT_RGB = 0xFFD54F
const val UNDERLINE_RGB = 0x1E88E5
const val STRIKE_RGB = 0xE53935

/** Actions for selected text: copy it, select the whole page, or mark it with a highlight, an underline or a line through it. */
@Composable
fun TextSelectionBar(selection: TextSelection, onMark: (kind: String, rgb: Int) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val label = stringResource(R.string.select_text_actions)
    HorizontalFloatingToolbar(expanded = true, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
        modifier = modifier.semantics { contentDescription = label }) {
        ExIconButton(onClick = { selection.copy(ctx) }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy)) }
        ExIconButton(onClick = { selection.sel?.let { selection.selectAll(it.page) } }) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.select_all)) }
        ExIconButton(onClick = { onMark("Highlight", HIGHLIGHT_RGB) }) { Icon(Icons.Rounded.BorderColor, stringResource(R.string.highlight)) }
        ExIconButton(onClick = { onMark("Underline", UNDERLINE_RGB) }) { Icon(Icons.Rounded.FormatUnderlined, stringResource(R.string.underline)) }
        ExIconButton(onClick = { onMark("StrikeOut", STRIKE_RGB) }) { Icon(Icons.Rounded.FormatStrikethrough, stringResource(R.string.strikethrough)) }
        ExIconButton(onClick = { selection.clear() }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_selection)) }
    }
}

/**
 * The menu that a right-click on a page opens (at the pointer): the same actions as the toolbar for selected text, and with
 * nothing selected, select all the text of the page or add a comment where the click was.
 */
@Composable
fun TextSelectionMenu(selection: TextSelection, page: Int) {
    val ctx = LocalContext.current
    val at = selection.menu?.takeIf { it.first == page } ?: return
    val has = selection.sel?.page == page
    fun done() { selection.menu = null }
    androidx.compose.material3.DropdownMenu(expanded = true, onDismissRequest = ::done) {
        if (has) {
            MenuRow(R.string.copy, Icons.Rounded.ContentCopy) { done(); selection.copy(ctx) }
            MenuRow(R.string.highlight, Icons.Rounded.BorderColor) { done(); selection.onMark("Highlight", HIGHLIGHT_RGB) }
            MenuRow(R.string.underline, Icons.Rounded.FormatUnderlined) { done(); selection.onMark("Underline", UNDERLINE_RGB) }
            MenuRow(R.string.strikethrough, Icons.Rounded.FormatStrikethrough) { done(); selection.onMark("StrikeOut", STRIKE_RGB) }
        }
        MenuRow(R.string.select_all, Icons.Rounded.SelectAll) { done(); selection.selectAll(page) }
        selection.onComment?.let { add ->
            // At the start of the selection, or where the click was.
            val b = selection.sel?.takeIf { has }?.boxes?.firstOrNull()
            MenuRow(R.string.add_comment, Icons.Rounded.AddComment) { done(); add(page, b?.l ?: at.second, b?.t ?: at.third) }
        }
        if (has) MenuRow(R.string.clear_selection, Icons.Rounded.Close) { done(); selection.clear() }
    }
}

/** One row of a context menu: an icon and a label. */
@Composable
fun MenuRow(@androidx.annotation.StringRes text: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
    androidx.compose.material3.DropdownMenuItem(text = { androidx.compose.material3.Text(stringResource(text)) }, leadingIcon = { Icon(icon, null) },
        enabled = enabled, onClick = onClick)
