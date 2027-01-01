package `in`.visheshraghuvanshi.voffice.office

import documents.core.DocKept
import documents.core.DocTablePlace

// Where a table, its columns and its cells stand, as the file says it. The Rust core works it out; the editor and the print draw it.

/** What the core said of a table of the file. */
internal class PlacedTable(val kept: DocKept, val no: Int, val place: DocTablePlace?)

/** A table in a cell: it shows in place of [count] paragraphs of the cell, which have its text, from the one at [at] on. */
internal class CellTable(val kept: DocKept, val at: Int, val count: Int, val para: Para)

/** What shows in a cell with the paragraphs [ps]: these, and the tables in it. The cell has to have them as the file does. */
fun shownInCell(ps: List<Para>, kept: DocKept?): List<Para> {
    val tables = ps.firstOrNull()?.cellTables?.filter { it.kept === kept && it.at + it.count <= ps.size }.orEmpty()
    // The empty paragraph of a picture that stands before it.
    fun unseen(p: Para) = p.standIn && p.text.isEmpty() && !p.isBlock && p.drawings.isEmpty()
    if (tables.isEmpty()) return if (ps.any(::unseen)) ps.filterNot(::unseen).ifEmpty { ps } else ps
    val out = ArrayList<Para>(); var i = 0
    for (t in tables) { while (i < t.at) out += ps[i++]; out += t.para; i = maxOf(i, t.at + t.count) }
    while (i < ps.size) out += ps[i++]
    return out.filterNot(::unseen)
}

/** The numbers of the paragraphs of a cell: those of the file, or the ones that the app counts. */
fun labelsInCell(ps: List<Para>, looks: DocLooks, kept: DocKept?): List<String> = DocLists.labels(ps, looks, null).let { own -> ps.mapIndexed { i, p -> p.labelInCell(kept) ?: own[i] } }

/** Gives the paragraphs in the cells of [t] their places, their drawings and the tables between them, which [tables] has by their paths. */
internal fun hold(t: TableData, place: DocTablePlace?, kept: DocKept, path: List<UInt>, tables: (List<UInt>) -> List<documents.core.DocInnerTable>) {
    if (t.shifted) return
    if (place != null && place.rows.toInt() == t.rowCount && place.cols.toInt() == t.colCount) for (c in place.cells) {
        val ps = t.rich[TableData.richKey(c.row.toInt(), c.col.toInt())] ?: continue
        if (ps.size == c.paras.size) ps.forEachIndexed { i, p -> p.inCell = InCell(kept, c.paras[i], c.labels.getOrElse(i) { "" }) }
        for (a in c.art) ps.getOrNull(a.para.toInt())?.let { with(RustDoc) { it.holds(a.drawings, a.piece) } }
    }
    if (path.size >= 9) return   // deeper ones show as their text
    val inner = tables(path)
    for ((key, list) in inner.groupBy { TableData.richKey(it.row.toInt(), it.col.toInt()) }) {
        val first = t.rich[key]?.firstOrNull() ?: continue
        first.cellTables = list.map { i ->
            val p = Para().also { it.table = with(RustDoc) { table(i.table) }; it.placedTable = PlacedTable(kept, 0, i.place) }
            hold(p.table!!, i.place, kept, i.path, tables)
            CellTable(kept, i.at.toInt(), i.count.toInt(), p)
        }
    }
}

/** The place of this table as the file ([DocModel.kept]) has it. Null: a table made in the app, which has the width of the text. */
fun Para.tablePlace(kept: DocKept?): DocTablePlace? {
    val t = table ?: return null
    placedTable?.let { if (it.kept === kept && it.no == this.kept) return it.place }
    if (kept == null || this.kept <= 0) return null
    val place = kept.tablePlace(this.kept.toUInt())
    placedTable = PlacedTable(kept, this.kept, place)
    // The paragraphs of a cell go with it to another row or column, so each has its place and its number itself.
    hold(t, place, kept, emptyList()) { kept.innerTables(this.kept.toUInt(), it) }
    return place
}

/** The columns, the room and the lines of the table of [p], for a text that is [textWidth] wide. Lengths are in points. */
class TableGrid(p: Para, kept: DocKept?, textWidth: Float) {
    val table: TableData = p.table!!
    val place: DocTablePlace? = p.tablePlace(kept)
    val rows = table.rowCount
    val cols = table.colCount.coerceAtLeast(1)
    private val rtl = place?.rtl == true
    val width: Float = place?.width?.takeIf { it > 0f } ?: textWidth
    /** From the start of the text to the left edge of the table. */
    val x: Float = when {
        place == null -> 0f
        place.align == 1 -> (textWidth - width) / 2
        place.align == 2 -> if (rtl) 0f else textWidth - width
        rtl -> textWidth - place.x - width
        else -> place.x
    }
    private val xs = FloatArray(cols + 1).also { x -> val fr = table.fractions(); for (c in 0 until cols) x[c + 1] = x[c] + width * fr.getOrElse(c) { 1f / cols } }
    private val spans = HashMap<Int, Pair<Int, Int>>()
    private val covered = HashSet<Int>()
    // What the file says of single rows and cells holds while the table has the rows and columns of the file.
    private val same = place?.takeIf { !table.shifted && it.rows.toInt() == rows && it.cols.toInt() == table.colCount }
    private val own = same?.cells?.associateBy { TableData.richKey(it.row.toInt(), it.col.toInt()) }.orEmpty()
    private val heights = same?.heights?.associateBy { it.row.toInt() }.orEmpty()
    private val whole = same?.whole?.map { it.toInt() }?.toSet().orEmpty()

    init {
        for ((k, s) in table.spans) {
            val r = k ushr 16; val c = k and 0xFFFF
            if (r >= rows || c >= cols) continue
            val rs = s.first.coerceIn(1, rows - r); val cs = s.second.coerceIn(1, cols - c)
            spans[k] = rs to cs
            for (a in r until r + rs) for (b in c until c + cs) if (a != r || b != c) covered += TableData.richKey(a, b)
        }
    }

    /** Whether the cell at ([r], [c]) is a part of a merged cell that starts at another place. */
    fun isCovered(r: Int, c: Int) = TableData.richKey(r, c) in covered
    /** How many rows and columns the cell covers. */
    fun span(r: Int, c: Int): Pair<Int, Int> = spans[TableData.richKey(r, c)] ?: (1 to 1)
    /** The left edge of [n] columns from [c], from the left edge of the table. */
    fun left(c: Int, n: Int = 1): Float = if (rtl) width - xs[c + n] else xs[c]
    fun wide(c: Int, n: Int = 1): Float = xs[c + n] - xs[c]
    /** The height of a row: points, and whether more text does not make it higher. */
    fun height(r: Int): Pair<Float, Boolean>? = heights[r]?.let { it.height.coerceIn(0f, 1584f) to it.exact }
    /** Whether the row can go on on a next page. */
    fun splits(r: Int): Boolean = r !in whole && heights[r]?.exact != true

    /** The room around the text of a cell: top, left, bottom, right, with the lines that stand in it. */
    fun room(r: Int, c: Int): FloatArray {
        val pad = table.cellPad.let { if (it.isFinite()) it.coerceIn(0f, 36f) else 0f }
        if (place == null) return floatArrayOf(pad / 2, pad, pad / 2, pad)
        val mine = if (place.cellPad != table.cellPad) listOf(pad / 2, pad, pad / 2, pad) else own[TableData.richKey(r, c)]?.pads?.takeIf { it.size == 4 } ?: place.pads
        val out = FloatArray(4) { mine.getOrElse(it) { 0f }.coerceIn(0f, 200f) }
        val (rs, _) = span(r, c)
        out[0] += side(r, c, 0)?.width ?: 0f
        out[1] += (side(r, c, 1)?.width ?: 0f) / 2
        if (r + rs == rows) out[2] += side(r, c, 2)?.width ?: 0f
        return out
    }

    /** The line that a cell itself has at a side (0 top, 1 left, 2 bottom, 3 right). */
    private fun ownSide(r: Int, c: Int, k: Int): TableEdge? =
        if (table.restyled || r < 0 || c < 0) null else own[TableData.richKey(r, c)]?.edges?.getOrNull(k)?.takeIf { it.width >= 0f }?.let { TableEdge(it.width.coerceAtMost(12f), it.color) }
    /** The cell that covers ([r], [c]). */
    private fun cellOf(r: Int, c: Int): Pair<Int, Int> {
        if (r < 0 || c < 0 || !isCovered(r, c)) return r to c
        return spans.entries.firstOrNull { (k, s) -> r in (k ushr 16) until (k ushr 16) + s.first && c in (k and 0xFFFF) until (k and 0xFFFF) + s.second }?.key?.let { (it ushr 16) to (it and 0xFFFF) } ?: (r to c)
    }

    /** Whether the lines of the table are those of its file, cell by cell ([side]); otherwise all cells have one box in the style of the table. */
    val fileLines: Boolean = place != null && (table.lines.size == 6 || !table.borders && !table.restyled)
    /**
     * The line at a side of the cell that starts at ([r], [c]) (0 top, 1 left, 2 bottom, 3 right), at its column [at]. Where two cells
     * meet, the wider of their lines shows, and the line of a cell wins over the one of the table. Null: none, or the next cell draws it.
     */
    fun side(r: Int, c: Int, k: Int, at: Int = c): TableEdge? {
        val (rs, cs) = span(r, c)
        if (k == 2 && r + rs < rows || k == 3 && c + cs < cols) return null
        val a = ownSide(r, c, k)
        val b = when (k) { 0 -> cellOf(r - 1, at).let { ownSide(it.first, it.second, 2) }; 1 -> cellOf(r, c - 1).let { ownSide(it.first, it.second, 3) }; else -> null }
        val of = if (!table.borders || table.lines.size != 6) null else table.lines[when (k) { 0 -> if (r == 0) 0 else 4; 1 -> if (c == 0) 1 else 5; else -> k }]
        return (if (a != null && b != null) (if (b.width > a.width) b else a) else a ?: b ?: of)?.takeIf { it.width > 0f }
    }
    /** Whether the first column is at the right: the left side of a cell is then at its right. */
    val mirrored: Boolean get() = rtl
}
