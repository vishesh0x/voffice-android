package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// Cell references, Name Box resolution and the other sheet rules below are implemented in the
// Rust core (rust/core/src/core_more.rs, refs.rs, numfmt.rs, value.rs); the observable Sheet /
// Workbook state stays here and applies what Rust decides.
fun colName(c: Int): String = documents.core.sheetColName(c)
fun colIndex(s: String): Int = documents.core.sheetColIndex(s)
/** The key of a cell in the model's maps: row in the high bits, column in the low 20. */
fun cellKey(r: Int, c: Int): Long = (r.toLong() shl 20) or c.toLong()
fun refName(r: Int, c: Int) = documents.core.cellRefName(r, c)
fun parseRef(s: String): Pair<Int, Int>? =
    documents.core.sheetParseRef(s).takeIf { it.size == 2 }?.let { it[0] to it[1] }

/** Parses "A1", "A1:C9" or "$A$1:$C$9" (any corner order) into [r1, c1, r2, c2], or null. */
fun parseRangeRef(s: String): List<Int>? =
    documents.core.sheetParseRangeRef(s).takeIf { it.size == 4 }

/** Where a Name Box entry points: a range on [sheet] (null = the current sheet). */
data class GoToTarget(val sheet: String?, val r1: Int, val c1: Int, val r2: Int, val c2: Int)

/**
 * Resolves a Name Box entry: a cell ("B12"), a range ("B12:D20"), either qualified with a sheet ("Data!B12",
 * "'My data'!$B$12:$D$20"), or a named range from [names] (name to a reference as above, as the Rust core stores them).
 * A name that is also a cell reference (e.g. "ABC1") is read as the reference, as in Excel. Null when nothing matches.
 */
fun resolveGoTo(input: String, names: Map<String, String> = emptyMap()): GoToTarget? =
    documents.core.resolveGoTo(input, names.keys.toList(), names.values.toList())
        ?.let { GoToTarget(it.sheet, it.r1, it.c1, it.r2, it.c2) }

class SheetErr(val code: String) { override fun toString() = code }

/** One cell border side: [style] 0 none, 1 thin, 2 medium, 3 thick, 4 double, 5 dashed, 6 dotted, 7 hair; [color] ARGB (0 = automatic). */
/** A picture over the grid. Its top-left corner is at cell ([row], [col]) plus [dx]/[dy]; all lengths in EMU (914400 to the inch). */
class SheetPicture(val row: Int, val col: Int, val dx: Long, val dy: Long, val cx: Long, val cy: Long, val bytes: ByteArray, val ext: String) {
    override fun equals(other: Any?) = other is SheetPicture && row == other.row && col == other.col && dx == other.dx && dy == other.dy &&
        cx == other.cx && cy == other.cy && ext == other.ext && bytes.contentEquals(other.bytes)
    override fun hashCode() = ((row * 31 + col) * 31 + cx.hashCode()) * 31 + bytes.contentHashCode()
}

data class BorderFmt(val style: Int = 0, val color: Int = 0)

/**
 * Cell appearance (same as sheet.rs CellFmt): number format [num] 0 General, 1 "0.00", 2 percent, 3 "#,##0", 4 "#,##0.00",
 * 5 date, 6 rupee, 7 dollar, 8 time, 9 date+time, 10 fraction, 11 scientific, 12 text, 13 "0.00%", 14 accounting dollars,
 * 15 red negatives, 16 custom (the format text is [numFmt]); [align] 0 auto, 1 left, 2 centre, 3 right; [valign] 0 auto,
 * 1 top, 2 centre, 3 bottom; [fill]/[color] ARGB (0 = none/automatic); [rotation] degrees -90..90, or 255 for vertical
 * text; [unlocked] cells stay editable on a protected sheet (Excel locks by default).
 */
data class CellFmt(val bold: Boolean = false, val italic: Boolean = false, val align: Int = 0, val num: Int = 0, val fill: Int = 0,
                   val underline: Boolean = false, /** text colour, ARGB; 0 = automatic */ val color: Int = 0,
                   val valign: Int = 0, val wrap: Boolean = false, val shrink: Boolean = false, val rotation: Int = 0,
                   val unlocked: Boolean = false,
                   val borderLeft: BorderFmt = BorderFmt(), val borderRight: BorderFmt = BorderFmt(),
                   val borderTop: BorderFmt = BorderFmt(), val borderBottom: BorderFmt = BorderFmt(),
                   /** Custom number-format text, used when [num] is 16. */ val numFmt: String = "",
                   /** Font size in half points; 0 = the workbook's default (11 pt). */ val size: Int = 0,
                   /** The whole look that the file gives the cell (font, pattern, theme colours), by its number in the Rust core; 0 = none. */
                   val look: Int = 0) {
    val plain get() = this == CellFmt()
    companion object { /** The number format "text" ([num]). */ const val TEXT = 12 }
    /** The text size against the default 11 pt (2.0 for a 22 pt title). */
    val sizeScale: Float get() = if (size > 0) (size / 22f).coerceIn(0.3f, 6f) else 1f
}

/** A chart over a cell range. [type]: 0 column, 1 line, 2 pie. With several columns the first one holds the category labels. */
/** An AutoFilter over columns [c1]..[c2] with its header on [row]; [cols] maps a filtered column to its allowed shown texts ("" = empty). */
/** One filter-by-colour column: rows show when the cell's fill (or font colour, when [font]) is [color] (ARGB). */
data class FilterColorCol(val col: Int, val color: Int, val font: Boolean = false)

data class AutoFilter(val row: Int, val c1: Int, val c2: Int, val cols: Map<Int, Set<String>> = emptyMap(),
                      val colorCols: List<FilterColorCol> = emptyList(),
                      /** Columns that the file filters in another way (dates, conditions, the highest values): they stay in the file. */
                      val otherCols: List<Int> = emptyList())

/** The format of the rows (or columns) [first] to [last]: a cell without one of its own has that of its row, else of its column. */
data class SheetBand(val rows: Boolean, val first: Int, val last: Int, val fmt: CellFmt)

/** A sparkline drawn in cell ([r], [c]) over r1..r2 x c1..c2. [kind]: 0 line, 1 column, 2 win/loss; [color] ARGB (0 = theme blue). */
data class SparklineSpec(val r: Int, val c: Int, val kind: Int = 0, val r1: Int, val c1: Int, val r2: Int, val c2: Int,
                         val color: Int = 0, val markers: Boolean = false)

data class ChartSpec(val type: Int, val r1: Int, val c1: Int, val r2: Int, val c2: Int, val header: Boolean, val title: String = "") {
    val range get() = "${refName(r1, c1)}:${refName(r2, c2)}"
}

class ChartData(val categories: List<String>, val series: List<Pair<String, List<Double>>>)

class SheetSnap(val cells: Map<Long, String>, val fmts: Map<Long, CellFmt>, val merges: List<Merge> = emptyList(), val cond: List<CondRule> = emptyList(), val validations: List<Validation> = emptyList(),
                val comments: Map<Long, String> = emptyMap(), val hiddenRows: List<Int> = emptyList(), val hiddenCols: List<Int> = emptyList(),
                val rowHeights: Map<Int, Float> = emptyMap(), val rowOutline: Map<Int, Int> = emptyMap(), val colOutline: Map<Int, Int> = emptyMap(),
                val sparklines: List<SparklineSpec> = emptyList(), val filter: AutoFilter? = null,
                /** The sheet this is from, so that it goes back there also after the tabs moved. */ val of: Sheet? = null,
                /** The last change of rows or columns in the workbook before this state (see [StructureStep]). */ internal val step: StructureStep? = null,
                /** The whole workbook, for a step that changed all of it (a macro); the rest is then empty. */ val whole: WholeBook? = null) {
    /** Kept entries (cells and formats): each costs about 70 bytes in a step. */
    val size: Int get() = whole?.size ?: cells.size + fmts.size + comments.size + rowHeights.size + rowOutline.size + colOutline.size + sparklines.size

    companion object {
        /** Undo keeps at most 100 steps (core UNDO_STEPS) and at most this many entries in all (about 100 MB), so a large sheet keeps fewer steps. */
        const val UNDO_ENTRIES = 1_500_000
        /** Drops the oldest steps of [stack] beyond those limits, but always keeps the newest step. */
        fun <T> trim(stack: MutableList<Pair<T, SheetSnap>>) {
            // How many oldest steps go is decided in the Rust core; the stack itself is state.
            repeat(documents.core.snapTrimDrop(stack.map { it.second.size.toLong() })) { stack.removeAt(0) }
        }
    }
}

/**
 * A number with a built-in format [code] (see [CellFmt.num]), done by the Rust core
 * (numfmt.rs, which owns every code). Code 16 needs the format text: see [Sheet.shown].
 */
fun fmtNum(v: Double, code: Int): String = documents.core.fmtNumCode(v, code)

/** A day number (day 0 = 1899-12-30, as in Excel and LibreOffice) as "YYYY-MM-DD"; null outside year 1900..9999. */
fun dateText(v: Double): String? = documents.core.dateText(v)

/**
 * A conditional format: cells in r1..r2 × c1..c2 whose value meets the condition are drawn with [fill] / [color] (ARGB, 0 = unchanged)
 * and [bold]. Same rule as sheet.rs CondRule; the first matching rule of a sheet wins.
 */
data class CondRule(val r1: Int, val c1: Int, val r2: Int, val c2: Int, val op: Int, val v1: String = "", val v2: String = "",
                    val fill: Int = 0, val color: Int = 0, val bold: Boolean = false,
                    /** Rule kind (see [KIND_CELL]..[KIND_RANK]); [color2]/[color3] are the colour scale's mid/high colours. */
                    val kind: Int = 0, val color2: Int = 0, val color3: Int = 0) {
    fun covers(r: Int, c: Int) = r in r1..r2 && c in c1..c2
    companion object {
        /** Kinds: cell-value (op below); data bar (fill = bar colour, v1/v2 = min/max or blank); colour scale (fill = low,
         *  color2 = mid, color3 = high, v1 = mid percentile or blank for 2-colour); icon set (op = set id 0 arrows,
         *  1 circles, 2 flags; v1 = comma thresholds or blank); top/bottom (op 0 top, 1 bottom, 2 above average,
         *  3 below average; v1 = count, v2 = "%" for percent); formula (v1 = "=…" relative to the top-left cell); other
         *  tests of a file (dates, repeated values, text). Same as sheet.rs CondRule. */
        const val KIND_CELL = 0; const val KIND_DATA_BAR = 1; const val KIND_COLOR_SCALE = 2; const val KIND_ICON_SET = 3; const val KIND_RANK = 4; const val KIND_FORMULA = 5; const val KIND_OTHER = 6
        const val GT = 0; const val LT = 1; const val GE = 2; const val LE = 3; const val EQ = 4; const val NE = 5
        const val BETWEEN = 6; const val NOT_BETWEEN = 7; const val CONTAINS = 8; const val BLANK = 9; const val NOT_BLANK = 10
        /** Whether a cell with [value] (shown as [shown]) meets [op]. Empty cells only meet the blank rules; comparisons of text are
         *  case-insensitive, and an operand that is a formula (=…) is kept for the file but never matches here. */
        fun meets(op: Int, v1: String, v2: String, value: Any, shown: String): Boolean =
            documents.core.condMeets(op, v1, v2, value as? Double, shown)
    }
}

/**
 * Data validation on r1..r2 × c1..c2 (same as sheet.rs Validation). A list offers [items], or the cells of the range in [v1]
 * ("=$F$1:$F$3"); the other kinds compare the entry (a whole number, any number, or the text's length) with [op] against v1 / v2.
 */
data class Validation(val r1: Int, val c1: Int, val r2: Int, val c2: Int, val kind: Int, val op: Int = CondRule.BETWEEN, val v1: String = "",
                      val v2: String = "", val items: List<String> = emptyList(), val allowBlank: Boolean = true,
                      val errorTitle: String = "", val error: String = "") {
    fun covers(r: Int, c: Int) = r in r1..r2 && c in c1..c2
    companion object {
        const val LIST = 0; const val WHOLE = 1; const val DECIMAL = 2; const val TEXT_LENGTH = 3
        /** Kinds that a file can have and that the form does not make; [HINT] refuses nothing. */
        const val DATE = 4; const val TIME = 5; const val FORMULA = 6; const val HINT = 7
        /** Whether [n] meets [op] against [a] (and [b]); bounds given as formulas cannot be checked here and pass. */
        fun compare(op: Int, n: Double, a: String, b: String): Boolean =
            documents.core.validationCompare(op, n, a, b)
    }
}

/** A merged range r1..r2 × c1..c2 (inclusive). */
data class Merge(val r1: Int, val c1: Int, val r2: Int, val c2: Int) {
    fun overlaps(o: Merge) = r1 <= o.r2 && o.r1 <= r2 && c1 <= o.c2 && o.c1 <= c2
}

/**
 * Raw cell text (formulas start with '=') and the cell looks, as Compose state the screens observe. Formulas are calculated by the
 * Rust engine (rust/core/src/book.rs, see [SheetCalc]): each change is sent there, and the values of a sheet's formulas come back in
 * one call after a change.
 */
class Sheet(var name: String) {
    val cells = mutableStateMapOf<Long, String>()
    val fmts = mutableStateMapOf<Long, CellFmt>()
    val charts = mutableStateListOf<ChartSpec>()
    /** Pictures over the grid, such as a logo. */
    val pictures = mutableStateListOf<SheetPicture>()
    /** Column widths that are not the default, in characters (Excel's unit); the grid and the files use them. */
    val colWidths = mutableStateMapOf<Int, Float>()
    /** Rows at the top and columns at the left that stay in view while scrolling. */
    var freezeRows by androidx.compose.runtime.mutableIntStateOf(0)
    var freezeCols by androidx.compose.runtime.mutableIntStateOf(0)
    // The view / tab state below is held here so the grid observes it; the Rust codecs carry it too (see RustCore).
    /** Hidden sheets are left out of the tab bar (a workbook always keeps at least one visible sheet). */
    var hidden by androidx.compose.runtime.mutableStateOf(false)
    /** Tab colour as ARGB; 0 = none. */
    var tabColor by androidx.compose.runtime.mutableIntStateOf(0)
    /** Protected sheets refuse edits in the UI (no password: anyone can unprotect, as with an unpassworded Excel sheet). */
    var sheetProtected by androidx.compose.runtime.mutableStateOf(false)
    /** Whether the grid lines are drawn. */
    var showGridlines by androidx.compose.runtime.mutableStateOf(true)
    /** Rows / columns hidden by hand (not by a filter); kept sorted, without repeats. */
    val hiddenRows = androidx.compose.runtime.mutableStateListOf<Int>()
    val hiddenCols = androidx.compose.runtime.mutableStateListOf<Int>()
    /** Cell notes by cell key; an empty note is not stored. */
    val comments = mutableStateMapOf<Long, String>()
    /** The values that the program that saved the file calculated for formulas, by cell key (as the Rust core's
     *  FormulaValueRec). The engine shows one when it cannot calculate the formula (a link to another file, an unknown
     *  function). Setting the cell drops it. */
    val savedValues = HashMap<Long, documents.core.FormulaValueRec>()
    /** Row heights that differ from the default, in points. */
    val rowHeights = mutableStateMapOf<Int, Float>()
    /** Group/outline level per row / column (1..7; absent = not grouped). */
    val rowOutline = mutableStateMapOf<Int, Int>()
    val colOutline = mutableStateMapOf<Int, Int>()
    /** Sparklines drawn in cells. */
    val sparklines = mutableStateListOf<SparklineSpec>()
    /** All that the file says about the sheet and this model does not hold (print setup, Excel Tables, links, shapes, array
     *  formulas): each engine made from the sheet starts from it. Null for a new sheet. */
    var base: documents.core.SheetEngine? = null
    /** Formats of whole rows and columns. */
    var bands by androidx.compose.runtime.mutableStateOf<List<SheetBand>>(emptyList())
    /** The width (characters) of columns and the height (points) of rows without a size of their own; null = the usual ones. */
    var usualCol by androidx.compose.runtime.mutableStateOf<Float?>(null)
    var usualRow by androidx.compose.runtime.mutableStateOf<Float?>(null)
    /** Cells with the number 0 show nothing. */
    var hideZeros by androidx.compose.runtime.mutableStateOf(false)
    private fun bandFmt(r: Int, c: Int): CellFmt {
        if (bands.isEmpty()) return PLAIN
        return (bands.firstOrNull { it.rows && r in it.first..it.last } ?: bands.firstOrNull { !it.rows && c in it.first..it.last })?.fmt ?: PLAIN
    }
    /** The sparkline drawn in (r, c), if any. */
    fun sparklineAt(r: Int, c: Int): SparklineSpec? = sparklines.firstOrNull { it.r == r && it.c == c }
    /** Whether (r, c) refuses edits on a protected sheet (locked unless its format is [CellFmt.unlocked]). */
    fun isLocked(r: Int, c: Int): Boolean = !fmtOf(r, c).unlocked
    fun commentAt(r: Int, c: Int): String = comments[cellKey(r, c)] ?: ""
    fun setComment(r: Int, c: Int, text: String) { if (text.isBlank()) comments.remove(cellKey(r, c)) else comments[cellKey(r, c)] = text }
    fun colVisible(c: Int): Boolean = c !in hiddenCols
    /** Hides or shows rows [r1]..[r2] / columns [c1]..[c2]. */
    fun setRowsHidden(r1: Int, r2: Int, hide: Boolean) = setHidden(hiddenRows, r1, r2, hide)
    fun setColsHidden(c1: Int, c2: Int, hide: Boolean) = setHidden(hiddenCols, c1, c2, hide)
    private fun setHidden(list: MutableList<Int>, a: Int, b: Int, hide: Boolean) {
        val updated = documents.core.hiddenUpdate(list.toList(), a, b, hide)
        list.clear(); list.addAll(updated)
    }
    /** AutoFilter: rows below its header row show only when they match every filtered column (same rule as sheet.rs). */
    var filter by androidx.compose.runtime.mutableStateOf<AutoFilter?>(null)
    /** Conditional formats; the first rule that covers a cell and whose condition it meets decides its look. */
    val cond = mutableStateListOf<CondRule>()
    /** The looks of before, for the time in which the formulas calculate. */
    @Volatile private var lastLooks: Map<Int, Map<Long, documents.core.CondLookRec>> = emptyMap()
    // What the rules give the cells, worked out in the Rust core for blocks of rows as they are asked for; a change of a cell or a
    // rule starts again. Formula rules (=$B2>10) read the whole workbook.
    private var epoch by androidx.compose.runtime.mutableIntStateOf(0)
    private val condLooks by androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.referentialEqualityPolicy()) {
        epoch; cond.toList(); java.util.concurrent.ConcurrentHashMap<Int, Map<Long, documents.core.CondLookRec>>()
    }
    /** What the conditional formats give (r, c): fill, text, data bar and icon; null for nothing. */
    fun condLook(r: Int, c: Int): documents.core.CondLookRec? {
        if (cond.isEmpty() || cond.none { it.covers(r, c) }) return null
        val at = r / COND_BLOCK
        if (waits()) return lastLooks[at]?.get(cellKey(r, c))
        if (book?.away != null) lastLooks = condLooks
        return condLooks.getOrPut(at) { SheetCalc.condLooks(this, at * COND_BLOCK, (at + 1) * COND_BLOCK - 1) }[cellKey(r, c)]
    }
    /** Data validations: lists to pick from and limits on what can be typed. */
    val validations = mutableStateListOf<Validation>()
    fun validationFor(r: Int, c: Int): Validation? = validations.firstOrNull { it.covers(r, c) }
    /** The choices of a list validation: its items, or the shown values of its range on this sheet (empty cells and repeats left out). */
    fun choices(v: Validation): List<String> {
        if (v.items.isNotEmpty()) return v.items
        // The range the choices come from is decided in the Rust core; reading the shown
        // values of this sheet's cells stays here.
        val range = documents.core.choicesRange(v.v1)
        if (range.size != 4) return emptyList()
        val out = LinkedHashSet<String>()
        for (r in range[0]..range[2]) for (c in range[1]..range[3])
            shown(r, c).takeIf { it.isNotBlank() }?.let { out += it }
        return out.toList()
    }
    /** The validation that refuses [text] in (r, c), or null when it is allowed (the rule is worked out in the Rust core, formulas too). */
    fun refusal(r: Int, c: Int, text: String): Validation? =
        validationFor(r, c)?.takeUnless { SheetCalc.takesEntry(this, r, c, text) }
    /** Puts what a person typed in (r, c): "5%", "24/12/2026", "₹1,200" become numbers, with their format when the cell has none. */
    fun enter(r: Int, c: Int, text: String) {
        val e = documents.core.typedEntry(text)
        val f = fmtOf(r, c)
        // A cell with the text format takes everything as text.
        if (f.num == CellFmt.TEXT && !text.startsWith("=")) { set(r, c, if (e.raw != text || parseNumber(text) != null) "'$text" else text); return }
        set(r, c, e.raw)
        if (e.num != 0 && f.num == 0) setFmt(r, c, f.copy(num = e.num, numFmt = e.numFmt))
    }
    /** The text to edit in (r, c): a date, a time or a percent as a person writes it. */
    fun editable(r: Int, c: Int): String {
        val t = raw(r, c); val f = fmtOf(r, c)
        return if (t.isEmpty() || f.num == 0 || t.startsWith("=")) t else documents.core.editableEntry(t, f.num, f.numFmt)
    }
    /** Merged ranges: the top-left cell holds the value and is drawn over the whole range (same as sheet.rs). */
    val merges = mutableStateListOf<Merge>()
    /** The merged range whose top-left cell is (r, c), if any. */
    fun mergeAt(r: Int, c: Int): Merge? = merges.firstOrNull { it.r1 == r && it.c1 == c }
    /** The merged range that covers (r, c), anchor included. */
    fun mergeCovering(r: Int, c: Int): Merge? = merges.firstOrNull { r in it.r1..it.r2 && c in it.c1..it.c2 }
    /** Merges r1..r2 × c1..c2, replacing ranges it overlaps; the values of the other cells stay (hidden), as Excel keeps the top-left. */
    fun merge(r1: Int, c1: Int, r2: Int, c2: Int) {
        val m = Merge(minOf(r1, r2), minOf(c1, c2), maxOf(r1, r2), maxOf(c1, c2))
        merges.removeAll { it.overlaps(m) }
        if (m.r1 != m.r2 || m.c1 != m.c2) merges += m
    }
    fun unmerge(r: Int, c: Int) { mergeCovering(r, c)?.let { merges.remove(it) } }
    fun rowVisible(r: Int): Boolean {
        val f = filter ?: return r !in hiddenRows
        // The filter decision is in the Rust core; this gathers the row's shown texts and colours.
        return documents.core.rowVisibleDecision(
            r in hiddenRows, true, f.row, rows, r,
            f.cols.values.map { it.toList() },
            f.cols.keys.map { shown(r, it) },
            f.colorCols.map { it.color },
            f.colorCols.map { cc -> val fmt = fmtOf(r, cc.col); if (cc.font) fmt.color else fmt.fill },
        )
    }
    fun fmtOf(r: Int, c: Int) = fmts[cellKey(r, c)] ?: bandFmt(r, c)
    /** How (r, c) is drawn: its own format with the fill and text format of its conditional formats on top. */
    fun lookOf(r: Int, c: Int): CellFmt {
        val f = fmtOf(r, c); val k = condLook(r, c) ?: return f
        return f.copy(fill = if (k.fill != 0u) k.fill.toInt() else f.fill, color = if (k.color != 0u) k.color.toInt() else f.color,
            bold = f.bold || k.bold, italic = f.italic || k.italic, underline = f.underline || k.underline)
    }
    fun setFmt(r: Int, c: Int, f: CellFmt) { if (f == bandFmt(r, c)) fmts.remove(cellKey(r, c)) else fmts[cellKey(r, c)] = f }
    /** Text as shown in the grid (applies the number format to numbers). */
    fun shown(r: Int, c: Int): String {
        val v = value(r, c); if (v !is Double) return fmt(v)
        if (hideZeros && v == 0.0) return ""
        val f = fmtOf(r, c)
        return if (f.num == 16 && f.numFmt.isNotEmpty()) documents.core.fmtCustom(v, f.numFmt) else fmtNum(v, f.num)
    }
    fun chartData(spec: ChartSpec): ChartData {
        // A chart range from a file can name billions of cells: the core stops it at the cells in use.
        val (r1, c1, r2, c2) = documents.core.chartRect(spec.r1, spec.c1, spec.r2, spec.c2, rows, cols)
        val shownGrid = (r1..r2).map { r -> (c1..c2).map { c -> shown(r, c) } }
        val values = (r1..r2).map { r -> (c1..c2).map { c -> (value(r, c) as? Double) ?: 0.0 } }
        val isNumber = (r1..r2).map { r -> (c1..c2).map { c -> value(r, c) is Double } }
        val d = documents.core.chartDataPlan(r1, c1, r2, c2, spec.header, shownGrid, values, isNumber)
        return ChartData(d.categories, d.seriesNames.zip(d.seriesValues))
    }
    fun raw(r: Int, c: Int) = cells[cellKey(r, c)] ?: ""
    fun set(r: Int, c: Int, v: String) {
        val k = cellKey(r, c)
        if (v.isEmpty()) cells.remove(k) else cells[k] = v
        savedValues.remove(k)
        calc.edited(k, v)
        changed()
    }
    /** The rows and columns in use. Kept until a cell changes: the screen asks for it at each row, and to count looks at every cell. */
    private val extent = derivedStateOf {
        var r = -1L; var c = -1L
        for (k in cells.keys) { r = maxOf(r, k shr 20); c = maxOf(c, k and 0xFFFFF) }
        (r + 1).toInt() to (c + 1).toInt()
    }
    val rows get() = extent.value.first
    val cols get() = extent.value.second

    // Formula values come from the Rust engine: the first value asked for after a change sends the changes there and gets the values
    // of all this sheet's formulas back in one call ([SheetCalc.values]); a change anywhere in the workbook drops them (formulas on
    // other sheets may read this one). The same memo rules (cycles, long chains) apply in Rust.
    @Volatile private var memo: Map<Long, Any>? = null
    @Volatile private var generation = 0
    /** What the Rust engine has not seen yet (see [SheetCalc]). */
    internal val calc = SheetCalc.Changes()
    /** The workbook this sheet belongs to, for references to other sheets ("Sales!B2"); set by [Workbook]. */
    var book: Workbook? = null
    private fun forget() { generation++; memo = null; formulas = -1; if (cond.isNotEmpty()) epoch++; if (charts.isNotEmpty() || keptOver) overStamp++ }
    /** Counts the changes that can give the charts over the cells another look (see [overCells]). */
    var overStamp by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    /** Whether the file has charts or shapes over the cells that only the core knows. */
    val keptOver: Boolean get() = base?.hasKeptOver() == true
    /** What is over the cells, from the bottom to the top: pictures, charts with the values of now, and the shapes of the file. */
    fun overCells(): List<SheetOver> = when {
        charts.isNotEmpty() || keptOver -> SheetCalc.overCells(this)
        else -> pictures.indices.map { SheetOver(SheetOver.PICTURE, it) }
    }
    // Formulas on other sheets may read this one: a change clears the whole workbook's cache.
    private fun changed() { book?.sheets?.forEach { it.forget() } ?: forget() }
    /** Drops cached values (after a sheet is added, renamed or removed, references by name may resolve differently). */
    fun changedAll() = changed()
    /** The cells were replaced as a whole (undo, a structural edit, a copy): the Rust engine reloads the sheet. */
    internal fun reloaded() { calc.all(); changed() }

    /** Evaluated value: Double, String, Boolean or SheetErr. */
    fun value(r: Int, c: Int): Any {
        val t = raw(r, c)   // always read the cell: this read is what makes Compose recompose after an edit
        val k = cellKey(r, c)
        if (!t.startsWith("=")) {
            // An empty cell may show part of an array a formula spilled (=SEQUENCE(5), =FILTER(...)).
            if (t.isEmpty() && hasFormulas()) values()[k]?.let { return it }
            return literal(t)
        }
        return values()[k] ?: if (waits()) "" else SheetErr("#ERR!")
    }

    /** The values of before, for the time in which the formulas calculate. */
    @Volatile private var last: Map<Long, Any> = emptyMap()
    /** Counts the times that the formulas calculated away from the screen, or that the functions of macros changed: who reads a value draws again then. */
    private var arrived by androidx.compose.runtime.mutableIntStateOf(0)
    private val busy = java.util.concurrent.atomic.AtomicBoolean()

    /** The formulas can use other functions now, and no cell changed: the screen reads the values again. */
    internal fun otherFunctions() { arrived++ }

    /** Whether the values of now are not there yet and the screen asks: they come from a thread of their own (see [CalcAway]). */
    private fun waits(): Boolean {
        arrived   // always read: also a value from before the functions of macros came is read again when they come
        val away = book?.away?.takeIf { it.onScreen } ?: return false
        if (memo != null) return false
        if (busy.compareAndSet(false, true)) away.later { try { values() } finally { busy.set(false); arrived++ } }
        return true
    }

    /// The values of this sheet's formulas and of the cells their arrays spilled into, by cell key.
    private fun values(): Map<Long, Any> {
        if (waits()) return last
        memo?.let { return it }
        synchronized(SheetCalc.lock) {
            memo?.let { return it }
            val g = generation
            val m = SheetCalc.values(this)
            last = m
            if (generation == g) memo = m
            return m
        }
    }

    /** Whether any cell holds a formula; worked out once per change. */
    @Volatile private var formulas: Int = -1
    private fun hasFormulas(): Boolean {
        var f = formulas
        if (f < 0) { f = if (cells.values.any { it.startsWith("=") }) 1 else 0; formulas = f }
        return f == 1
    }

    /** A typed value: a number, TRUE / FALSE, or text. Same rule as value.rs parse_number and the literal branch of Sheet::eval_in:
     *  a leading apostrophe marks text that would otherwise read as a number, TRUE / FALSE or a formula ("'00123" is the text 00123). */
    private fun literal(t: String): Any =
        if (t.startsWith("'")) t.substring(1) else parseNumber(t) ?: when (t.lowercase()) { "true" -> true; "false" -> false; else -> t }

    fun display(r: Int, c: Int): String = fmt(value(r, c))

    // Structural edits keep formulas pointing at the same cells, as spreadsheets do: references at or after the change move, a range
    // grows or shrinks when the change falls inside it, a reference to a deleted cell becomes #REF!. Charts move the same way.
    fun insertRow(at: Int) = shift(rowAt = at, delta = 1)
    fun deleteRow(at: Int) = shift(rowAt = at, delta = -1)
    fun insertCol(at: Int) = shift(colAt = at, delta = 1)
    fun deleteCol(at: Int) = shift(colAt = at, delta = -1)
    private fun shift(rowAt: Int = -1, colAt: Int = -1, delta: Int) {
        SheetCalc.edit(this) { e, i ->
            when {
                rowAt >= 0 && delta > 0 -> e.insertRow(i, rowAt.toUInt())
                rowAt >= 0 -> e.deleteRow(i, rowAt.toUInt())
                delta > 0 -> e.insertCol(i, colAt.toUInt())
                else -> e.deleteCol(i, colAt.toUInt())
            }
        }
        // Everything else (hidden rows/columns, heights, outlines, notes, sparklines, filter, rules) moves in the
        // Rust sheet and comes back through the copy above, by the same rules as sheet.rs Sheet::shift.
    }
    /**
     * Sorts data rows by a column (header row 0 stays when [header]). Rows are compared by their evaluated values (numbers before
     * text, text case-insensitively, blanks last) and move whole: values, formats, and formulas, whose relative references move with
     * their row (=B2*C2 on row 2 becomes =B5*C5 on row 5); $-anchored references stay. Done by the Rust engine (Book::sort_by).
     */
    fun sortBy(col: Int, asc: Boolean, header: Boolean) = SheetCalc.edit(this) { e, i -> e.sortBy(i, col.toUInt(), asc, header) }
    fun snapshot() = SheetSnap(cells.toMap(), fmts.toMap(), merges.toList(), cond.toList(), validations.toList(), comments.toMap(), hiddenRows.toList(), hiddenCols.toList(),
        rowHeights.toMap(), rowOutline.toMap(), colOutline.toMap(), sparklines.toList(), filter, this, book?.step)
    fun restore(s: SheetSnap) {
        book?.goTo(s.step)
        cells.clear(); cells.putAll(s.cells); fmts.clear(); fmts.putAll(s.fmts); merges.clear(); merges.addAll(s.merges)
        cond.clear(); cond.addAll(s.cond); validations.clear(); validations.addAll(s.validations)
        comments.clear(); comments.putAll(s.comments)
        hiddenRows.clear(); hiddenRows.addAll(s.hiddenRows); hiddenCols.clear(); hiddenCols.addAll(s.hiddenCols)
        rowHeights.clear(); rowHeights.putAll(s.rowHeights)
        rowOutline.clear(); rowOutline.putAll(s.rowOutline); colOutline.clear(); colOutline.putAll(s.colOutline)
        sparklines.clear(); sparklines.addAll(s.sparklines); filter = s.filter
        reloaded()
    }

    /** The parts that a change of rows and columns moves too, and that a [SheetSnap] of this sheet does not have. */
    internal fun layout() = SheetLayout(charts.toList(), pictures.toList(), colWidths.toMap(), bands, freezeRows, freezeCols, cond.toList(), validations.toList(), base)

    /** Takes each part of [to] that still is as in [from]; one that was changed since then stays. */
    internal fun relayout(from: SheetLayout, to: SheetLayout) {
        fun <T> MutableList<T>.go(a: List<T>, b: List<T>) { if (a != b && toList() == a) { clear(); addAll(b) } }
        charts.go(from.charts, to.charts); pictures.go(from.pictures, to.pictures)
        cond.go(from.cond, to.cond); validations.go(from.validations, to.validations)
        if (from.colWidths != to.colWidths && colWidths.toMap() == from.colWidths) { colWidths.clear(); colWidths.putAll(to.colWidths) }
        if (bands == from.bands) bands = to.bands
        if (freezeRows == from.freezeRows && freezeCols == from.freezeCols) { freezeRows = to.freezeRows; freezeCols = to.freezeCols }
        base = to.base
    }

    private companion object { val PLAIN = CellFmt(); const val COND_BLOCK = 64 }
}

/** See [Sheet.layout]. */
class SheetLayout internal constructor(val charts: List<ChartSpec>, val pictures: List<SheetPicture>, val colWidths: Map<Int, Float>, val bands: List<SheetBand>,
                           val freezeRows: Int, val freezeCols: Int, val cond: List<CondRule>, val validations: List<Validation>, val base: documents.core.SheetEngine?)

/**
 * One change of the rows or columns of a sheet, with what it did to the rest of the workbook: formulas on other sheets, workbook names,
 * rules, charts and print areas follow the cells. The steps make a chain, so an undo takes them back and a redo does them again.
 */
class StructureStep internal constructor(val prev: StructureStep?, val sheets: List<Triple<Sheet, SheetLayout, SheetLayout>>,
                             /** Formulas on other sheets: cell, text before, text after. */ val cells: List<Pair<Sheet, List<Triple<Long, String, String>>>>,
                             /** Workbook names: name, formula before, formula after. */ val names: List<Triple<String, String, String>>)

/** All of a workbook as it was: each sheet with all that the core needs to make it again. */
class WholeBook internal constructor(internal val sheets: List<Pair<Sheet, documents.core.SheetEngine>>, internal val names: Map<String, String>, internal val step: StructureStep?, val size: Int)

/** Sheets of one file. Sheets that do not belong to a workbook yet join this one (a temporary one-sheet copy for export does not take them). */
/** Where the formulas calculate while they use functions of macros: a function can take seconds, so the screen does not wait for it. */
interface CalcAway {
    /** Whether this is the thread that the screen draws on. */
    val onScreen: Boolean
    /** Runs [job] on a thread of its own. */
    fun later(job: () -> Unit)
}

class Workbook(val sheets: MutableList<Sheet>) {
    /** The functions of the macros that the formulas can use, after the yes of the person. */
    internal var functions: documents.core.MacroFunctions? = null; private set
    internal var away: CalcAway? = null; private set
    /** Lets the formulas use the functions [f] of the macros. Null takes them away. */
    fun useFunctions(f: documents.core.MacroFunctions?, away: CalcAway) {
        if (f == null && functions == null) return
        functions = f; this.away = away.takeIf { f != null }
        sheets.forEach { it.changedAll() }
        sheets.forEach { it.otherFunctions() }
    }
    /** Workbook names (name to formula text such as "Data!$A$1:$A$9" or "=0.18"): filled from the file by RustCore,
     *  used by the Name Box and sent to the Rust engine for formula evaluation (see SheetCalc). */
    val names = mutableStateMapOf<String, String>()
    /** The sheet that shows when the file opens. */
    var active = 0
    /** How a CSV or TSV file was written (its signs, quotes, letters and line ends), so that Save makes the same kind. */
    var csvForm: documents.core.CsvForm? = null
    /** The last change of rows or columns. */
    internal var step: StructureStep? = null
    /** Takes back, or does again, the changes of rows and columns between now and [to], outside the cells of their own sheet. */
    internal fun goTo(to: StructureStep?) {
        if (step === to) return
        fun chain(s: StructureStep?) = generateSequence(s) { it.prev }.toList()
        val here = chain(step); val there = chain(to)
        val back = here.takeWhile { h -> there.none { it === h } }
        val again = there.takeWhile { t -> here.none { it === t } }.asReversed()
        fun apply(s: StructureStep, undo: Boolean) {
            for ((sh, a, b) in s.sheets) if (undo) sh.relayout(b, a) else sh.relayout(a, b)
            for ((sh, list) in s.cells) {
                for ((k, a, b) in list) { val (from, into) = if (undo) b to a else a to b; if (sh.cells[k] == from) sh.cells[k] = into }
                sh.calc.all()
            }
            for ((n, a, b) in s.names) { val (from, into) = if (undo) b to a else a to b; if (names[n] == from) names[n] = into }
        }
        back.forEach { apply(it, true) }; again.forEach { apply(it, false) }
        step = to
        sheets.forEach { it.changedAll() }
    }
    init { sheets.forEach { if (it.book == null) it.book = this } }

    /** All of the workbook as it is now, for a step that can change everything. The engines are copies for a macro too. */
    fun whole() = WholeBook(sheets.map { it to RustCore.engineFor(it) }, names.toMap(), step, sheets.sumOf { it.cells.size + it.fmts.size })
    /** The engines of [b], in the order of the sheets. */
    fun engines(b: WholeBook): List<documents.core.SheetEngine> = b.sheets.map { it.second }
    /** Puts the state [b] back. */
    fun restore(b: WholeBook) {
        become(b.sheets); names.clear(); names.putAll(b.names); step = b.step
    }
    /** Takes the sheets that a macro left: a sheet keeps its place on the screen when it has its name still, or its number when only the name changed. */
    fun take(after: List<documents.core.SheetEngine>) {
        val old = sheets.toList(); val left = after.map { it.name() }
        val rest = old.filter { o -> left.none { it == o.name } }.toMutableList()
        become(after.mapIndexed { i, e ->
            val same = old.firstOrNull { it.name == e.name() } ?: old.getOrNull(i)?.takeIf { old.size == after.size && it in rest }?.also { rest -= it }
            (same ?: Sheet(e.name())) to e
        })
        names.clear(); after.firstOrNull()?.names()?.forEach { names[it.name] = it.formula }
    }
    private fun become(list: List<Pair<Sheet, documents.core.SheetEngine>>) {
        sheets.forEach { s -> if (list.none { it.first === s }) s.book = null }
        if (sheets.size != list.size || list.indices.any { sheets[it] !== list[it].first }) { sheets.clear(); sheets.addAll(list.map { it.first }) }
        for ((s, e) in list) { s.book = this; s.name = e.name(); RustCore.copyInto(e, s) }
        sheets.forEach { it.reloaded() }
    }
    /** Moves sheet [i] by [delta] places in the tab order; false when it would leave the ends. */
    fun moveSheet(i: Int, delta: Int): Boolean {
        val j = i + delta
        if (i !in sheets.indices || j !in sheets.indices) return false
        val s = sheets.removeAt(i); sheets.add(j, s)
        sheets.forEach { it.changedAll() }   // sheet order feeds the Rust engine's index mapping
        return true
    }
    /** The sheet called [name] (without case), or null. */
    fun sheet(name: String): Sheet? = sheets.firstOrNull { it.name.equals(name, ignoreCase = true) }
    fun addSheet(s: Sheet): Sheet { s.book = this; sheets.add(s); return s }
    /** Removes sheet [i] (a workbook keeps at least one sheet). */
    fun removeSheet(i: Int): Boolean { if (sheets.size <= 1 || i !in sheets.indices) return false; sheets.removeAt(i).book = null; sheets.forEach { it.changedAll() }; return true }
    /** A copy of sheet [i] (cells, formats, widths, merges, freeze, filter, charts) inserted after it, named "Name (2)". */
    fun duplicateSheet(i: Int): Sheet? {
        val src = sheets.getOrNull(i) ?: return null
        val c = Sheet(documents.core.duplicateSheetName(src.name, sheets.map { it.name })).also { it.book = this }
        c.cells.putAll(src.cells); c.fmts.putAll(src.fmts); c.colWidths.putAll(src.colWidths); c.merges.addAll(src.merges); c.charts.addAll(src.charts); c.cond.addAll(src.cond); c.validations.addAll(src.validations)
        c.freezeRows = src.freezeRows; c.freezeCols = src.freezeCols; c.filter = src.filter
        // The copy is shown even when the original is hidden; the rest of the view state carries over.
        c.tabColor = src.tabColor; c.sheetProtected = src.sheetProtected; c.showGridlines = src.showGridlines
        c.hiddenRows.addAll(src.hiddenRows); c.hiddenCols.addAll(src.hiddenCols); c.comments.putAll(src.comments)
        c.rowHeights.putAll(src.rowHeights); c.rowOutline.putAll(src.rowOutline); c.colOutline.putAll(src.colOutline)
        c.sparklines.addAll(src.sparklines); c.pictures.addAll(src.pictures)
        c.bands = src.bands; c.usualCol = src.usualCol; c.usualRow = src.usualRow; c.hideZeros = src.hideZeros; c.savedValues.putAll(src.savedValues)
        c.base = src.base?.baseOfCopy(c.name)
        sheets.add(i + 1, c); return c
    }
    /**
     * Renames [s] and rewrites every formula in the workbook that refers to it ("=Data!B2", "='Old name'!A1:B3"), as other
     * spreadsheets do, so renaming never turns references into errors. Text inside quoted strings is left alone.
     */
    fun renameSheet(s: Sheet, name: String) {
        val old = s.name; val new = name.trim()
        if (old == new) return
        s.name = new
        for (sh in sheets) {
            val formulas = sh.cells.entries.filter { it.value.startsWith("=") }
            if (formulas.isEmpty()) continue
            val renamed = documents.core.formulasRenameSheet(formulas.map { it.value }, old, new)
            var any = false
            formulas.forEachIndexed { j, e -> if (renamed[j] != e.value) { sh.cells[e.key] = renamed[j]; any = true } }
            if (any) sh.calc.all()
        }
        // Names, rules and what the file has more (links, print areas, charts) point to the sheet too.
        fun fix(f: String) = if ('!' in f) documents.core.formulasRenameSheet(listOf(f), old, new)[0] else f
        for ((n, f) in names.toMap()) { val g = fix(f); if (g != f) names[n] = g }
        for (sh in sheets) {
            sh.cond.indices.forEach { k -> val r = sh.cond[k]; val g = r.copy(v1 = fix(r.v1), v2 = fix(r.v2)); if (g != r) sh.cond[k] = g }
            sh.validations.indices.forEach { k -> val v = sh.validations[k]; val g = v.copy(v1 = fix(v.v1), v2 = fix(v.v2)); if (g != v) sh.validations[k] = g }
            sh.base = sh.base?.baseAfterRename(old, new)
        }
        sheets.forEach { it.changedAll() }
    }
    /** A sheet name is usable when it is not empty, has no []:*?/\ and no other sheet has it. */
    fun nameOk(name: String, except: Sheet? = null) =
        documents.core.sheetNameOk(name, sheets.filter { it !== except }.map { it.name })
}

/** How a sheet name is written in a formula: bare when it is a plain word, otherwise in single quotes with ' doubled. */
fun sheetRefName(name: String): String = documents.core.sheetRefName(name)

/** [f] with references to sheet [old] (any case, quoted or bare, followed by "!") pointing at [new] instead. */
fun renameSheetRefs(f: String, old: String, new: String): String = documents.core.formulasRenameSheet(listOf(f), old, new)[0]

/** A number as typed in a cell: the Rust core's parse_number rule (value.rs), which formulas use for the same text. */
fun parseNumber(s: String): Double? = documents.core.sheetParseNumber(s)

/** Cells of [s] whose text (the formula for formula cells) or shown value contains [q], row by row: the Find bar's options are [matchCase] and [wholeWords]. */
fun findCells(s: Sheet, q: String, limit: Int = Int.MAX_VALUE, matchCase: Boolean = false, wholeWords: Boolean = false): List<Pair<Int, Int>> {
    if (q.isEmpty()) return emptyList()
    val entries = s.cells.entries.toList()
    val keys = documents.core.findCellsPlan(
        entries.map { it.key }, entries.map { it.value },
        entries.map { s.shown((it.key shr 20).toInt(), (it.key and 0xFFFFF).toInt()) },
        q, matchCase, wholeWords, limit.toLong(),
    )
    return keys.map { (it shr 20).toInt() to (it and 0xFFFFF).toInt() }
}

/** The match that an arrow of the Find bar goes to from cell ([r], [c]): the next ([step] 1), the one before (-1), or the cell itself if it is one (0). */
fun stepCell(hits: List<Pair<Int, Int>>, r: Int, c: Int, step: Int): Pair<Int, Int>? =
    hits.getOrNull(documents.core.nextCell(hits.map { cellKey(it.first, it.second) }, r, c, step))

/** Replaces [q] (literally) with [with] in the text of every cell, or of the cell [only]; returns how many cells changed. */
fun replaceCells(s: Sheet, q: String, with: String, matchCase: Boolean = false, wholeWords: Boolean = false, only: Pair<Int, Int>? = null): Int {
    if (q.isEmpty()) return 0
    val entries = s.cells.entries.filter { only == null || it.key == cellKey(only.first, only.second) }
    val replaced = documents.core.replaceCellsPlan(entries.map { it.value }, q, with, matchCase, wholeWords)
    var n = 0
    entries.forEachIndexed { i, e ->
        if (replaced[i] != e.value) { s.set((e.key shr 20).toInt(), (e.key and 0xFFFFF).toInt(), replaced[i]); n++ }
    }
    return n
}

/** Rewrites [targets] rows of [s] (columns [c1]..[c2]) from [sources] rows, in order: values, formats and notes move
 *  whole, and a moved formula's relative references move with its row, as in the Rust sort. */
private fun rewriteRows(s: Sheet, targets: List<Int>, sources: List<Int>, c1: Int, c2: Int) {
    data class Row(val r: Int, val raw: List<String>, val fmt: List<CellFmt?>, val note: List<String?>)
    val rows = sources.map { r -> Row(r, (c1..c2).map { s.raw(r, it) }, (c1..c2).map { s.fmts[cellKey(r, it)] }, (c1..c2).map { s.comments[cellKey(r, it)] }) }
    targets.forEachIndexed { i, t ->
        val row = rows[i]; val d = t - row.r
        val formulas = row.raw.filter { it.startsWith("=") }
        val moved = if (d != 0 && formulas.isNotEmpty()) FormulaRefs.offsetAll(formulas, d, 0).iterator() else null
        for (j in 0..(c2 - c1)) {
            val k = cellKey(t, c1 + j); val v = row.raw[j]
            val nv = if (v.startsWith("=") && moved != null) moved.next() else v
            if (nv.isEmpty()) s.cells.remove(k) else s.cells[k] = nv
            val f = row.fmt[j]; if (f == null) s.fmts.remove(k) else s.fmts[k] = f
            val n = row.note[j]; if (n == null) s.comments.remove(k) else s.comments[k] = n
        }
    }
    val before = s.layout()
    s.base?.let { s.base = it.baseAfterRows(sources.map { r -> r.toLong() }, targets.map { r -> r.toLong() }, c1.toUInt(), c2.toUInt()) }
    s.book?.let { b -> b.step = StructureStep(b.step, listOf(Triple(s, before, s.layout())), emptyList(), emptyList()) }
    s.reloaded()
}

/**
 * Removes duplicate rows in r1..r2 × c1..c2 (compared by shown values; the first row stays and is not compared when
 * [header]), shifting the rows below up inside the range and clearing the tail. Returns how many rows went, or -1 when
 * a merged range overlaps (rows cannot move through it).
 */
fun removeDuplicates(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int, header: Boolean): Int {
    // Which rows stay is decided in the Rust core; rewriting the rows stays here.
    val shownRows = if (r2 > r1) (r1..r2).map { r -> (c1..c2).map { c -> s.shown(r, c) } } else emptyList()
    val plan = documents.core.removeDuplicatesPlan(
        shownRows, s.merges.flatMap { listOf(it.r1, it.c1, it.r2, it.c2) }, r1, c1, r2, c2, header)
    if (plan.removed <= 0) return plan.removed
    val start = r1 + if (header) 1 else 0
    rewriteRows(s, (start..r2).toList(), plan.keep + List(plan.removed) { -1 }, c1, c2)
    return plan.removed
}

/**
 * Sorts the data rows by several columns at once ([keys]: column to ascending), the first row staying when [header].
 * Same comparison as the single-column Rust sort (numbers before text, text case-insensitively, blanks last in both
 * directions) and rows move whole. False when there is nothing to sort or a merged range overlaps the data.
 */
fun sortRowsBy(s: Sheet, keys: List<Pair<Int, Boolean>>, header: Boolean): Boolean {
    val start = if (header) 1 else 0; val end = s.rows - 1
    if (keys.isEmpty() || end - start < 1) return false
    // The row order is decided in the Rust core from the evaluated values; rewriting stays here.
    val values = (start..end).map { r ->
        keys.map { (c, _) ->
            val v = s.value(r, c)
            documents.core.SortValueRec(v as? Double, v is String && v.isEmpty(), fmt(v))
        }
    }
    val order = documents.core.sortRowsOrder(
        values, keys.map { it.second },
        s.merges.flatMap { listOf(it.r1, it.c1, it.r2, it.c2) }, start, end)
    if (order.isEmpty()) return false
    if (order == (start..end).toList()) return true
    val lastCol = maxOf(s.cols, (s.fmts.keys.maxOfOrNull { (it and 0xFFFFF).toInt() } ?: -1) + 1,
        (s.comments.keys.maxOfOrNull { (it and 0xFFFFF).toInt() } ?: -1) + 1) - 1
    rewriteRows(s, (start..end).toList(), order, 0, maxOf(lastCol, keys.maxOf { it.first }))
    return true
}

/** Splits [text] on [delim], honouring double-quoted parts (a doubled quote inside one is a quote). */
fun splitDelimited(text: String, delim: Char): List<String> =
    documents.core.splitDelimited(text, delim.toString())

/**
 * Text to columns: splits each cell of column [c] in rows [r1]..[r2] on [delim] into the columns to its right
 * (overwriting them; formula cells and merged rows are left alone). Returns the widest split, in columns.
 */
fun textToColumns(s: Sheet, r1: Int, c: Int, r2: Int, delim: Char): Int {
    val plan = documents.core.textToColumnsPlan(
        (r1..r2).map { s.raw(it, c) },
        (r1..r2).map { s.mergeCovering(it, c) != null },
        delim.toString(),
    )
    plan.writes.forEach { s.set(r1 + it.r, c + it.c, it.value) }
    return plan.widest
}

/** The series [seeds] start, extended to [n] entries: a numeric step from two numbers, a trailing number counting up,
 *  a month / weekday cycle, else the first seed repeated. Formulas are the caller's to offset, so they repeat as-is here. */
fun fillSeries(seeds: List<String>, n: Int): List<String> = documents.core.sheetFillSeries(seeds, n)

/** Fills r1..r2 × c1..c2 downwards from its first row(s) (see [fillSeries]); a formula seed is copied with its
 *  references moved, as fill-down does. Returns how many cells were written. */
fun fillDown(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int): Int = fill(s, r1, c1, r2, c2, down = true)
/** Fills r1..r2 × c1..c2 rightwards from its first column(s); see [fillDown]. */
fun fillRight(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int): Int = fill(s, r1, c1, r2, c2, down = false)

private fun fill(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int, down: Boolean): Int {
    // Which cells get what is decided in the Rust core; writing them stays here.
    val grid = (r1..r2).map { r -> (c1..c2).map { c -> s.raw(r, c) } }
    val writes = documents.core.fillPlan(grid, down)
    writes.forEach { s.set(r1 + it.r, c1 + it.c, it.value) }
    return writes.size
}

/** A cell value as shown with the General format (the number formatting is numfmt.rs in the Rust core). */
fun fmt(v: Any): String = when (v) {
    is Double -> documents.core.fmtGeneral(v)
    is Boolean -> if (v) "TRUE" else "FALSE"
    else -> v.toString()
}

/** Formula reference moves, done by the Rust core (rust/core/src/refs.rs). */
object FormulaRefs {
    /** Moves the relative row parts of every reference by [d] rows (a formula moved with its row); $-anchored rows stay. */
    fun offsetRows(formula: String, d: Int): String = offset(formula, d, 0)

    /**
     * Moves the relative parts of every reference by [dr] rows and [dc] columns, as when a formula is copied and pasted elsewhere
     * (each end of a range on its own); $-anchored parts stay, and a reference moved before row 1 or column A becomes #REF!.
     */
    fun offset(formula: String, dr: Int, dc: Int): String = documents.core.formulasOffset(listOf(formula), dr.toLong(), dc.toLong())[0]

    /** [formulas] (any texts) with their references moved by [dr] rows and [dc] columns, in one call. */
    fun offsetAll(formulas: List<String>, dr: Int, dc: Int): List<String> = documents.core.formulasOffset(formulas, dr.toLong(), dc.toLong())
}

/**
 * Copy and paste of cell blocks. Other apps get and give tab-separated text (what Excel, LibreOffice and Google Sheets put on the
 * clipboard); a block copied here also keeps its formulas, which move with the paste like in other spreadsheets.
 * The text form and the paste plans are made in the Rust core; writing the cells stays here.
 */
object SheetClip {
    /** A copied block: raw cell contents (formulas included), where it came from, and the text given to other apps. */
    class Block(val raw: List<List<String>>, val r0: Int, val c0: Int, val text: String, val fmts: List<List<CellFmt>> = emptyList())

    fun copy(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int): Block {
        val raw = (r1..r2).map { r -> (c1..c2).map { c -> s.raw(r, c) } }
        val text = documents.core.clipText((r1..r2).map { r -> (c1..c2).map { c -> s.shown(r, c) } })
        val fmts = (r1..r2).map { r -> (c1..c2).map { c -> s.fmtOf(r, c) } }
        return Block(raw, r1, c1, text, fmts)
    }

    /** Tab-separated text as rows of cells; quoted cells may hold tabs, line breaks and doubled quotes. A final line break is ignored. */
    fun parse(text: String): List<List<String>> = documents.core.clipParse(text)

    private fun paste(s: Sheet, r: Int, c: Int, text: String, own: Block?, mode: Int): Pair<Int, Int> {
        val plan = documents.core.clipPastePlan(
            text, own?.text, own?.raw ?: emptyList(), own?.r0 ?: 0, own?.c0 ?: 0, r, c, mode)
        // Text of another program is read as if it was typed: dates, percents and money become numbers.
        val typed = own?.text != text
        plan.writes.forEach { if (typed) s.enter(it.r, it.c, it.value) else s.set(it.r, it.c, it.value) }
        return plan.rows to plan.cols
    }

    /**
     * Pastes at ([r], [c]). When [text] is what [own] put on the clipboard, the raw cells are pasted and their formulas moved by the
     * distance from where they were copied; otherwise the text is pasted as values. Returns the pasted size (rows, columns).
     */
    fun paste(s: Sheet, r: Int, c: Int, text: String, own: Block?): Pair<Int, Int> =
        paste(s, r, c, text, own, mode = 0)

    /** Paste special, values only: a block copied here pastes what its cells showed, not their formulas. */
    fun pasteValues(s: Sheet, r: Int, c: Int, text: String, own: Block?): Pair<Int, Int> =
        paste(s, r, c, text, own, mode = 1)

    /** Paste special, transposed: rows become columns. A formula copied here moves by the distance from its own cell
     *  to the cell it lands in, as a transposed paste does. Returns the pasted size (rows, columns). */
    fun pasteTransposed(s: Sheet, r: Int, c: Int, text: String, own: Block?): Pair<Int, Int> =
        paste(s, r, c, text, own, mode = 2)

    /** Paste special, formats only: the copied block's looks land on the cells at ([r], [c]); values stay. False when
     *  the clipboard does not hold a block copied here. */
    fun pasteFormats(s: Sheet, r: Int, c: Int, text: String, own: Block?): Boolean {
        if (own == null || own.text != text || own.fmts.isEmpty()) return false
        own.fmts.forEachIndexed { i, row -> row.forEachIndexed { j, f -> s.setFmt(r + i, c + j, f) } }
        return true
    }

    fun clear(s: Sheet, r1: Int, c1: Int, r2: Int, c2: Int) { for (r in r1..r2) for (c in c1..c2) s.set(r, c, "") }
}
