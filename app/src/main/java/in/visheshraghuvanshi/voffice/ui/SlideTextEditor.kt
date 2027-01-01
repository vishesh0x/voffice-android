package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.text.LineBreaker
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.office.DeckDoc
import `in`.visheshraghuvanshi.voffice.office.LineFmt
import `in`.visheshraghuvanshi.voffice.office.Lists
import `in`.visheshraghuvanshi.voffice.office.SCellAt
import `in`.visheshraghuvanshi.voffice.office.SGrid
import `in`.visheshraghuvanshi.voffice.office.SLine
import `in`.visheshraghuvanshi.voffice.office.SObject
import `in`.visheshraghuvanshi.voffice.office.SShape
import `in`.visheshraghuvanshi.voffice.office.STyped
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.SlideTable
import `in`.visheshraghuvanshi.voffice.office.SlideText
import `in`.visheshraghuvanshi.voffice.office.textOnDark
import kotlin.math.roundToInt

/**
 * The text that is open for typing on the slide. The words and their looks live in the core ([DeckDoc.setShapeText]): each key
 * goes there, and what comes back is what the slide shows. [edit] runs a change with its undo step (true: typing).
 */
class SlideTextEdit(private val edit: (Boolean, (DeckDoc) -> Unit) -> Unit) {
    /** The open object, the place of its shape in the shapes of the slide, and that shape as it is now. */
    var id by mutableStateOf<Int?>(null); private set
    var shape by mutableIntStateOf(-1); private set
    var now by mutableStateOf<SShape?>(null); private set
    /** The slide without the words of the open shape, which the text field shows. */
    var backing by mutableStateOf<SlideM?>(null); private set
    /** The look at the caret or of the selection, for the buttons. */
    var look by mutableStateOf<SLine?>(null); private set
    /** Counts the openings: each one puts the caret where the tap was ([tap], in fractions of the slide). */
    var opened by mutableIntStateOf(0); private set
    var tap: Offset? = null; private set
    /** Where the caret is on the slide, in pixels of the slide: the stage keeps it in view. */
    var caret by mutableStateOf<Rect?>(null); internal set

    /** The cell of the table that is open; null: the text of a shape. */
    var cell by mutableStateOf<SCellAt?>(null); private set
    /** Pixels for a point of the slide on the screen: the measures of a text depend on it a little. */
    internal var k = 1f
    /** What each cell of the table needs for its text, and the heights of its rows, in points. */
    private var needs: List<List<Float>> = emptyList()
    private var heights: List<Float> = emptyList()
    /** The open cell was changed: the file gets the new heights of the rows when it closes. */
    private var changed = false
    /** How large the text of a box that grows with it is now, in points. */
    private var size: Pair<Float, Float>? = null

    private var doc: DeckDoc? = null
    private var slide = 0
    private var seen = -1
    private var from = 0
    private var to = 0
    /** A look chosen with no letters selected: the next letters get it. */
    private var next: LineFmt? = null
    /** A text box that was made for this typing: it goes away when it stays empty. */
    private var fresh = false

    val isOpen: Boolean get() = id != null

    /** Opens the text of object [o]; false when it takes no words. */
    fun open(d: DeckDoc, slide: Int, o: Int, at: Offset? = null, fresh: Boolean = false): Boolean {
        if (id != null && id != o) close()
        val key = d.objects(slide).firstOrNull { it.id == o }?.key
        d.deck().slides.getOrNull(slide)?.shapes?.indexOfFirst { it.grid != null && it.key != null && it.key == key }?.takeIf { it >= 0 }?.let { return openCell(d, slide, o, it, at) }
        val k = d.openText(slide, o, at?.x, at?.y) ?: return false
        doc = d; this.slide = slide; shape = k; tap = at; next = null; this.fresh = fresh || (this.fresh && id == o)
        read(d)
        if (now == null) { close(); return false }
        id = o
        val end = if (at == null) SlideText.words(now!!.lines, true).length else 0
        from = end; to = end; see()
        opened++
        return true
    }

    /** Opens the cell of the table [shape] at a point of the slide, the first one without a point, or the cell [to]. */
    private fun openCell(d: DeckDoc, slide: Int, o: Int, shape: Int, at: Offset?, to: SCellAt? = null): Boolean {
        close()
        val deck = d.deck(); val sh = deck.slides[slide].shapes[shape]; val g = sh.grid ?: return false
        val c = to ?: if (at == null) SCellAt(0, 0) else d.cellAt(slide, shape, SlideTable.heights(g, k), (at.x - sh.x) * deck.wPt, (at.y - sh.y) * deck.hPt) ?: return false
        if (!d.openCell(slide, shape, c)) return false
        doc = d; this.slide = slide; this.shape = shape; cell = c; tap = at; next = null; fresh = false; changed = false
        read(d)
        if (now == null) { close(); return false }
        id = o
        val end = if (at == null) SlideText.words(now!!.lines, true).length else 0
        from = end; this.to = end; see()
        opened++
        return true
    }

    /** The cell of the table [o] at a point of the slide has words. */
    fun cellWords(d: DeckDoc, slide: Int, o: SObject, at: Offset): Boolean {
        val deck = d.deck(); val i = deck.slides[slide].shapes.indexOfFirst { it.grid != null && it.key == o.key }; val sh = deck.slides[slide].shapes.getOrNull(i) ?: return false
        val c = d.cellAt(slide, i, SlideTable.heights(sh.grid!!, k), (at.x - sh.x) * deck.wPt, (at.y - sh.y) * deck.hPt) ?: return false
        return sh.grid!!.cells[c.row][c.col].lines.any { it.words.isNotBlank() }
    }

    /** Goes to the next cell of the table, or to the one before. At the ends it stays. */
    fun nextCell(forward: Boolean) {
        val d = doc ?: return; val o = id ?: return; val c = cell ?: return; val at = shape
        d.nextCell(slide, at, c, forward)?.let { openCell(d, slide, o, at, null, it) }
    }

    fun close() {
        val d = doc; val o = id
        val at = shape; val rows = heights.takeIf { cell != null && changed && d != null }
        cell = null; needs = emptyList(); heights = emptyList(); changed = false; size = null
        val drop = fresh && d != null && o != null && now?.lines?.all { it.words.isBlank() } == true
        id = null; shape = -1; now = null; backing = null; look = null; caret = null; next = null; fresh = false; doc = null
        if (drop) edit(true) { it.removeObject(slide, o) }
        // The table and its frame have the heights in the file that they have on the screen.
        val was = d?.deck()?.slides?.getOrNull(slide)?.shapes?.getOrNull(at)?.grid?.rows
        if (rows != null && was != null && rows.indices.any { rows[it] > (was.getOrNull(it) ?: 0f) + 0.1f }) edit(true) { it.fitRows(slide, at, rows) }
    }

    /** Reads the open shape and the rest of the slide. After a typed letter only the shape is new ([typed]). */
    private fun read(d: DeckDoc) {
        val sh = d.shape(slide, shape)
        seen = d.version
        val c = cell; val deck = d.deck(); val s = deck.slides.getOrNull(slide)
        if (c != null) {
            val g = sh?.grid
            if (g == null || c.row >= g.cells.size || c.col >= g.cells[c.row].size) { now = null; return }
            needs = SlideTable.needs(g, k); heights = SlideTable.heights(g, needs)
            now = SlideTable.cell(sh, c, heights, deck.wPt, deck.hPt)?.takeIf { it.lines.isNotEmpty() }
        } else {
            now = sh?.takeIf { it.lines.isNotEmpty() }
            size = now?.let { sizeOf(it, deck) }
        }
        if (now == null || s == null) return
        back(s, null)
    }

    /** The slide [s] without the open words; [table]: the open table as it is now. */
    private fun back(s: SlideM, table: SShape?) {
        val c = cell
        backing = SlideM(s.shapes.mapIndexed { i, x -> if (i != shape) x else if (c == null) x.without() else x.without((table ?: x).grid?.let { SlideTable.without(it, c, heights) }) }, s.bg, s.notes, s.transition, s.hidden)
    }

    /** How large the text of a box that grows with it is, in points, with the space around it; null for another box. */
    private fun sizeOf(sh: SShape, deck: Deck): Pair<Float, Float>? {
        if (sh.textFit != 2) return null
        val laid = SlideText.lay(sh, sh.w * deck.wPt * k, sh.h * deck.hPt * k, k, false, forEdit = true) ?: return null
        val ins = sh.insets.takeIf { it.size == 4 } ?: listOf(7.2f, 3.6f, 7.2f, 3.6f)
        return Pair((0 until laid.layout.lineCount).maxOf { laid.layout.getLineMax(it) } / k + ins[0] + ins[2], laid.layout.height / k + ins[1] + ins[3])
    }

    /** Makes the open box as large as its text, after a change of it. */
    private fun fit(d: DeckDoc, sh: SShape): Boolean {
        val was = size ?: return false; val now = sizeOf(sh, d.deck()) ?: return false
        size = now
        return was != now && d.fitText(slide, shape, was.first, was.second, now.first, now.second)
    }

    /** The version of the deck that the typing made: the screen can draw its small pictures of the slides a little later. */
    fun typedVersion(): Int? = seen.takeIf { isOpen }

    /** Follows a change from elsewhere: an undo, another size, another tool. Closes when the text is not there any more. */
    fun follow(d: DeckDoc?, slide: Int) {
        val o = id ?: return
        if (d == null || slide != this.slide) { fresh = false; changed = false; close(); return }
        if (d === doc && d.version == seen) return
        val key = now?.key
        doc = d; read(d)
        if (now == null || now?.key != key || d.objects(slide).none { it.id == o }) { fresh = false; changed = false; close(); return }
        val n = SlideText.words(now!!.lines, true).length
        from = from.coerceAtMost(n); to = to.coerceAtMost(n); see()
    }

    private fun see() {
        val l = doc?.lookAt(slide, shape, from, to, cell)
        look = l?.let { a -> next?.let { f -> SLine(a.text, f.sizePt ?: a.sizePt, f.bold ?: a.bold, a.bullet, f.color ?: a.color, a.ref, f.italic ?: a.italic, a.align, a.level, a.bulletChar,
            f.underline ?: a.underline, a.prefix, f.font ?: a.font, a.spacing, a.spaceBefore, a.spaceAfter, list = a.list, para = a.para) } ?: a }
    }

    fun select(a: Int, b: Int) {
        val x = minOf(a, b); val y = maxOf(a, b)
        if (x == from && y == to) return
        from = x; to = y; next = null; see()
    }

    /** The text field holds [text] now. [caret] is the end of the change, [was] the caret before it. */
    fun typed(text: String, caret: Int, was: Int, added: Int) {
        val o = id ?: return
        val f = next.takeIf { added > 0 }
        var made: STyped? = null
        val c = cell; var larger = false
        edit(true) { d ->
            made = d.typeText(slide, shape, text, caret, was, c)
            if (f != null) { d.formatShapeText(slide, shape, caret - added, caret, f, c); made = d.shape(slide, shape)?.let { STyped(it, d.lookAt(slide, shape, caret, caret, c)) } }
            larger = made?.let { fit(d, it.shape) } == true
        }
        val d = doc ?: return
        changed = true
        if (c != null) { typedCell(d, c, made, caret); return }
        if (larger) { read(d); from = caret; to = caret; next = null; look = made?.look; return }
        val place = now?.place
        now = made?.shape?.takeIf { it.lines.isNotEmpty() }; seen = d.version
        if (now == null) { id = o; close(); return }
        if (place != now?.place) read(d)   // a place that got its first word is not empty any more
        from = caret; to = caret; next = null; look = made?.look
    }

    /** A letter in a cell: only that cell is measured again, and the slide is drawn again only when a row has another height. */
    private fun typedCell(d: DeckDoc, c: SCellAt, made: STyped?, caret: Int) {
        seen = d.version
        val deck = d.deck(); val sh = made?.shape; val g = sh?.grid
        if (g == null || g.cells.size != needs.size) { read(d); if (now == null) close(); return }
        needs = needs.mapIndexed { r, row -> if (r != c.row) row else row.mapIndexed { i, n -> if (i == c.col) SlideTable.need(g, c, k) else n } }
        val rows = SlideTable.heights(g, needs); val moved = rows != heights; heights = rows
        now = SlideTable.cell(sh, c, rows, deck.wPt, deck.hPt)
        if (moved) backing?.let { back(it, sh) }
        from = caret; to = caret; next = null; look = made.look
    }

    /** Gives the selected letters a look; with none selected, the word at the caret, or the letters that are typed next. */
    fun format(f: LineFmt) {
        if (id == null) return
        val letters = f.bold != null || f.italic != null || f.underline != null || f.sizePt != null || f.color != null || f.font != null
        val text = now?.let { SlideText.words(it.lines, true) }.orEmpty()
        val inWord = from > 0 && from < text.length && text[from - 1].isLetterOrDigit() && text[from].isLetterOrDigit()
        val lineStart = text.lastIndexOf('\n', from - 1) + 1
        val emptyLine = lineStart == from && (from == text.length || text[from] == '\n')
        if (letters && from == to && !inWord && !emptyLine) {
            val n = next ?: LineFmt()
            next = n.copy(bold = f.bold ?: n.bold, italic = f.italic ?: n.italic, underline = f.underline ?: n.underline, sizePt = f.sizePt ?: n.sizePt, color = f.color ?: n.color, font = f.font ?: n.font)
            see(); return
        }
        edit(false) { d -> d.formatShapeText(slide, shape, from, to, f, cell); if (size != null) d.shape(slide, shape)?.let { fit(d, it) } }
        changed = true
        doc?.let { follow(it, slide) }
        see()
    }

    /** Backspace before the first letter: a list item goes out of its list. */
    internal fun backAtStart(): Boolean { if ((look?.list ?: 0) == Lists.NONE) return false; format(LineFmt(list = Lists.NONE)); return true }
}

/** The same shape with no words. */
private fun SShape.without(grid: SGrid? = null): SShape = SShape(x, y, w, h, emptyList(), fill, image, center, geom, anchor, line, table, chart, rotation, tableFill, look).also {
    it.key = key; it.build = build; it.effect = effect; it.flipH = flipH; it.flipV = flipV; it.adj = adj; it.head = head; it.tail = tail; it.lineW = lineW; it.name = name
    it.crop = crop; it.opacity = opacity; it.textFit = textFit; it.insets = insets; it.wrap = wrap; it.textTurn = textTurn; it.blockCenter = blockCenter; it.place = place; it.prompt = prompt; it.grid = grid
    it.tile = tile; it.recolor = recolor; it.textBox = textBox
}

/** The system's text field, with the look of the slide. */
@SuppressLint("AppCompatCustomView", "ViewConstructor")
internal class SlideEditText(ctx: Context) : EditText(ctx) {
    var onEdit: (text: String, caret: Int, was: Int, added: Int) -> Unit = { _, _, _, _ -> }
    var onSelect: (Int, Int) -> Unit = { _, _ -> }
    var onBackAtStart: () -> Boolean = { false }
    var onUndo: (redo: Boolean) -> Unit = {}
    var onKey: (KeyEvent) -> Boolean = { false }
    /** False while the field fills itself, and before it is made: the constructor of the system calls onSelectionChanged. */
    private var live = false
    private var shownShape: SShape? = null
    private var shownK = 0f

    init {
        background = null; setPadding(0, 0, 0, 0); includeFontPadding = false; gravity = Gravity.TOP or Gravity.START
        minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_NONE
        setLineSpacing(0f, 1f); breakStrategy = LineBreaker.BREAK_STRATEGY_SIMPLE; hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE; isFallbackLineSpacing = true
        addTextChangedListener(object : TextWatcher {
            var was = 0; var end = 0; var added = 0
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) { was = selectionEnd.coerceAtLeast(0) }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) { end = start + count; added = (count - before).coerceAtLeast(0) }
            override fun afterTextChanged(s: Editable) { if (live) onEdit(s.toString(), end, was, added) }
        })
        live = true
    }

    /** Shows the lines of [sh] with [k] pixels for a point. Letters that are the same stay, so the keyboard keeps its word. */
    fun show(sh: SShape, k: Float, dark: Boolean) {
        if (sh === shownShape && k == shownK) return
        shownShape = sh; shownK = k
        val words = SlideText.words(sh.lines, true); val t = text
        live = false
        try {
            if (t.toString() != words) { val at = selectionEnd.coerceIn(0, words.length); t.replace(0, t.length, words); setSelection(at) }
            val last = sh.lines.last()
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, (last.sizePt * k).coerceAtLeast(2f))
            typeface = SlideText.face(last.font, last.bold, last.italic)   // an empty last row has the height of this font
            SlideText.look(t, sh, sh.lines, k, dark)
        } finally { live = true }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) { super.onSelectionChanged(selStart, selEnd); if (live) onSelect(selStart, selEnd) }

    override fun onCreateInputConnection(info: EditorInfo): InputConnection? = super.onCreateInputConnection(info)?.let { c ->
        object : InputConnectionWrapper(c, true) {
            override fun deleteSurroundingText(before: Int, after: Int): Boolean {
                if (before > 0 && selectionStart == 0 && selectionEnd == 0 && onBackAtStart()) return true
                return super.deleteSurroundingText(before, after)
            }
        }
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (onKey(e)) return true
        if (code == KeyEvent.KEYCODE_DEL && selectionStart == 0 && selectionEnd == 0 && onBackAtStart()) return true
        return super.onKeyDown(code, e)
    }

    /** Undo is that of the deck, and pasted words take the look of the place. */
    override fun onTextContextMenuItem(item: Int): Boolean = when (item) {
        android.R.id.undo -> { onUndo(false); true }
        android.R.id.redo -> { onUndo(true); true }
        android.R.id.paste -> super.onTextContextMenuItem(android.R.id.pasteAsPlainText)
        else -> super.onTextContextMenuItem(item)
    }
}

/** The widest text field in pixels (Compose measures at most 262,142). */
private const val MAX_LINE_PX = 250_000

/**
 * The text field over the open shape. The slide is [wPx] x [hPx] pixels and [wPt] points wide. It lays its words out as the
 * slide does, so they stay where they were. A text that is one of [samples] opens with all its words selected.
 */
@Composable
internal fun SlideTextField(state: SlideTextEdit, bg: Int?, wPx: Float, hPx: Float, wPt: Float, ink: Int, samples: List<String> = emptyList(), undo: (Boolean) -> Unit) {
    val sh = state.now ?: return
    val bw = sh.w * wPx; val bh = sh.h * hPx; val dark = textOnDark(sh, bg)
    val laid = remember(sh, wPx, hPx) { SlideText.lay(sh, bw, bh, wPx / wPt, dark, forEdit = true) } ?: return
    val density = LocalDensity.current
    // Where the text field stands in the box, and the field itself.
    val at = remember { arrayOf(Offset.Zero) }
    val view = remember { arrayOfNulls<SlideEditText>(1) }
    fun caret() {
        val v = view[0] ?: return; val lay = v.layout ?: return
        val end = v.selectionEnd.coerceIn(0, v.text.length); val row = lay.getLineForOffset(end)
        val x = sh.x * wPx + at[0].x + lay.getPrimaryHorizontal(end); val y = sh.y * hPx + at[0].y
        state.caret = Rect(x, y + lay.getLineTop(row), x + 1f, y + lay.getLineBottom(row))
    }
    Box(Modifier.offset { IntOffset((sh.x * wPx).roundToInt(), (sh.y * hPx).roundToInt()) }
        .size(with(density) { bw.coerceAtMost(MAX_BOX_PX).toDp() }, with(density) { bh.coerceAtMost(MAX_BOX_PX).toDp() }).graphicsLayer { rotationZ = sh.rotation + laid.turn }) {
        Layout(content = {
            key(state.id, state.shape, state.cell) {
                AndroidView(factory = { ctx ->
                    SlideEditText(ctx).apply {
                        view[0] = this
                        highlightColor = (ink and 0xFFFFFF) or 0x55000000
                        setTextCursorDrawable(GradientDrawable().apply { setColor(ink); setSize(with(density) { 2.dp.roundToPx() }, 0) })
                        isFocusableInTouchMode = true
                    }
                }, Modifier.testTag("slide-text"), update = { v ->
                    v.onEdit = { t, c, w, n ->
                        state.typed(t, c, w, n)
                        // The core made another text of it (Enter in an empty list item): show that at once.
                        state.now?.let { s -> if (SlideText.words(s.lines, true) != t) v.show(s, laid.k, dark) }
                    }
                    v.onSelect = { a, b -> state.select(a, b); v.post { quietly { caret() } } }
                    v.onBackAtStart = { state.backAtStart() }
                    v.onUndo = undo
                    v.onKey = { e -> formatKey(e, state) }
                    val justify = if (laid.justify) android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD else android.graphics.text.LineBreaker.JUSTIFICATION_MODE_NONE
                    if (v.justificationMode != justify) v.justificationMode = justify
                    v.show(sh, laid.k, dark)
                })
            }
        }) { parts, _ ->
            val wide = laid.width.coerceAtMost(MAX_LINE_PX)   // a line with no wrap can be wider than one box on the screen can be
            val p = parts[0].measure(Constraints(minWidth = wide, maxWidth = wide))
            layout(bw.roundToInt(), bh.roundToInt()) {
                val x = (bw - laid.boxW) / 2f + laid.left
                val y = (bh - laid.boxH) / 2f + SlideText.top(sh, p.height.toFloat(), laid.boxW, laid.boxH, wPx / wPt)
                at[0] = Offset(x, y)
                p.place(x.roundToInt(), y.roundToInt())
            }
        }
    }
    LaunchedEffect(state.opened) {
        val v = view[0] ?: return@LaunchedEffect
        v.requestFocus()
        v.post { quietly {
            val t = state.tap
            if (v.text.toString() in samples) v.selectAll()
            else if (t == null) v.setSelection(v.text.length)
            else if (sh.rotation == 0f && laid.turn == 0f) v.setSelection(v.getOffsetForPosition(t.x * wPx - sh.x * wPx - at[0].x, t.y * hPx - sh.y * hPx - at[0].y).coerceIn(0, v.text.length))
            state.select(v.selectionStart, v.selectionEnd); caret()
            v.context.getSystemService(InputMethodManager::class.java)?.showSoftInput(v, 0)
        } }
    }
    LaunchedEffect(sh, wPx) { view[0]?.post { quietly { caret() } } }
}

/** Ctrl+B, I and U, and Escape. */
private fun formatKey(e: KeyEvent, state: SlideTextEdit): Boolean {
    val l = state.look
    return when {
        e.keyCode == KeyEvent.KEYCODE_ESCAPE -> { state.close(); true }
        e.keyCode == KeyEvent.KEYCODE_TAB && state.cell != null -> { state.nextCell(!e.isShiftPressed); true }
        !e.isCtrlPressed || e.isShiftPressed || l == null -> false
        e.keyCode == KeyEvent.KEYCODE_B -> { state.format(LineFmt(bold = !l.bold)); true }
        e.keyCode == KeyEvent.KEYCODE_I -> { state.format(LineFmt(italic = !l.italic)); true }
        e.keyCode == KeyEvent.KEYCODE_U -> { state.format(LineFmt(underline = !l.underline)); true }
        else -> false
    }
}
