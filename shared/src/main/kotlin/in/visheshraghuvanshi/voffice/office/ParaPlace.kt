package `in`.visheshraghuvanshi.voffice.office

import documents.core.DocAsk
import documents.core.DocKept
import documents.core.DocParaPlace
import documents.core.docDrop
import documents.core.docTabEnd

// Where the text of a paragraph stands as its file says it: indents, tab stops, line heights, lines and colours around it, and the
// numbers of the lists of the file. The Rust core works it out; the editor and the print draw it. Lengths are in points.

/** What the core said last of a paragraph, as long as the paragraph is as it was then. */
internal class Placed(val kept: DocKept, val ask: DocAsk, val place: DocParaPlace?)

/** The place and the number of a paragraph in a cell of a table of the file. */
internal class InCell(val kept: DocKept, val place: DocParaPlace, val label: String)

/** The place of this paragraph as the file ([DocModel.kept]) has it. Null: a new paragraph or a block, which the rules of the app place. */
fun Para.place(kept: DocKept?): DocParaPlace? {
    if (kept != null) inCell?.let { if (it.kept === kept && !isBlock) return it.place }
    if (kept == null || this.kept <= 0 || isBlock) return null
    val ask = DocAsk(this.kept.toUInt(), style.ordinal.toUByte(), styleId, level, indent, firstLine, line)
    placed?.let { if (it.kept === kept && it.ask == ask) return it.place }
    return kept.place(ask).also { placed = Placed(kept, ask, it) }
}

/** The number or the bullet of a paragraph in a cell of the file; null: none that the file gives. */
fun Para.labelInCell(kept: DocKept?): String? = inCell?.takeIf { kept != null && it.kept === kept }?.label

/** Where the lines of the paragraph can start, from the edge of the column. */
val DocParaPlace.start: Float get() = minOf(left, left + first)

/** The numbers and bullets of [ps] ("" for a paragraph without one), as the file counts them. */
fun DocLists.labels(ps: List<Para>, looks: DocLooks, kept: DocKept?): List<String> =
    if (kept != null) kept.labels(ps.map { it.style.ordinal }, ps.map { it.level }, ps.map { it.isBlock }, ps.map { it.start }, ps.map { it.kept })
    else numbers(ps).let { n -> ps.mapIndexed { i, p -> if (isList(p)) label(p, n[i], looks) else "" } }

/** The distance of the tab stops that no paragraph sets. */
fun DocModel.tabEvery(): Float = rules?.tab ?: 36f

/**
 * The space over paragraph [i] ([top]) or under it. The space between two paragraphs is the larger of the one under the first and the
 * one over the second, as in Word; some files ask for both together. "Contextual spacing" styles (list items) have none between
 * neighbours of the same style.
 */
fun DocModel.space(i: Int, top: Boolean): Float = space(paras, looks, rules, i, top)

/** The same for a paragraph of [paras], as those in a cell. */
fun space(paras: List<Para>, looks: DocLooks, rules: documents.core.DocSpacing?, i: Int, top: Boolean): Float {
    fun own(k: Int, over: Boolean): Float {
        val p = paras[k]; val look = looks.of(p); val o = paras.getOrNull(if (over) k - 1 else k + 1)
        if ((p.tight ?: look.contextual) && o != null && !o.isBlock && (o.styleId ?: o.style.name) == (p.styleId ?: p.style.name)) return 0f
        return (if (over) p.before ?: look.before else p.after ?: look.after).let { if (it.isFinite()) it.coerceAtLeast(0f) else 0f }
    }
    val space = own(i, top)
    if (!top || i == 0) return space
    if (paras[i].pageBreak) return if (rules?.skipTop == true) 0f else space
    return if (rules?.add == true || paras[i - 1].isBlock) space else (space - own(i - 1, false)).coerceAtLeast(0f)
}

/** Whether the lines and the colour around two paragraphs are one box. */
fun DocParaPlace.joins(o: DocParaPlace?): Boolean = o != null && framed && rules == o.rules && shade == o.shade && start == o.start && right == o.right
val DocParaPlace.framed: Boolean get() = shade != 0 || rules.any { it.width > 0f }

/** A tab of a text: its letter, how wide it is, and what fills it (null: nothing). */
class TabGap(val at: Int, val width: Float, val lead: Char?)

/** A paragraph that only the app places: its text starts at [left]. */
fun plainPlace(left: Float = 0f) = DocParaPlace(left, 0f, 0f, emptyList(), 0u, 0f, emptyList(), 0, null, null, docDrop(), 0f)

/**
 * The tabs of [text], whose first line starts at [from], in a column of [width]. [every] is the distance of the stops that no
 * paragraph sets; [measure] gives the width of a part of the text without tabs, which can be wrong by about [room] for a line.
 */
fun tabGaps(text: CharSequence, place: DocParaPlace, from: Float, every: Float, width: Float, room: Float = 1f, measure: (Int, Int) -> Float): List<TabGap> {
    val out = ArrayList<TabGap>(); var x = from; var i = 0
    val edge = (width - place.right).coerceAtLeast(place.left + 1f)
    fun end(k: Int): Int { var e = k; while (e < text.length && text[e] != '\t' && text[e] != '\n') e++; return e }
    while (i < text.length && out.size < 500) {
        when (text[i]) {
            '\n' -> { x = place.left; i++ }
            '\t' -> {
                val e = end(i + 1); val rest = if (e > i + 1) measure(i + 1, e) else 0f
                val sign = (i + 1 until e).firstOrNull { text[it] == '.' || text[it] == ',' }
                val stop = docTabEnd(place, x, every, width, rest, if (sign == null) rest else if (sign == i + 1) 0f else measure(i + 1, sign))
                // Text that ends at the edge gets a little room, so that it does not go to the next line.
                val to = if (stop.to + rest > edge - room && stop.to + rest <= edge + room) stop.to - room else stop.to
                out += TabGap(i, (to - x).coerceAtLeast(0.5f), stop.lead.firstOrNull())
                x = maxOf(to, x + 0.5f); i++
            }
            else -> {
                val e = end(i); x += measure(i, e); i = e
                // The text went on to a next line.
                if (x > edge) x = place.left + (x - place.left) % (edge - place.left)
            }
        }
    }
    return out
}

/** The first [n] letters of these runs, and the rest. */
fun List<Run>.partAt(n: Int): Pair<List<Run>, List<Run>> {
    val a = ArrayList<Run>(); val b = ArrayList<Run>(); var left = n
    for (r in this) {
        val k = left.coerceIn(0, r.text.length); left -= k
        if (k > 0) a += if (k == r.text.length) r else r.copy(text = r.text.substring(0, k))
        if (k < r.text.length || k == 0) b += if (k == 0) r else r.copy(text = r.text.substring(k))
    }
    return a to b
}
