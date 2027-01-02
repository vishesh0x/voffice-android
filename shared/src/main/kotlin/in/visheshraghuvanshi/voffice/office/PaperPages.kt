package `in`.visheshraghuvanshi.voffice.office

import documents.core.DocHeads
import documents.core.DocSection
import documents.core.DocColumn
import documents.core.DocPageBorders
import documents.core.DocSheet

// The pages of a document: the size and the columns of each section, and the headers and footers as the file has them.

/** The page of a section. Lengths are in points. */
class PaperPage(val page: PageSetup, val headAt: Float, val footAt: Float, val headGap: Float, val footGap: Float,
            /** The section begins where the one before it ends. Otherwise it begins on a new page (2: an even one, 3: an odd one). */
            val starts: Int,
            /** The width of each column of text and the gap after it, as the file has them (null: all have one width, see [PageSetup.cols]). */
            val columns: List<DocColumn>? = null,
            /** A line stands between the columns. */
            val columnLine: Boolean = false,
            /** The lines around the pages. */
            val borders: DocPageBorders? = null,
            /** The number of its first page (null: it counts on). */
            val first: Int? = null,
            /** Where the text stands on a page that it does not fill: 0 at the top, 1 in the middle, 2 from the top to the bottom, 3 at the bottom. */
            val stands: Int = 0)

private fun DocSheet.paper(own: PageSetup?) = PaperPage((own ?: page.let { PageSetup(it.w, it.h, it.left, it.right, it.top, it.bottom, it.cols, it.colGap, it.lineNumbers, it.color) }).sane(),
    headAt.coerceIn(0f, 2000f), footAt.coerceIn(0f, 2000f), headGap.coerceIn(0f, 500f), footGap.coerceIn(0f, 500f), starts.toInt(),
    columns.takeIf { own == null || own.cols == page.cols && own.colGap == page.colGap && own.wPt == page.w && own.left == page.left && own.right == page.right }, columnLine && (own == null || own.cols == page.cols),
    borders?.takeIf { own == null || own.wPt == page.w && own.hPt == page.h }, first, stands.toInt())

/** The page of each section, in order. The last one is the page of the document, which the app can change. */
fun DocModel.paperPages(): List<PaperPage> {
    val last = kept?.lastSheet()?.paper(looks.page) ?: PaperPage(looks.page.sane(), 36f, 36f, 0f, 0f, 1)
    val breaks = paras.filterIndexed { i, p -> p.sectionBreak && i < paras.lastIndex }
    if (breaks.isEmpty()) return listOf(last)
    // A section that the file does not know has the page of the document, and a page break of its own where it needs one.
    val own = PaperPage(last.page, last.headAt, last.footAt, last.headGap, last.footGap, 1, last.columns, last.columnLine, last.borders, stands = last.stands)
    val all = breaks.map { p -> if (p.kept > 0) kept?.sectionSheet(p.kept.toUInt())?.paper(null) ?: own else own }
    return all + if (breaks.any { it.kept > 0 }) last else own
}

/** The headers and footers as they are now. */
fun DocModel.heads() = DocHeads(header, footer, firstPage, firstHeader, firstFooter, evenOdd, evenHeader, evenFooter, sections.map { DocSection(it.header, it.footer) })

/** A header or a footer of the file, as the one cell of a table without lines that is as wide as the text. */
class HeadBody internal constructor(val para: Para) {
    private val cells = ArrayList<Triple<TableData, Int, List<Para>>>()
    private val told = ArrayList<Pair<Para, List<Run>>>()
    init { collect(para.table!!) }
    private fun collect(t: TableData) {
        for ((k, ps) in t.rich) {
            var any = false
            for (p in ps) { if (p.runs.any { it.text.contains('{') && (it.text.contains(Notes.PAGE) || it.text.contains(Notes.PAGES)) }) { told += p to p.runs; any = true } }
            if (any) cells += Triple(t, k, ps)
            ps.firstOrNull()?.cellTables?.forEach { it.para.table?.let(::collect) }
        }
    }
    /** Whether it shows the number of the page, or how many there are. */
    val counts: Boolean get() = told.isNotEmpty()
    /** Puts the number of a page in. */
    fun tell(number: String, pages: String) {
        for ((p, runs) in told) p.runs = runs.map { r -> if (r.text.contains('{')) r.copy(text = r.text.replace(Notes.PAGES, pages).replace(Notes.PAGE, number)) else r }
        // The text of a cell is that of its paragraphs, or they do not count.
        for ((t, k, ps) in cells) t.cells.getOrNull(k ushr 16)?.let { row -> if ((k and 0xFFFF) < row.size) row[k and 0xFFFF] = TableData.richText(ps) }
    }
}

/** Header or footer [body] of the file ([DocModel.kept]) on the page of section [section], for a text that is [width] wide. */
fun DocModel.headBody(body: UInt, section: Int, width: Float): HeadBody? = kept?.let { headBody(it, body, section, width) }

/** The same of any document that the core holds, as the text in the shapes of a drawing ([DocScene.words]). */
fun headBody(k: documents.core.DocKept, body: UInt, section: Int, width: Float): HeadBody? {
    val b = k.headBody(body, section.toUInt()) ?: return null
    val t = with(RustDoc) { table(b.table) }.also { it.borders = false; it.cellPad = 0f }
    val zero = listOf(0f, 0f, 0f, 0f)
    val place = documents.core.DocTablePlace(1u, 1u, 0f, 0, width, zero, 0f, 0f, 0f, false, emptyList(), emptyList(), listOf(b.cell))
    val p = Para().also { it.table = t; it.placedTable = PlacedTable(k, 0, place) }
    hold(t, place, k, emptyList()) { path -> k.headTables(body, path) }
    return HeadBody(p)
}
