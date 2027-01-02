package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A [Run] as the Rust core's record, and back (the run operations live in core_more.rs). */
internal fun Run.ffi() = documents.core.DocRun(text, b, i, u, size, color, font, strike, hl, va, link, rev, uStyle, spacing, smallCaps, doubleStrike, caps, hidden, off.toUByte(), asian)
internal fun documents.core.DocRun.kotlinRun() = Run(text, b, i, u, size, color, font, strike, hl, va, link, rev, uStyle, spacing, smallCaps, doubleStrike, caps, hidden, off.toInt(), asian)
internal fun List<Run>.ffi() = map { it.ffi() }
internal fun List<documents.core.DocRun>.kotlinRuns() = map { it.kotlinRun() }

enum class PStyle(val label: String) { BODY("Body"), TITLE("Title"), SUBTITLE("Subtitle"), H1("Heading 1"), H2("Heading 2"), H3("Heading 3"), H4("Heading 4"),
    BULLET("Bulleted list"), NUMBER("Numbered list"), QUOTE("Quote"), CODE("Code"),
    // Appended after CODE so the ordinals of the styles above (sent to the Rust core) never change.
    H5("Heading 5"), H6("Heading 6");
    val isHeading get() = outline > 0
    /** Outline level 1–6 for headings, 0 otherwise. */
    val outline get() = when (this) { H1 -> 1; H2 -> 2; H3 -> 3; H4 -> 4; H5 -> 5; H6 -> 6; else -> 0 }
    companion object {
        /** Styles in the order a style menu shows them (headings together, whatever the ordinals). */
        val menuOrder = listOf(BODY, TITLE, SUBTITLE, H1, H2, H3, H4, H5, H6, BULLET, NUMBER, QUOTE, CODE)
        fun heading(level: Int) = when (level) { 1 -> H1; 2 -> H2; 3 -> H3; 4 -> H4; 5 -> H5; else -> H6 }
    }
}

/**
 * A run of text with one format. [size] in points (0 = the paragraph style's), [color] ARGB (0 = the style's), [font] a family name
 * (null = the style's), [strike] strikethrough, [hl] a highlight (background) colour (0 = none), [va] vertical position
 * (0 normal, 1 superscript, 2 subscript), [link] a hyperlink target (a URL, or "#bookmark"), [rev] a tracked change: 1 inserted,
 * 2 deleted (still shown, struck through, until the change is accepted or rejected).
 */
data class Run(val text: String, val b: Boolean = false, val i: Boolean = false, val u: Boolean = false,
               val size: Float = 0f, val color: Int = 0, val font: String? = null, val strike: Boolean = false,
               val hl: Int = 0, val va: Int = 0, val link: String? = null, val rev: Int = 0,
               /** Underline style when [u]: 0 single, 1 double, 2 dotted, 3 wavy, 4 dashed. */
               val uStyle: Int = 0,
               /** Extra character spacing in points (negative condenses). */
               val spacing: Float = 0f,
               val smallCaps: Boolean = false,
               /** Two lines through the text (Word's double strikethrough). */
               val doubleStrike: Boolean = false,
               /** Shown in capitals; the text stays as typed. */
               val caps: Boolean = false,
               /** Hidden text: it stays in the file, does not show and does not print. */
               val hidden: Boolean = false,
               /** What the style of the paragraph gives and this text does not take: [NOT_BOLD], [NOT_ITALIC], [NOT_COLOR]. */
               val off: Int = 0,
               /** Small letters over the text, two lines in one, and other looks of Japanese and Chinese text. */
               val asian: documents.core.DocAsian? = null) {
    companion object { const val NOT_BOLD = 1; const val NOT_ITALIC = 2; const val NOT_COLOR = 4 }
    fun bold(look: Look) = b || look.bold && off and NOT_BOLD == 0
    fun italic(look: Look) = i || look.italic && off and NOT_ITALIC == 0
    fun sameFmt(o: Run) = b == o.b && i == o.i && u == o.u && size == o.size && color == o.color && font == o.font && strike == o.strike &&
        hl == o.hl && va == o.va && link == o.link && rev == o.rev && uStyle == o.uStyle && spacing == o.spacing && smallCaps == o.smallCaps &&
        doubleStrike == o.doubleStrike && caps == o.caps && hidden == o.hidden && off == o.off && asian == o.asian
    /** True when the run has any direct formatting (beyond its paragraph style), or is a tracked change. */
    val formatted get() = b || i || u || strike || size > 0f || color != 0 || font != null || hl != 0 || va != 0 || link != null || rev != 0 ||
        spacing != 0f || smallCaps || doubleStrike || caps || hidden || off != 0
    /** The same text with no direct formatting (a link, a tracked change and hidden text are kept: they are content, not looks). */
    fun plainFmt() = Run(text, link = link, rev = rev, hidden = hidden, asian = asian)
    fun has(attr: Int) = when (attr) { 0 -> b; 1 -> i; else -> u }
    fun with(attr: Int, v: Boolean) = when (attr) { 0 -> copy(b = v); 1 -> copy(i = v); else -> copy(u = v) }
}

/**
 * Run-level rich text operations (offsets are character positions in the paragraph text).
 * Implemented in the Rust core (`rust/core/src/core_more.rs`); [apply] stays here because it
 * takes a Kotlin lambda, over the Rust slice/norm.
 */
object Runs {
    fun plain(l: List<Run>) = documents.core.runsPlain(l.ffi())
    fun norm(l: List<Run>): List<Run> = documents.core.runsNorm(l.ffi()).kotlinRuns()
    fun slice(l: List<Run>, from: Int, to: Int): List<Run> = documents.core.runsSlice(l.ffi(), from, to).kotlinRuns()
    fun formatAt(l: List<Run>, pos: Int): Run = documents.core.runsFormatAt(l.ffi(), pos).kotlinRun()
    /** Applies a text change while keeping formatting: diff by common prefix/suffix. */
    fun edit(runs: List<Run>, new: String, pending: Run?): List<Run> =
        documents.core.runsEdit(runs.ffi(), new, pending?.ffi()).kotlinRuns()

    /**
     * The same change with Track Changes on: removed text is kept and marked deleted (text this author inserted is simply removed),
     * typed text is marked inserted. [new] is the text as the editor shows it (deleted text included); [selEnd] is where the cursor
     * was. Returns the runs and where the cursor goes: before the deleted text after Backspace, after it otherwise.
     */
    fun editTracked(runs: List<Run>, new: String, pending: Run?, selEnd: Int): Pair<List<Run>, Int> =
        documents.core.runsEditTracked(runs.ffi(), new, pending?.ffi(), selEnd).let { it.runs.kotlinRuns() to it.cursor }
    /** Runs with their tracked changes accepted (insertions kept, deletions gone) or rejected (the opposite). */
    fun resolve(runs: List<Run>, accept: Boolean): List<Run> = documents.core.runsResolve(runs.ffi(), accept).kotlinRuns()
    fun allHave(runs: List<Run>, from: Int, to: Int, attr: Int, look: Look? = null): Boolean = documents.core.runsAllHave(runs.ffi(), from, to, attr, look.gives())
    /** Applies [f] to the runs between [from] and [to]. */
    fun apply(runs: List<Run>, from: Int, to: Int, f: (Run) -> Run): List<Run> {
        val len = plain(runs).length
        return norm(slice(runs, 0, from) + slice(runs, from, to).map(f) + slice(runs, to, len))
    }
    /** Toggles bold(0)/italic(1)/underline(2) over a range. */
    fun toggle(runs: List<Run>, from: Int, to: Int, attr: Int, look: Look? = null): List<Run> =
        documents.core.runsToggle(runs.ffi(), from, to, attr, look.gives()).kotlinRuns()
    /** The format of the next letters with one of them switched. */
    fun toggle(run: Run, attr: Int, look: Look? = null): Run = documents.core.runToggle(run.ffi(), attr, look.gives()).kotlinRun()
    /** Bold and italic that the style of a paragraph gives by itself. */
    private fun Look?.gives(): UByte = ((if (this?.bold == true) Run.NOT_BOLD else 0) or (if (this?.italic == true) Run.NOT_ITALIC else 0)).toUByte()
}

/**
 * Find options shared by documents. The matching itself is in the Rust core (see
 * [DocModel.matches]); this only builds the platform [Regex] for callers that highlight with it.
 */
object Find {
    /** The pattern for [find] (literal text); whole words means no letter, digit or underscore touches it (works for any script). */
    fun regex(find: String, matchCase: Boolean, wholeWords: Boolean): Regex? {
        if (find.isEmpty()) return null
        val body = Regex.escape(find).let { if (wholeWords) "(?<![\\p{L}\\p{M}\\p{N}_])$it(?![\\p{L}\\p{M}\\p{N}_])" else it }
        return if (matchCase) Regex(body) else Regex(body, setOf(RegexOption.IGNORE_CASE))
    }
}

/** Word's Change Case. Every mode keeps the text's length, so formatting stays on the same characters.
 *  Implemented in the Rust core (`rust/core/src/core_more.rs`). */
enum class TextCase { SENTENCE, LOWER, UPPER, TITLE, TOGGLE;
    fun apply(t: String): String = documents.core.textCaseApply(t, ordinal)
    companion object {
        /** Changes the case of [from] until [to] in [runs]; each character keeps its own format. */
        fun change(runs: List<Run>, from: Int, to: Int, case: TextCase): List<Run> =
            documents.core.textCaseChange(runs.ffi(), from, to, case.ordinal).kotlinRuns()
        /** The word around [pos] (for Change Case with nothing selected). */
        fun wordAt(text: String, pos: Int): IntRange =
            documents.core.textCaseWordAt(text, pos).let { it[0] until it[1] }
    }
}

/** A picture block in a document. [frac] is its width as a fraction of the text width. */
class ImageBlock(val bytes: ByteArray, val ext: String, val wPx: Int, val hPx: Int, frac: Float = 0.6f,
                 cropL: Float = 0f, cropT: Float = 0f, cropR: Float = 0f, cropB: Float = 0f, rotation: Int = 0, wrap: Int = 0,
                 /** Made smaller, or into another type, to show it: a save writes the picture of the file. */ val smaller: Boolean = false) {
    // File values can be NaN or infinite (a crop of "NaN%"): coerceIn alone keeps NaN.
    var frac by mutableStateOf(if (frac.isFinite()) frac.coerceIn(0.01f, 1f) else 0.6f)
    /** Cropped-away fraction of each side (0 = none, at most 0.9 in all per axis). */
    var cropL by mutableStateOf(if (cropL.isFinite()) cropL.coerceIn(0f, 0.9f) else 0f)
    var cropT by mutableStateOf(if (cropT.isFinite()) cropT.coerceIn(0f, 0.9f) else 0f)
    var cropR by mutableStateOf(if (cropR.isFinite()) cropR.coerceIn(0f, 0.9f) else 0f)
    var cropB by mutableStateOf(if (cropB.isFinite()) cropB.coerceIn(0f, 0.9f) else 0f)
    /** Rotation in degrees clockwise (0, 90, 180, 270 in the UI; files may hold any angle). */
    var rotation by mutableStateOf(((rotation % 360) + 360) % 360)
    /** Text wrap: 0 inline with text, 1 float left (text right), 2 float right, 3 behind text, 4 in front of text. */
    var wrap by mutableStateOf(wrap.coerceIn(0, 4))
    val cropped get() = cropL > 0f || cropT > 0f || cropR > 0f || cropB > 0f
    /** Displayed aspect (width/height) after cropping; a quarter turn swaps it. */
    val aspect: Float get() {
        val keepW = (1f - cropL - cropR).let { if (it.isFinite()) it.coerceAtLeast(0.1f) else 1f }
        val keepH = (1f - cropT - cropB).let { if (it.isFinite()) it.coerceAtLeast(0.1f) else 1f }
        val a = (wPx.coerceAtLeast(1) * keepW) / (hPx.coerceAtLeast(1) * keepH)
        val safe = if (a.isFinite() && a > 0f) a else 1f
        return if (rotation % 180 == 90) 1f / safe else safe
    }
    companion object {
        /**
         * Keeps PNG / JPEG of at most [maxSide] pixels as they are; anything else (other formats, larger pictures) is re-encoded by the
         * platform's [Pictures.codec]. Null when unreadable.
         */
        fun from(raw: ByteArray, frac: Float = 0.6f, maxSide: Int = 1600): ImageBlock? {
            val (w, h) = Picture.sizeOf(raw) ?: return Pictures.codec?.shrink(raw, maxSide)?.let { ImageBlock(it.bytes, it.ext, it.w, it.h, frac, smaller = true) }
            val type = Picture.typeOf(raw)
            if ((type == "png" || type == "jpeg") && maxOf(w, h) <= maxSide) return ImageBlock(raw, type, w, h, frac)
            return Pictures.codec?.shrink(raw, maxSide)?.let { ImageBlock(it.bytes, it.ext, it.w, it.h, frac, smaller = true) }
        }
    }
}

/**
 * A simple table of text cells. [borders]: whether the file draws its grid lines (layout tables such as résumé columns do not).
 * [widths]: relative column widths from the file, null for equal columns.
 */
class TableData(rows: List<List<String>>, borders: Boolean = true, widths: List<Float>? = null) {
    val cells = mutableStateListOf<SnapshotStateList<String>>().also { l -> rows.forEach { r -> l.add(mutableStateListOf<String>().also { it.addAll(r) }) } }
    var borders by mutableStateOf(borders)
    /** Merged cells: top-left cell key ([richKey]) to (rowSpan, colSpan); covered cells hold no text of their own. */
    val spans = HashMap<Int, Pair<Int, Int>>()
    /** Cell shading (ARGB) by [richKey]; absent = none. */
    val shading = HashMap<Int, Int>()
    /** Cell text direction by [richKey]: 1 bottom-to-top, 2 top-to-bottom; absent = horizontal. */
    val textDir = HashMap<Int, Int>()
    /** Where a cell's text sits from top to bottom, by [richKey]: 1 centre, 2 bottom; absent = top. */
    val vAlign = HashMap<Int, Int>()
    /** Cell padding in points (left/right; top/bottom is half). */
    var cellPad by mutableStateOf(5f)
    /** Border style: 0 single, 1 double, 2 dashed, 3 dotted, 4 thick. */
    var borderStyle by mutableStateOf(0)
    /** The first row repeats at the top of every page the table spans. */
    var repeatHeader by mutableStateOf(false)
    /** Column alignment from a Markdown table (0 none, 1 left, 2 centre, 3 right); empty for none. */
    var colAlign: List<Int> = emptyList()
    /** The file's own lines: top, left, bottom, right, inside horizontal, inside vertical. Empty: every line follows [borders]
     *  and [borderStyle] (a table made in the app, or one whose style was changed in the app). */
    var lines by mutableStateOf<List<TableEdge>>(emptyList())
    /** The lines of the cell at ([r], [c]) that spans [rs] rows and [cs] columns, as top, left, bottom, right; null when the table
     *  has no lines of its own. An inside line is drawn once, at the top or left of the cell after it. */
    fun cellEdges(r: Int, c: Int, rs: Int = 1, cs: Int = 1): List<TableEdge>? {
        if (lines.size != 6) return null
        val none = TableEdge(0f, 0)
        if (!borders) return List(4) { none }
        return listOf(if (r == 0) lines[0] else lines[4], if (c == 0) lines[1] else lines[5],
            if (r + rs >= rowCount) lines[2] else none, if (c + cs >= colCount) lines[3] else none)
    }
    fun spanAt(r: Int, c: Int): Pair<Int, Int> = spans[richKey(r, c)] ?: (1 to 1)
    /** The top-left cell covering (r, c), or null when (r, c) is not covered by a merge. */
    fun coveredBy(r: Int, c: Int): Pair<Int, Int>? =
        documents.core.tableCoveredBy(spans.keys.toList(), spans.values.flatMap { listOf(it.first, it.second) }, r, c)
            .takeIf { it.size == 2 }?.let { it[0] to it[1] }
    fun isCovered(r: Int, c: Int) = coveredBy(r, c) != null
    /** Merges the rectangle starting at (r, c); covered cells' text is appended to the top-left cell. */
    fun mergeCells(r: Int, c: Int, rowSpan: Int, colSpan: Int) {
        // The selected cell can be gone (its row or column was deleted).
        if (r !in cells.indices || c !in 0 until colCount) return
        // The clamped spans and the merged text are decided in the Rust core; the state changes stay here.
        val plan = documents.core.tableMergePlan(cells.map { it.toList() }, r, c, rowSpan, colSpan)
        val rs = plan.rowSpan; val cs = plan.colSpan
        if (rs == 1 && cs == 1) return
        splitCell(r, c)
        for (rr in r until r + rs) for (cc in c until c + cs) if (rr != r || cc != c) {
            cells.getOrNull(rr)?.let { if (cc in it.indices) it[cc] = "" }
            rich.remove(richKey(rr, cc))
        }
        while (cells[r].size <= c) cells[r].add("")   // a row can have fewer cells than the one under it
        plan.text?.let { cells[r][c] = it; rich.remove(richKey(r, c)) }
        spans[richKey(r, c)] = rs to cs
    }
    /** Unmerges the cell at (r, c) (or the merge covering it). */
    fun splitCell(r: Int, c: Int) { val top = coveredBy(r, c) ?: (r to c); spans.remove(richKey(top.first, top.second)) }
    val widths = mutableStateListOf<Float>().also { w -> widths?.takeIf { l -> l.size == (rows.maxOfOrNull { it.size } ?: 0) && l.all { it > 0f } }?.let { w.addAll(it) } }
    val rowCount get() = cells.size
    val colCount get() = cells.maxOfOrNull { it.size } ?: 0
    /** Each column's share of the table width (sums to 1). */
    fun fractions(): List<Float> = documents.core.tableFractions(widths.toList(), colCount)
    /**
     * The cells' own paragraphs as read from the file (fonts, sizes, colours, headings, alignment), keyed by [richKey]. A cell shows
     * and saves them for as long as its text is the same; once the text is edited the cell is plain text in the body style.
     */
    val rich = HashMap<Int, List<Para>>()
    /** The formatted paragraphs of cell [r], [c], or null when it has none or its text was edited. */
    fun richAt(r: Int, c: Int): List<Para>? = rich[richKey(r, c)]?.takeIf { ps -> richText(ps) == cells.getOrNull(r)?.getOrNull(c) }
    /** Rows or columns were put in, taken out or moved: what the file says of single rows and cells does not hold. */
    var shifted = false
    /** The user chose other lines for the whole table: those of single cells in the file do not hold. */
    var restyled by mutableStateOf(false)
    private fun shift(row: Boolean, at: Int, by: Int) {
        shifted = true
        val entries = rich.entries.toList()
        val moved = documents.core.tableShiftKeys(entries.map { it.key }, row, at, by)
        rich.clear(); entries.forEachIndexed { i, e -> if (moved[i] >= 0) rich[moved[i]] = e.value }
    }
    fun addRow(at: Int = cells.size) { val i = at.coerceIn(0, cells.size); shift(true, i, 1); cells.add(i, mutableStateListOf<String>().also { r -> repeat(colCount) { r.add("") } }) }
    fun addCol(at: Int = colCount) {
        documents.core.tableColWidthInsert(widths.toList(), at, colCount)?.let { widths.clear(); widths.addAll(it) }
        shift(false, at.coerceIn(0, colCount), 1)
        cells.forEach { r -> r.add(at.coerceIn(0, r.size), "") }
    }
    fun delRow(i: Int) { if (cells.size > 1 && i in cells.indices) { cells.removeAt(i); shift(true, i, -1) } }
    fun delCol(i: Int) { if (colCount > 1) { if (widths.size == colCount && i in widths.indices) widths.removeAt(i); cells.forEach { r -> if (i in r.indices) r.removeAt(i) }; shift(false, i, -1) } }
    /** Sorts the rows by column [col] (numbers numerically, text case-insensitively); [header] keeps the first row in place.
     *  The row order is decided in the Rust core; applying it to the observable cells stays here. */
    fun sortBy(col: Int, ascending: Boolean = true, header: Boolean = true) {
        if (cells.size < 2 || col !in 0 until colCount) return
        val rows = cells.map { it.toList() }
        val order = documents.core.tableSortOrder(rows, col, ascending, header)
        shifted = true; rich.clear() // row order changed: formatted cells no longer line up with their text
        cells.clear()
        order.forEach { r -> cells.add(mutableStateListOf<String>().also { it.addAll(rows[r]) }) }
    }

    /** Turns rows into columns and columns into rows. Column widths reset to equal. */
    fun transpose() {
        val rows = documents.core.tableTranspose(cells.map { it.toList() })
        shifted = true; rich.clear(); widths.clear(); cells.clear()
        rows.forEach { r -> cells.add(mutableStateListOf<String>().also { it.addAll(r) }) }
    }

    /** Sets column widths from the longest cell text in each column (clamped so one long cell cannot starve the rest). */
    fun autoFitWidths() {
        if (colCount == 0) return
        val w = documents.core.tableAutoFit(cells.map { it.toList() })
        widths.clear(); widths.addAll(w)
    }

    fun plain() = documents.core.tablePlain(cells.map { it.toList() })
    fun copy() = snap().toTable()
    fun snap() = TableSnap(cells.map { it.toList() }, borders, widths.toList().ifEmpty { null }, HashMap(rich),
        HashMap(spans), HashMap(shading), HashMap(textDir), cellPad, borderStyle, repeatHeader, lines, colAlign, HashMap(vAlign), shifted, restyled)
    companion object {
        fun blank(rows: Int, cols: Int) = TableData(List(rows) { List(cols) { "" } })
        /** A cell key: row in the high 16 bits (read back with ushr, so rows up to 65,535 work; Word allows 32,767). */
        fun richKey(r: Int, c: Int) = (r shl 16) or (c and 0xFFFF)
        /** A cell's text made from its paragraphs (pictures in cells are not kept). */
        fun richText(ps: List<Para>) =
            documents.core.tableRichText(ps.map { it.text }, ps.map { it.image != null || it.table != null })
    }
}

/** An immutable copy of a [TableData] (undo history compares these). */
data class TableSnap(val rows: List<List<String>>, val borders: Boolean, val widths: List<Float>?, val rich: Map<Int, List<Para>> = emptyMap(),
                     val spans: Map<Int, Pair<Int, Int>> = emptyMap(), val shading: Map<Int, Int> = emptyMap(),
                     val textDir: Map<Int, Int> = emptyMap(), val cellPad: Float = 5f, val borderStyle: Int = 0,
                     val repeatHeader: Boolean = false, val lines: List<TableEdge> = emptyList(), val colAlign: List<Int> = emptyList(),
                     val vAlign: Map<Int, Int> = emptyMap(), val shifted: Boolean = false, val restyled: Boolean = false) {
    fun toTable() = TableData(rows, borders, widths).also {
        it.rich.putAll(rich); it.spans.putAll(spans); it.shading.putAll(shading); it.textDir.putAll(textDir); it.vAlign.putAll(vAlign)
        it.cellPad = cellPad; it.borderStyle = borderStyle; it.repeatHeader = repeatHeader; it.lines = lines; it.colAlign = colAlign; it.shifted = shifted; it.restyled = restyled
    }
}

/** One table line: [width] in points (0 = no line), [color] ARGB (0 = the text colour). */
data class TableEdge(val width: Float, val color: Int)

/** A text box / shape block: [shape] 0 rectangle, 1 rounded rectangle, 2 oval, 3 line (no text). */
class TextBoxBlock(text: String = "", shape: Int = 0, fill: Int = 0) {
    var text by mutableStateOf(text)
    var shape by mutableStateOf(shape.coerceIn(0, 3))
    /** Fill colour ARGB, 0 = none. */
    var fill by mutableStateOf(fill)
    fun copy() = TextBoxBlock(text, shape, fill)
    override fun equals(other: Any?) = other is TextBoxBlock && text == other.text && shape == other.shape && fill == other.fill
    override fun hashCode() = text.hashCode() * 31 + shape * 7 + fill
}

/** A named place in a document (inserted at a paragraph); links and cross-references point at "#name". */
class Bookmark(val name: String, var para: Para?)

/** Header/footer of one section (section 0 uses [DocModel.header] / [DocModel.footer]). */
data class SectionProps(val header: String = "", val footer: String = "")

/** A font that a document carries inside it (Word's "embed fonts"): plain TrueType or OpenType bytes. */
class EmbeddedFont(val family: String, val bold: Boolean, val italic: Boolean, val data: ByteArray) {
    override fun equals(other: Any?) = other is EmbeddedFont && family == other.family && bold == other.bold && italic == other.italic && data.contentEquals(other.data)
    override fun hashCode() = ((family.hashCode() * 31 + bold.hashCode()) * 31 + italic.hashCode()) * 31 + data.contentHashCode()
}

/** A header or footer picture at a tab place ([slot] 0 left, 1 centre, 2 right) and the colour of its line ("RRGGBB", "" for none). */
data class HfArt(val pic: ImageBlock? = null, val slot: Int = 0, val rule: String = "",
                 /** The font, colour ("RRGGBB") and size (points) of the header or footer text: "", "" and 0 for the defaults. */
                 val font: String = "", val color: String = "", val size: Float = 0f) {
    /** The line colour as an ARGB int, or null for no line. */
    val ruleColor: Int? get() = rule.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
    /** The text colour as an ARGB int, or null for the default. */
    val textColor: Int? get() = color.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
}

/**
 * A chart, a shape or a group of a document, [w] by [h] points, as a small slide: the editor and the print draw it, and nothing edits it.
 * The file keeps it ([DocModel.kept]). [align]: 0 left, 1 centre, 2 right. [inText]: it stands in the text as a letter does.
 * [place]: where it lies on the sheet, for one that the text does not see; the others take room in the text, and [x] is how far the left
 * edge of one on the page is from that of the sheet, and [around] how the text goes around it.
 */
class DocScene(val slide: SlideM, val w: Float, val h: Float, val align: Int = 0, val alt: String = "", val inText: Boolean = false, val place: documents.core.DocPlace? = null, val x: Float? = null,
    val around: documents.core.DocAround? = null,
    /** For one in the text: how many letters of its paragraph stand before it. */
    val at: Int? = null,
    /** The text in the shapes [texts] as the file has it, body i of it in shape texts[i]: see [headBody]. */
    val words: documents.core.DocKept? = null, val texts: List<Int> = emptyList(),
    /** The boxes whose text can go on in another one. */
    val links: List<documents.core.DocBoxLink> = emptyList(),
    /** The macro that a press on it starts, after a yes for the file. */
    val press: documents.core.MacroPress? = null)

/**
 * The object of the file that the picture or the text box of a paragraph is a piece of: number [of] of the document, which shows in
 * [pieces] paragraphs. The first one has its [look]. [box] and [pic] are what the paragraph shows of it as the file was read.
 */
class FilePiece(val of: Int, val pieces: Int, val look: DocScene?, private val box: TextBoxBlock?, private val pic: List<Number>?) {
    /** Whether [p] still shows the piece as the file has it. */
    fun isSame(p: Para): Boolean = if (box != null) p.textBox == box else pic != null && p.image?.let(::shown) == pic
    companion object { fun shown(im: ImageBlock): List<Number> = listOf(im.frac, im.cropL, im.cropT, im.cropR, im.cropB, im.rotation, im.wrap) }
}

/** The objects of the file in [paras] that nobody changed: each shows as the file has it, in place of the paragraphs that are its pieces. */
class WholeObjects(paras: List<Para>) {
    private val whole: Set<Int> = HashMap<Int, Int>().also { n -> for (p in paras) p.piece?.let { if (it.isSame(p)) n.merge(it.of, 1, Int::plus) } }
        .let { n -> if (n.isEmpty()) emptySet() else paras.mapNotNullTo(HashSet()) { p -> p.piece?.takeIf { n[it.of] == it.pieces }?.of } }
    /** Whether an object of the file shows in place of [p]. */
    fun hides(p: Para): Boolean = p.piece?.let { it.of in whole } == true
    /** What is drawn at [p]. */
    fun drawings(p: Para): List<DocScene> = if (hides(p)) listOfNotNull(p.piece?.look) + p.drawings else p.drawings
}

/** The paragraph settings that rarely change (one state for all of them, see [Para]). */
private data class ParaFmt(val align: Int = 0, val image: ImageBlock? = null, val table: TableData? = null, val before: Float? = null,
                           val after: Float? = null, val line: Float? = null, val indent: Float = 0f, val firstLine: Float = 0f,
                           val pageBreak: Boolean = false, val level: Int = 0, val dropCap: Boolean = false,
                           val sectionBreak: Boolean = false, val textBox: TextBoxBlock? = null, val mark: ImageBlock? = null,
                           val keepNext: Boolean? = null, val keepLines: Boolean? = null, val widow: Boolean? = null,
                           val hidden: Boolean = false, val colBreak: Boolean = false, val tight: Boolean? = null) {
    companion object { val Plain = ParaFmt() }
}

/** The cursor or selection of a paragraph, a selection to show (Find next) and the format armed for typing. */
private data class ParaEdit(val sel: androidx.compose.ui.text.TextRange = androidx.compose.ui.text.TextRange.Zero,
                            val jump: androidx.compose.ui.text.TextRange? = null, val pending: Run? = null) {
    companion object { val None = ParaEdit() }
}

/** One paragraph. Formatting lives in [runs] and survives editing. A paragraph can instead carry an [image] or a [table] block. */
class Para(style: PStyle = PStyle.BODY, runs: List<Run> = emptyList()) {
    constructor(style: PStyle, text: String) : this(style, if (text.isEmpty()) emptyList() else listOf(Run(text)))
    /** Its own number while the app runs: the key of its row on the screen (two objects can have one identity hash). */
    val id: Int = ids.incrementAndGet()
    /** The number of the paragraph that this one stands for after an undo: what hangs on that one (a comment) goes over to it. */
    internal var standsFor: Int = id
    private var styleState by mutableStateOf(style)
    /** Changing the style here drops the file's own style id, so the new style's look applies. */
    var style: PStyle
        get() = styleState
        set(v) { if (v != styleState) styleId = null; styleState = v }
    var runs by mutableStateOf(runs)
    // A large text file has one paragraph per line, so a paragraph must be small: the rarely changed settings share one state
    // (and so do the editing states), not one state each. That keeps a 300,000-line file to a fraction of the memory.
    private var fmt by mutableStateOf(ParaFmt.Plain)
    private var edit by mutableStateOf(ParaEdit.None)
    var align: Int get() = fmt.align; set(v) { if (v != fmt.align) fmt = fmt.copy(align = v) } // 0 left, 1 centre, 2 right, 3 justify
    var image: ImageBlock? get() = fmt.image; set(v) { if (v !== fmt.image) fmt = fmt.copy(image = v) }
    var table: TableData? get() = fmt.table; set(v) { if (v !== fmt.table) fmt = fmt.copy(table = v) }
    var textBox: TextBoxBlock? get() = fmt.textBox; set(v) { if (v !== fmt.textBox) fmt = fmt.copy(textBox = v) }
    /** A small picture in front of the text, on the same line (a coloured square before a label). It is not a block. */
    var mark: ImageBlock? get() = fmt.mark; set(v) { if (v !== fmt.mark) fmt = fmt.copy(mark = v) }
    val isBlock: Boolean get() = image != null || table != null || textBox != null
    /** The first letter is a drop cap (large, sunk into the paragraph). */
    var dropCap: Boolean get() = fmt.dropCap; set(v) { if (v != fmt.dropCap) fmt = fmt.copy(dropCap = v) }
    /** A section ends after this paragraph; the next section's header/footer are in [DocModel.sections]. */
    var sectionBreak: Boolean get() = fmt.sectionBreak; set(v) { if (v != fmt.sectionBreak) fmt = fmt.copy(sectionBreak = v) }
    /** The document's own style id (e.g. "Subtitle"), so the paragraph keeps that style's look; cleared when the style is changed here. */
    var styleId: String? = null
    /** A piece of a very long line of a text file, cut so that the editor stays fast; saved to text it joins the line before it again.
     *  With [pageBreak]: the text after a page or column break in a paragraph of a Word file; a save makes one paragraph of the parts again. */
    var joined: Boolean = false
    /** The number a numbered list starts at, on its first item (0: count on); from Markdown "3." items. */
    var start: Int = 0
    /** Which paragraph of the file this one is (from 1; 0 for a new one), so that a save puts back what the editor does not show. */
    var kept: Int = 0
    /** The charts, shapes and groups of the file in this paragraph. */
    var drawings: List<DocScene> = emptyList()
    internal var placed: Placed? = null
    internal var inCell: InCell? = null
    internal var placedTable: PlacedTable? = null
    /** On the first paragraph of a cell: the tables in the cell. */
    internal var cellTables: List<CellTable> = emptyList()
    /** The object of the file that the picture or the text box here is a piece of. */
    var piece: FilePiece? = null
    /** The file has a drawing in the text here and no words: the paragraph has no line of text of its own. */
    var drawnAlone: Boolean = false
    /** An empty paragraph in the place of a picture that cannot be shown; a save has the picture again. */
    var standIn: Boolean = false
    /** Direct paragraph formatting from the file (points; null = the style's). */
    var before: Float? get() = fmt.before; set(v) { if (v != fmt.before) fmt = fmt.copy(before = v) }
    var after: Float? get() = fmt.after; set(v) { if (v != fmt.after) fmt = fmt.copy(after = v) }
    var line: Float? get() = fmt.line; set(v) { if (v != fmt.line) fmt = fmt.copy(line = v) }
    var indent: Float get() = fmt.indent; set(v) { if (v != fmt.indent) fmt = fmt.copy(indent = v) }
    var firstLine: Float get() = fmt.firstLine; set(v) { if (v != fmt.firstLine) fmt = fmt.copy(firstLine = v) }
    /** Starts on a new page, or with [colBreak] in a new column. */
    var pageBreak: Boolean get() = fmt.pageBreak; set(v) { if (v != fmt.pageBreak) fmt = fmt.copy(pageBreak = v, colBreak = false) }
    /** With [pageBreak]: starts at the top of the next column (a new page only where no column is left). Set it after [pageBreak]. */
    var colBreak: Boolean get() = fmt.colBreak; set(v) { if (v != fmt.colBreak) fmt = fmt.copy(colBreak = v && fmt.pageBreak) }
    /** No space between this paragraph and one of the same style (null: as its style, see [Look.contextual]). Only a file sets it. */
    var tight: Boolean? get() = fmt.tight; set(v) { if (v != fmt.tight) fmt = fmt.copy(tight = v) }
    /** Starts on a new page, whatever the columns are. */
    val newPage: Boolean get() = pageBreak && !colBreak
    /** Pagination set on the paragraph (null: as its style, see [Look]): on the same page as the next paragraph, all lines
     *  on one page, widow / orphan control. */
    var keepNext: Boolean? get() = fmt.keepNext; set(v) { if (v != fmt.keepNext) fmt = fmt.copy(keepNext = v) }
    var keepLines: Boolean? get() = fmt.keepLines; set(v) { if (v != fmt.keepLines) fmt = fmt.copy(keepLines = v) }
    var widow: Boolean? get() = fmt.widow; set(v) { if (v != fmt.widow) fmt = fmt.copy(widow = v) }
    /** The end of the paragraph is hidden text (see [Run.hidden]). */
    var hidden: Boolean get() = fmt.hidden; set(v) { if (v != fmt.hidden) fmt = fmt.copy(hidden = v) }
    /** All of the paragraph is hidden text: it takes no place on the page. */
    val vanishes: Boolean get() = hidden && !isBlock && runs.all { it.hidden }
    /** List level (0–8) of a bulleted or numbered paragraph: 1. → a. → i., • → ◦ → ▪. */
    var level: Int get() = fmt.level; set(v) { if (v != fmt.level) fmt = fmt.copy(level = v) }
    var sel: androidx.compose.ui.text.TextRange get() = edit.sel; set(v) { if (v != edit.sel) edit = edit.copy(sel = v) }
    /** A selection the editor should show and scroll to (Find next); the editor clears it once shown. */
    var jump: androidx.compose.ui.text.TextRange? get() = edit.jump; set(v) { if (v != edit.jump) edit = edit.copy(jump = v) }
    /** Format armed for the next typed characters when there is no selection. */
    var pending: Run? get() = edit.pending; set(v) { if (v != edit.pending) edit = edit.copy(pending = v) }
    val text: String get() = Runs.plain(runs)
    /** Whether the selection, or the next letters, have bold (0), italic (1) or an underline (2); [look] is that of the style. */
    fun isOn(attr: Int, look: Look? = null): Boolean {
        val n = text.length; val a = minOf(sel.start, sel.end).coerceIn(0, n); val b = maxOf(sel.start, sel.end).coerceIn(0, n)
        return if (a != b) Runs.allHave(runs, a, b, attr, look) else (pending ?: Runs.formatAt(runs, a)).let { r -> when { attr == 0 && look != null -> r.bold(look); attr == 1 && look != null -> r.italic(look); else -> r.has(attr) } }
    }
    fun toggle(attr: Int, look: Look? = null) {
        val n = text.length; val a = minOf(sel.start, sel.end).coerceIn(0, n); val b = maxOf(sel.start, sel.end).coerceIn(0, n)
        if (a != b) runs = Runs.toggle(runs, a, b, attr, look)
        else { val cur = pending ?: Runs.formatAt(runs, a); pending = Runs.toggle(cur, attr, look) }
    }
    /**
     * Applies a format change to the selection, or arms it for the next typed characters when nothing is selected (the way the
     * bold button works): font, size, colour, highlight, strikethrough, super/subscript, link, clear formatting.
     */
    fun format(f: (Run) -> Run) {
        val n = text.length; val a = minOf(sel.start, sel.end).coerceIn(0, n); val b = maxOf(sel.start, sel.end).coerceIn(0, n)
        if (a != b) runs = Runs.apply(runs, a, b, f) else pending = f(pending ?: Runs.formatAt(runs, a))
    }
    /** The format at the cursor, or of the selection's first character. */
    fun formatHere(): Run {
        val n = text.length; val a = minOf(sel.start, sel.end).coerceIn(0, n); val b = maxOf(sel.start, sel.end).coerceIn(0, n)
        return if (a != b) Runs.formatAt(runs, a + 1) else pending ?: Runs.formatAt(runs, a)
    }
    fun setText(t: String) { runs = Runs.edit(runs, t, null) }
    fun copyFmtFrom(o: Para) { align = o.align }
}

/** Everything about a paragraph that an edit can change, as plain values (for undo). The picture is kept by reference. */
data class ParaSnap(val style: PStyle, val styleId: String?, val runs: List<Run>, val align: Int, val image: ImageBlock?, val frac: Float,
                    val table: TableSnap?, val before: Float?, val after: Float?, val line: Float?, val indent: Float,
                    val firstLine: Float, val pageBreak: Boolean, val level: Int = 0, val joined: Boolean = false,
                    val dropCap: Boolean = false, val sectionBreak: Boolean = false, val textBox: TextBoxBlock? = null, val mark: ImageBlock? = null,
                    val start: Int = 0, val keepNext: Boolean? = null, val keepLines: Boolean? = null, val widow: Boolean? = null,
                    val hidden: Boolean = false, val kept: Int = 0, val standIn: Boolean = false, val drawings: List<DocScene> = emptyList(), val drawnAlone: Boolean = false, val piece: FilePiece? = null, val colBreak: Boolean = false, val tight: Boolean? = null) {
    fun toPara(): Para = Para(style, runs).also { p ->
        p.mark = mark
        p.styleId = styleId; p.align = align; p.image = image?.also { it.frac = frac }; p.table = table?.toTable()
        p.before = before; p.after = after; p.line = line; p.indent = indent; p.firstLine = firstLine; p.pageBreak = pageBreak; p.colBreak = colBreak; p.level = level; p.joined = joined; p.start = start
        p.dropCap = dropCap; p.sectionBreak = sectionBreak; p.textBox = textBox?.copy()
        p.keepNext = keepNext; p.keepLines = keepLines; p.widow = widow; p.hidden = hidden; p.kept = kept; p.standIn = standIn
        p.drawings = drawings; p.drawnAlone = drawnAlone; p.piece = piece; p.tight = tight
    }
}

fun Para.snap() = ParaSnap(style, styleId, runs, align, image, image?.frac ?: 0f, table?.snap(), before, after, line, indent, firstLine, pageBreak, level, joined,
    dropCap, sectionBreak, textBox?.copy(), mark, start, keepNext, keepLines, widow, hidden, kept, standIn, drawings, drawnAlone, piece, colBreak, tight)

/** Multi-level lists: each level's label, and the numbers of numbered paragraphs (each level counts on its own, as in Word).
 *  Implemented in the Rust core (`rust/core/src/doc/mod.rs` lists, reached through core_more). */
object DocLists {
    const val MAX = 8
    fun isList(p: Para) = !p.isBlock && (p.style == PStyle.BULLET || p.style == PStyle.NUMBER)
    fun bullet(level: Int) = documents.core.docListBullet(level)
    /** Word's default multi-level numbering: 1. a. i. repeating. */
    fun number(level: Int, n: Int): String = documents.core.docListNumber(level, n)
    fun label(p: Para, n: Int) = documents.core.docListLabel(p.style.ordinal, p.level, n)
    /** As [label], with the file's own bullet marks from [looks]. */
    fun label(p: Para, n: Int, looks: DocLooks): String = if (p.style == PStyle.BULLET && !p.isBlock) looks.bullet(p.level) else label(p, n)
    /** The number of each paragraph in [ps] (0 for paragraphs that are not numbered). A deeper item does not end its parent's list. */
    fun numbers(ps: List<Para>): IntArray =
        documents.core.docListNumbersFrom(ps.map { it.style.ordinal }, ps.map { it.level }, ps.map { it.isBlock }, ps.map { it.start }).toIntArray()
    fun alpha(n: Int): String = documents.core.docListAlpha(n)
    fun roman(n: Int): String = documents.core.docListRoman(n)
}

/**
 * Footnote marks and page fields. A footnote is marked in the text by its number in superscript digits (¹, ²³...), so editing the
 * text needs nothing special; [DocModel.footnotes] holds the notes in order. Header and footer text may contain {PAGE} and {PAGES}.
 */
object Notes {
    private const val SUP = "⁰¹²³⁴⁵⁶⁷⁸⁹"
    val MARK = Regex("[⁰¹²³⁴⁵⁶⁷⁸⁹]+")
    fun sup(n: Int) = documents.core.notesSup(n)
    fun number(mark: String): Int = documents.core.notesNumber(mark)
    const val PAGE = "{PAGE}"; const val PAGES = "{PAGES}"
    fun fields(text: String, page: Int, pages: Int) = documents.core.notesFields(text, page, pages)
    /** The left, centre and right parts of a header or footer line, as Word puts text at its tab stops. */
    fun tabParts(line: String): List<String> = documents.core.notesTabParts(line)
    /** Header or footer text as typed, with its tabs kept (plain trim() would drop a leading tab). */
    fun trimLines(text: String): String = text.trim { it == ' ' || it == '\n' || it == '\r' }
    /** Splits [text] into plain pieces and footnote marks of notes 1..[count] (other superscript digits stay text): (text, note) pairs. */
    fun split(text: String, count: Int): List<Pair<String, Int>> =
        documents.core.notesSplit(text, count).map { it.text to it.note }
    /** The mark of endnote [n] (1-based): superscript Roman numerals (ⁱ, ⁱⁱ, ⁱⁱⁱ...), apart from the footnotes' digits. */
    fun endSup(n: Int) = documents.core.endnoteSup(n)
    /** Whether [c] can be part of an endnote mark (a quick test before the Rust core reads the marks). */
    fun isEndMark(c: Char) = c in "ⁱᵛˣˡᶜᵈᵐ"
}

/**
 * A comment on a paragraph: who wrote it and when (ISO 8601 text, may be ""), what it says, and the words it is about ([quote]).
 * A reply names the comment it answers ([parent]) and sits on its paragraph; [done] marks a resolved comment.
 */
/** Counts the paragraphs and comments that the app makes. */
private val ids = java.util.concurrent.atomic.AtomicInteger()

class Comment(val author: String, val date: String, text: String, var para: Para?, val quote: String = "", parent: Comment? = null, done: Boolean = false) {
    var text by mutableStateOf(text)
    /** Its own number while the app runs: the key of its row on the screen. */
    val id: Int = ids.incrementAndGet()
    var parent by mutableStateOf(parent)
    var done by mutableStateOf(done)
}

class DocModel(paras: List<Para> = listOf(Para()), looks: DocLooks = DocLooks.Default) {
    /** The document's style looks and page setup (page size and margins can be changed in the app). */
    var looks by mutableStateOf(looks)
    fun snapshot(): List<ParaSnap> = paras.map { it.snap() }
    fun restore(s: List<ParaSnap>) { paras.clear(); paras.addAll(s.map { it.toPara() }.ifEmpty { listOf(Para()) }) }

    val paras = mutableStateListOf<Para>().also { it.addAll(paras.ifEmpty { listOf(Para()) }) }
    /** Text at the top / bottom of every page ({PAGE} and {PAGES} are page numbers); "" for none. */
    var header by mutableStateOf("")
    var footer by mutableStateOf("")
    /** A different header and footer on the first page (Word's "Different first page"); "" leaves that page's blank. */
    var firstPage by mutableStateOf(false)
    var firstHeader by mutableStateOf("")
    var firstFooter by mutableStateOf("")
    /** Text printed large and faint, diagonally across every page (DRAFT, CONFIDENTIAL); "" for none. */
    var watermark by mutableStateOf("")
    /** The picture (a logo) and the line of the header and of the footer, as the file has them. */
    var headerArt by mutableStateOf(HfArt())
    var footerArt by mutableStateOf(HfArt())
    /** The fonts that the file carries inside it; they are written again on save. */
    var fonts: List<EmbeddedFont> = emptyList()
    /** The file was damaged: this holds what could be read, and some of it may be missing. The editor opens it as a copy. */
    var damaged = false
    /** How a .txt / .md file was written (encoding, byte-order mark, line end; documents.core.textForm), so Save keeps it. */
    var textForm: Int = 0
    /** The document as it was read: a save puts back what this model does not hold (fields, content controls, tab stops,
     *  charts, headers with pictures). Null for a new document. */
    var kept: documents.core.DocKept? = null
        set(v) { field = v; rules = v?.spacing() }
    /** What the file says of the space between paragraphs and of tab stops. */
    var rules: documents.core.DocSpacing? = null
        private set
    /** The paragraphs of [kept] that could not be shown (pictures of an unknown kind), from 0. */
    var leftOut: List<UInt> = emptyList()
    /** Different odd and even pages (Word's "Different odd and even pages"): even pages show [evenHeader] and [evenFooter]. */
    var evenOdd by mutableStateOf(false)
    var evenHeader by mutableStateOf("")
    var evenFooter by mutableStateOf("")
    /** Which header and footer page [n] (1-based) shows: 0 the default, 1 the first page's, 2 the even pages' (Rust core). */
    fun hfKindOn(n: Int) = documents.core.hfKindOnPage(n, firstPage, evenOdd)
    /** The header / footer shown on page [n] (1-based). */
    fun headerOn(n: Int) = when (hfKindOn(n)) { 1 -> firstHeader; 2 -> evenHeader; else -> header }
    fun footerOn(n: Int) = when (hfKindOn(n)) { 1 -> firstFooter; 2 -> evenFooter; else -> footer }
    /** Comments, each on a paragraph of [paras]; a comment whose paragraph was deleted is dropped when saving. */
    val comments = mutableStateListOf<Comment>()
    /** The comments list as it shows: each thread's first comment by its paragraph, its replies under it (depth 1). Rust core. */
    fun commentRows(): List<Pair<Comment, Int>> {
        val rows = documents.core.commentThreadOrder(comments.map { c -> paras.indexOfFirst { it === c.para }.takeIf { it >= 0 }?.toUInt() },
            comments.map { c -> c.parent?.let { p -> comments.indexOfFirst { it === p }.takeIf { it >= 0 }?.toUInt() } })
        return rows.mapNotNull { r -> comments.getOrNull(r.index.toInt())?.let { it to r.depth.toInt() } }
    }
    /** Adds a reply to [to] (a reply to a reply answers the thread's first comment, as in Word) and returns it. */
    fun reply(to: Comment, author: String, date: String, text: String): Comment {
        var top = to; repeat(comments.size) { top = top.parent ?: return@repeat }
        return Comment(author, date, text, top.para, parent = top).also { comments += it }
    }
    /** Deletes [c] with its replies (Rust core); the other comments keep their threads. */
    fun deleteComment(c: Comment) {
        val k = comments.indexOfFirst { it === c }; if (k < 0) return
        val keep = documents.core.commentDelete(comments.map { x -> x.parent?.let { p -> comments.indexOfFirst { it === p }.takeIf { it >= 0 }?.toUInt() } }, k.toUInt())
        val kept = keep.mapNotNull { comments.getOrNull(it.toInt()) }
        comments.clear(); comments.addAll(kept)
    }
    /** Tracked changes found in the file (insertions and deletions) when it was opened. */
    var trackedChanges = 0
    /** Track Changes: edits are recorded as insertions and deletions until accepted or rejected. */
    var trackChanges by mutableStateOf(false)
    /** The author written on recorded changes. */
    var revAuthor = "Author"
    /** True while any paragraph has an insertion or deletion waiting to be accepted or rejected. */
    val hasRevisions get() = paras.any { p -> p.runs.any { it.rev != 0 } }
    /** Accepts (or rejects) every change, or only those in [only]. */
    fun resolveChanges(accept: Boolean, only: Para? = null) {
        for (p in paras) if ((only == null || p === only) && p.runs.any { it.rev != 0 }) p.runs = Runs.resolve(p.runs, accept)
    }
    /** A copy with every change accepted, for formats that cannot hold tracked changes. Comments stay on their paragraphs. */
    fun accepted(): DocModel {
        if (!hasRevisions) return this
        val copy = DocModel(snapshot().map { s -> s.copy(runs = Runs.resolve(s.runs, true)).toPara() }, looks)
        copy.header = header; copy.footer = footer; copy.firstPage = firstPage; copy.firstHeader = firstHeader; copy.firstFooter = firstFooter
        copy.watermark = watermark; copy.headerArt = headerArt; copy.footerArt = footerArt; copy.fonts = fonts; copy.footnotes.addAll(footnotes); copy.sections.addAll(sections)
        copy.endnotes.addAll(endnotes); copy.sections.addAll(sections)
        copy.kept = kept; copy.leftOut = leftOut; copy.textForm = textForm; copy.damaged = damaged
        copy.evenOdd = evenOdd; copy.evenHeader = evenHeader; copy.evenFooter = evenFooter
        for (b in bookmarks) copy.bookmarks += Bookmark(b.name, paras.indexOfFirst { it === b.para }.let { copy.paras.getOrNull(it) })
        for (c in comments) copy.comments += Comment(c.author, c.date, c.text, paras.indexOfFirst { it === c.para }.let { copy.paras.getOrNull(it) }, c.quote)
        comments.forEachIndexed { k, c -> copy.comments[k].done = c.done; copy.comments[k].parent = c.parent?.let { p -> copy.comments.getOrNull(comments.indexOfFirst { it === p }) } }
        return copy
    }
    /** Footnote texts; note k is marked in the text as [Notes.sup] (k). */
    val footnotes = mutableStateListOf<String>()
    /** Endnote texts, shown at the end of the document; endnote k is marked in the text as [Notes.endSup] (k). */
    val endnotes = mutableStateListOf<String>()
    /** Named places (bookmarks and caption anchors), each on a paragraph of [paras]. */
    val bookmarks = mutableStateListOf<Bookmark>()
    /** Header/footer of sections after the first (a section ends at a paragraph with [Para.sectionBreak]). */
    val sections = mutableStateListOf<SectionProps>()
    /** The section index (0-based) paragraph [i] belongs to. */
    fun sectionOf(i: Int) = paras.take(i).count { it.sectionBreak }
    fun headerOfSection(s: Int) = if (s <= 0) header else sections.getOrNull(s - 1)?.header ?: header
    fun footerOfSection(s: Int) = if (s <= 0) footer else sections.getOrNull(s - 1)?.footer ?: footer
    /** Keeps [sections] the same length as the number of section breaks. */
    fun syncSections() { val n = paras.count { it.sectionBreak }; while (sections.size < n) sections += SectionProps(header, footer); while (sections.size > n) sections.removeAt(sections.lastIndex) }

    /** Adds (or moves) bookmark [name] to paragraph [para]; names are Word's: letters, digits, underscore, no spaces. */
    fun setBookmark(name: String, para: Para): String {
        val fixed = documents.core.bookmarkClean(name)
        bookmarks.removeAll { it.name.equals(fixed, ignoreCase = true) }
        bookmarks += Bookmark(fixed, para)
        return fixed
    }
    fun bookmarkAt(name: String): Int { val b = bookmarks.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return -1; return paras.indexOfFirst { it === b.para } }

    /** Styles the user created (in [DocLooks.byId] but not a file standard id), by name. */
    fun customStyles(): List<String> = documents.core.customStyleNames(looks.byId.keys.toList())
    /** Creates a named style from [look] (usually the current paragraph's look) and returns its style id. */
    fun createCustomStyle(name: String, look: Look): String {
        val clean = name.trim().ifEmpty { "My Style" }
        val id = CUSTOM_PREFIX + clean
        looks = DocLooks(looks.byStyle, looks.byId + (id to look), looks.page, looks.bullets)
        return id
    }
    /** Applies the custom style [name] to [para] (its look comes from [DocLooks.byId]). */
    fun applyCustomStyle(para: Para, name: String) { para.styleId = CUSTOM_PREFIX + name }
    fun deleteCustomStyle(name: String) {
        val id = CUSTOM_PREFIX + name
        looks = DocLooks(looks.byStyle, looks.byId - id, looks.page, looks.bullets)
        for (p in paras) if (p.styleId == id) p.styleId = null
    }

    /**
     * Inserts a caption ("Figure 3: text") after paragraph [after] (or at the end), anchored by a bookmark so cross-references
     * can point at it. Returns the bookmark name. [kind] is the label word ("Figure", "Table", "Equation"...).
     */
    fun addCaption(kind: String, text: String, after: Int = paras.lastIndex): String {
        val n = documents.core.captionNumber(paras.map { it.styleId }, paras.map { it.text }, kind)
        val cap = Para(PStyle.BODY, listOf(Run("$kind $n", b = true), Run(if (text.isBlank()) "" else ": $text")))
        cap.styleId = CAPTION_ID; cap.align = 1
        paras.add((after + 1).coerceIn(0, paras.size), cap)
        return setBookmark("${kind}_$n", cap)
    }
    /** The caption label a cross-reference to [bookmark] shows ("Figure 3"), or the bookmark name itself. */
    fun crossRefText(bookmark: String): String {
        val i = bookmarkAt(bookmark); if (i < 0) return bookmark
        val t = paras[i].text
        return t.substringBefore(':').trim().ifEmpty { bookmark }
    }
    companion object { const val CUSTOM_PREFIX = "VofficeCustom:"; const val CAPTION_ID = "Caption" }

    /** Adds a note and returns its mark, to be inserted where the cursor is. */
    fun addFootnote(text: String = ""): String { footnotes += text; return Notes.sup(footnotes.size) }

    /** Removes note [k] (1-based) and its mark; later notes and their marks move down by one. */
    fun removeFootnote(k: Int) {
        if (k !in 1..footnotes.size) return
        val count = footnotes.size
        footnotes.removeAt(k - 1)
        for (p in paras) {
            if (!Notes.MARK.containsMatchIn(p.text)) continue
            p.runs = Runs.norm(p.runs.map { r ->
                r.copy(text = Notes.split(r.text, count).joinToString("") { (t, n) -> when { n == 0 -> t; n == k -> ""; n > k -> Notes.sup(n - 1); else -> t } })
            })
        }
    }
    /** Adds an endnote and returns its mark, to be inserted where the cursor is. */
    fun addEndnote(text: String = ""): String { endnotes += text; return Notes.endSup(endnotes.size) }

    /** Removes endnote [k] (1-based) and its mark; later endnotes and their marks move down by one (Rust core). */
    fun removeEndnote(k: Int) {
        if (k !in 1..endnotes.size) return
        val count = endnotes.size
        endnotes.removeAt(k - 1)
        for (p in paras) {
            if (p.runs.none { r -> r.text.any { Notes.isEndMark(it) } }) continue
            p.runs = Runs.norm(p.runs.map { r -> r.copy(text = documents.core.endnoteRemoveMark(r.text, count, k)) })
        }
    }
    val wordCount get() = documents.core.docWordCount(paras.flatMap { p -> listOf(p.text) + listOfNotNull(p.table?.plain()) })
    /** Matches of [find] in the paragraphs' text; [matchCase] and [wholeWords] as in Word's Find options. */
    fun countMatches(find: String, matchCase: Boolean = false, wholeWords: Boolean = false): Int =
        documents.core.findMatches(paras.map { it.text }, find, matchCase, wholeWords, Int.MAX_VALUE.toLong()).size

    /** Replaces every match; formatting around each change is kept (Runs.edit). Returns how many were replaced. */
    fun replaceAll(find: String, replacement: String, matchCase: Boolean = false, wholeWords: Boolean = false): Int {
        val r = documents.core.findReplaceTexts(paras.map { it.text }, find, replacement, matchCase, wholeWords)
        paras.forEachIndexed { i, p -> if (r.texts[i] != p.text) p.setText(r.texts[i]) }
        return r.count
    }

    /** Every match in document order as (paragraph, start, end). */
    fun matches(find: String, matchCase: Boolean = false, wholeWords: Boolean = false, limit: Int = Int.MAX_VALUE): List<Triple<Int, Int, Int>> {
        // Stops at [limit]: one letter in a long document can match millions of times, and each match is an object.
        // Paragraphs cross to Rust in batches, so a small limit in a huge document does not copy every paragraph's text.
        if (limit <= 0) return emptyList()
        val out = ArrayList<Triple<Int, Int, Int>>()
        var at = 0
        while (at < paras.size && out.size < limit) {
            val batch = paras.subList(at, minOf(paras.size, at + 256))
            for (hit in documents.core.findMatches(batch.map { it.text }, find, matchCase, wholeWords, (limit - out.size).toLong()))
                out += Triple(at + hit.para, hit.start, hit.end)
            at += batch.size
        }
        return out
    }

    /** Replaces one match (paragraph [para], [start] until [end]) with [replacement], keeping the formatting around it. */
    fun replaceAt(para: Int, start: Int, end: Int, replacement: String) {
        val p = paras.getOrNull(para) ?: return; val t = p.text
        if (start < 0 || end > t.length || start > end) return
        p.runs = Runs.edit(p.runs, t.substring(0, start) + replacement + t.substring(end), null)
    }

    /** Puts [with] in place of [start] until [end] of [p]; with Track Changes on the change is marked. Returns where the cursor goes. */
    fun putText(p: Para, start: Int, end: Int, with: String): Int {
        val t = p.text; val new = t.substring(0, start) + with + t.substring(end)
        if (trackChanges) return Runs.editTracked(p.runs, new, null, end).let { (runs, at) -> p.runs = runs; at }
        p.runs = Runs.edit(p.runs, new, null); return start + with.length
    }

    /** Puts suggestion [k] of [issue] in the text. False, and no change, when the paragraph is no longer the one that was checked. */
    fun fix(issue: RustDoc.GrammarIssue, k: Int): Boolean {
        val p = paras.getOrNull(issue.para) ?: return false; val with = issue.suggestions.getOrNull(k) ?: return false
        if (p.isBlock || p.text != issue.text) return false
        putText(p, issue.start, issue.end, with); return true
    }

    /** Puts the synonym [with] in place of the word at [word], and "an" for an "a" before it where needed. Returns where the cursor goes. */
    fun putSynonym(p: Para, word: IntRange, with: String): Int {
        val c = documents.core.thesaurusReplace(p.text, word.first.toUInt(), (word.last + 1).toUInt(), with)
        val at = putText(p, word.first, word.last + 1, with)
        // The article is its own change: in one change with the word, the word would take the format of the article.
        val article = c.text.removeSuffix(with).trimEnd(); val from = c.start.toInt()
        if (from >= word.first) return at
        val old = p.text.substring(from, word.first).trimEnd()
        if (old == article) return at
        val len = p.text.length; putText(p, from, from + old.length, article); return at + p.text.length - len
    }

    /** Text-only view for formats without tables/images: table rows become tab-separated lines, images are left out. */
    fun flatText(): List<Para> = paras.flatMap { p ->
        val t = p.table
        when { t != null -> t.cells.map { r -> Para(PStyle.BODY, r.joinToString("\t")) }; p.image != null -> emptyList()
            p.textBox != null -> listOf(Para(PStyle.BODY, p.textBox!!.text)); else -> listOf(p) }
    }
}

/**
 * Undo and redo for a document. [record] is called when edits settle (the editor calls it shortly after typing stops, and before
 * undo); it keeps the state before the change. Up to [limit] steps.
 */
class DocHistory(private val m: DocModel, private val limit: Int = 100) {
    /**
     * The paragraphs and the page setup / styles (which the page setup dialog replaces as a whole). [marks] are the numbers of the
     * paragraphs, so that a comment finds its paragraph again, and [rest] is what the document has beside them; only [replace] changes it.
     */
    private class State(val paras: List<ParaSnap>, val marks: IntArray, val looks: DocLooks, val rest: DocRest)
    private var rest = DocRest()
    /**
     * The state now. A paragraph that did not change keeps the snapshot object of the last state, so the steps share them and a step
     * of a large document costs about one reference per paragraph.
     */
    private fun state(before: List<ParaSnap>): State {
        val now = ArrayList<ParaSnap>(m.paras.size)
        for ((i, p) in m.paras.withIndex()) { val s = p.snap(); val old = before.getOrNull(i); now += if (old == s) old else s }
        return State(now, IntArray(m.paras.size) { m.paras[it].standsFor }, m.looks, rest)
    }
    /** Fewer steps for very long documents: about 4 million kept paragraph references in all (100 steps up to 40,000 paragraphs). */
    private val steps get() = (4_000_000 / m.paras.size.coerceAtLeast(1)).coerceIn(5, limit)
    /** Puts [s] back. [record] ran just before, so [last] is what the document has now. */
    private fun restore(s: State) {
        if (s.rest !== rest) rest.take(m)
        // A paragraph that is the same in both states stays the same object.
        val have = HashMap<Int, Int>(); last.marks.forEachIndexed { i, k -> have[k] = i }
        val old = m.paras.toList()
        val now = s.paras.mapIndexed { i, t ->
            val k = have[s.marks[i]]
            if (k != null && (last.paras[k] === t || last.paras[k] == t)) old[k] else t.toPara().also { it.standsFor = s.marks[i] }
        }
        m.paras.clear(); m.paras.addAll(now.ifEmpty { listOf(Para()) })
        m.looks = s.looks
        if (s.rest !== rest) { rest = s.rest; rest.give(m) }
        hang()
    }
    /** Comments and bookmarks go to the paragraphs that stand for theirs. */
    private fun hang() {
        if (m.comments.isEmpty() && m.bookmarks.isEmpty()) return
        val at = HashMap<Int, Para>(); m.paras.forEach { at[it.standsFor] = it }
        for (c in m.comments) c.para?.let { p -> at[p.standsFor]?.let { if (it !== p) c.para = it } }
        for (b in m.bookmarks) b.para?.let { p -> at[p.standsFor]?.let { if (it !== p) b.para = it } }
    }
    private val undos = ArrayDeque<State>()
    private val redos = ArrayDeque<State>()
    private var last: State = state(emptyList())
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private fun update() { canUndo = undos.isNotEmpty(); canRedo = redos.isNotEmpty() }
    private fun push(s: State) { undos.addLast(s); while (undos.size > steps) undos.removeFirst() }

    fun record() {
        val now = state(last.paras)
        if (now.paras == last.paras && now.looks == last.looks) return
        push(last); redos.clear(); last = now; update()
    }
    fun undo(): Boolean {
        record()
        val prev = undos.removeLastOrNull() ?: return false
        redos.addLast(last); restore(prev); last = prev; update(); return true
    }
    fun redo(): Boolean {
        val next = redos.removeLastOrNull() ?: return false
        undos.addLast(last); restore(next); last = next; update(); return true
    }

    /** The document becomes [new] (what a macro left), as one step. [new] gives its paragraphs away. */
    fun replace(new: DocModel) {
        record(); rest.take(m); push(last); redos.clear()
        m.paras.clear(); m.paras.addAll(new.paras); m.looks = new.looks
        rest = DocRest().also { it.take(new); it.give(m) }
        last = state(last.paras); update()
    }
}

/** What a document has beside its paragraphs and its looks. */
internal class DocRest {
    private var texts = emptyList<String>(); private var flags = emptyList<Boolean>()
    private var arts = HfArt() to HfArt()
    private var fonts = emptyList<EmbeddedFont>()
    private var kept: documents.core.DocKept? = null; private var leftOut = emptyList<UInt>()
    private var comments = emptyList<Comment>(); private var bookmarks = emptyList<Bookmark>()
    private var notes = emptyList<String>() to emptyList<String>()
    private var sections = emptyList<SectionProps>()

    fun take(m: DocModel) {
        texts = listOf(m.header, m.footer, m.firstHeader, m.firstFooter, m.evenHeader, m.evenFooter, m.watermark); flags = listOf(m.firstPage, m.evenOdd)
        arts = m.headerArt to m.footerArt; fonts = m.fonts; kept = m.kept; leftOut = m.leftOut
        comments = m.comments.toList(); bookmarks = m.bookmarks.toList(); notes = m.footnotes.toList() to m.endnotes.toList(); sections = m.sections.toList()
    }
    fun give(m: DocModel) {
        m.header = texts[0]; m.footer = texts[1]; m.firstHeader = texts[2]; m.firstFooter = texts[3]; m.evenHeader = texts[4]; m.evenFooter = texts[5]; m.watermark = texts[6]
        m.firstPage = flags[0]; m.evenOdd = flags[1]
        m.headerArt = arts.first; m.footerArt = arts.second; m.fonts = fonts; m.kept = kept; m.leftOut = leftOut
        m.comments.clear(); m.comments.addAll(comments); m.bookmarks.clear(); m.bookmarks.addAll(bookmarks)
        m.footnotes.clear(); m.footnotes.addAll(notes.first); m.endnotes.clear(); m.endnotes.addAll(notes.second)
        m.sections.clear(); m.sections.addAll(sections)
    }
}

