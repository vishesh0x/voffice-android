package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.WholeObjects
import `in`.visheshraghuvanshi.voffice.office.placesOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Above the text of the first sheet, and under the text of the last one: the header, the notes and the footer. */
internal enum class SheetPart { HEADER, NOTES, ENDNOTES, FOOTER }

/**
 * The sheets of paper that the editor draws the document on. Each has the height of the document's page (A4 for a new file), also
 * where the text ends before that: the paper ended under the last line, so a short letter was about as high as wide. A long
 * document starts a new sheet where print starts a new page, not only at the page breaks that a person put in.
 *
 * The editor keeps each paragraph in one piece. So a paragraph that goes over the end of a page in print makes its sheet
 * a few lines longer here.
 */
internal class DocSheets(private val m: DocModel) {
    /** False for a document without pages (a text file, the web layout): it is one long sheet. */
    var paged by mutableStateOf(true)

    /** Where print puts each paragraph; empty until it is laid out, and for a document without pages. */
    private var places by mutableStateOf<Map<Para, Place>>(emptyMap())
    private class Place(val page: Int, val height: Float)

    /** The height in points of what was on screen: paragraphs with their spacing, and [SheetPart]s. */
    private val heights = mutableStateMapOf<Any, Float>()

    fun measured(what: Any, pt: Float) { if (heights[what].let { it == null || kotlin.math.abs(it - pt) > 0.05f }) heights[what] = pt }
    fun height(what: Any): Float = heights[what] ?: 0f

    /** [first]: the first paragraph that shows. [starts]: for each paragraph, the paragraph that starts the sheet before, or -1 where no new sheet starts. */
    class Plan(val first: Int, val last: Int, val starts: IntArray, val lastSheet: Int) {
        // The same plan after a key is typed is no change: without this the whole list was made again for each key (100,000 lines).
        override fun equals(other: Any?) = other is Plan && first == other.first && last == other.last && lastSheet == other.lastSheet && starts.contentEquals(other.starts)
        override fun hashCode() = ((first * 31 + last) * 31 + lastSheet) * 31 + starts.contentHashCode()
    }

    val plan: Plan by derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) {
        val at = places; val paras = m.paras
        // A text file can have 100,000 paragraphs, and this runs again while a person types: only its two ends count.
        if (!paged) { val f = paras.indexOfFirst { !it.vanishes }; return@derivedStateOf Plan(f, paras.indexOfLast { !it.vanishes }, IntArray(0), f) }
        val starts = IntArray(paras.size) { -1 }
        var first = -1; var prev = -1; var sheet = 0
        for (i in paras.indices) {
            val p = paras[i]
            if (p.vanishes) continue
            if (first < 0) { first = i; sheet = i }
            else {
                val a = at[paras[prev]]; val b = at[p]
                if (p.newPage || (a != null && b != null && b.page > a.page)) { starts[i] = sheet; sheet = i }
            }
            prev = i
        }
        Plan(first, prev, starts, sheet)
    }

    /** The objects on each sheet (by its first paragraph), the sheet of each paragraph and how far down it each one starts. */
    class Arts(private val on: Map<Int, List<SheetArt>>, private val sheet: IntArray, private val tops: FloatArray) {
        /** What lies on the sheet of paragraph [i], for a box [down] points under the top of that paragraph. */
        fun at(i: Int, down: Float = 0f): SheetInk? = sheet.getOrNull(i)?.let { on[it] }?.let { SheetInk(it, tops[i] + down) }
        /** The same for a box that starts [y] points under the top of the sheet of paragraph [i]. */
        fun from(i: Int, y: Float): SheetInk? = sheet.getOrNull(i)?.let { on[it] }?.let { SheetInk(it, y) }
    }

    /** The object of the file whose pieces show as paragraphs, because a person edits them; -1 for none. */
    var open by mutableIntStateOf(-1)
    val wholes: WholeObjects by derivedStateOf { WholeObjects(m.paras) }
    /** Whether an object of the file shows in place of [p]. */
    fun hides(p: Para) = p.piece != null && p.piece?.of != open && wholes.hides(p)
    /** What is drawn at [p]. */
    fun drawings(p: Para) = if (p.piece == null || hides(p)) wholes.drawings(p) else p.drawings

    /** Null for a document that has no object on a sheet, and where no sheets show. */
    val arts: Arts? by derivedStateOf {
        val paras = m.paras
        if (!paged || paras.none { p -> drawings(p).any { it.place != null } }) return@derivedStateOf null
        val plan = plan; val page = m.looks.page.sane()
        val sheet = IntArray(paras.size); val tops = FloatArray(paras.size)
        val on = HashMap<Int, MutableList<SheetArt>>()
        var s = plan.first
        var y = heights[SheetPart.HEADER].let { if (it == null || it <= 0f) page.top else maxOf(page.top, it + 6f) }
        for ((i, p) in paras.withIndex()) {
            if (plan.starts.getOrElse(i) { -1 } >= 0) { s = i; y = page.top }
            sheet[i] = s; tops[i] = y
            for (d in drawings(p)) d.place?.let { on.getOrPut(s) { ArrayList() } += SheetArt(d, it.x, if (it.ofSheet) it.y else y + it.y, p.takeIf { p.piece != null }) }
            if (!p.vanishes) y += heightOf(p)
        }
        Arts(on, sheet, tops)
    }

    private fun heightOf(p: Para) = heights[p] ?: places[p]?.height ?: ONE_LINE
    /** The height of paragraph [i] in points, with its spacing. */
    fun heightOf(i: Int): Float = m.paras.getOrNull(i)?.let { if (it.vanishes) 0f else heightOf(it) } ?: 0f

    /** The empty paper in points under the text of a sheet with the paragraphs [from] to [to], where [room] points are for text. */
    fun rest(from: Int, to: Int, room: Float): Float {
        var used = 0f
        for (i in from..to) { val p = m.paras.getOrNull(i) ?: continue; if (!p.vanishes) used += heightOf(p) }
        return (room - used).coerceAtLeast(0f)
    }

    /** Lays the document out as print does. Off the main thread. */
    fun lay() {
        val paras = m.paras.toList()
        val at = Docx.placesOf(m)
        if (at.pages.size != paras.size) return
        val end = m.looks.page.sane().let { it.hPt - it.bottom }
        val out = java.util.IdentityHashMap<Para, Place>(paras.size)
        for (i in paras.indices) {
            val next = if (i < paras.lastIndex && at.pages[i + 1] == at.pages[i]) at.tops[i + 1] else if (i < paras.lastIndex) end else at.tops[i] + ONE_LINE
            out[paras[i]] = Place(at.pages[i], (next - at.tops[i]).coerceAtLeast(0f))
        }
        places = out
    }

    private companion object { const val ONE_LINE = 14f }
}

/**
 * The sheets of [m], laid out again a moment after an edit. [pages] false: the document has no pages (a text file, the web layout).
 * [edits] is a function, so that the caller is not composed again for each key: the page is made with a list of all paragraphs.
 */
@Composable
internal fun rememberDocSheets(m: DocModel, edits: () -> Int, pages: Boolean): DocSheets {
    val sheets = remember(m) { DocSheets(m) }
    if (sheets.paged != pages) sheets.paged = pages
    val now by rememberUpdatedState(edits)
    LaunchedEffect(sheets, pages) {
        if (!pages) return@LaunchedEffect
        var wait = 0L
        snapshotFlow { now() to m.looks }.collectLatest {
            delay(wait)
            val t = System.nanoTime()
            withContext(Dispatchers.Default) { runCatching { sheets.lay() } }
            // A long document takes longer to lay out: it waits longer for the end of the typing.
            wait = ((System.nanoTime() - t) / 1_000_000 * 4).coerceIn(400, 6_000)
        }
    }
    return sheets
}

/** The header, the notes or the footer of the document, with its height told to the [sheets]; nothing of it once it is gone. */
@Composable
internal fun SheetPartBox(sheets: DocSheets, part: SheetPart, pt: (Int) -> Float, content: @Composable () -> Unit) {
    Box(Modifier.onSizeChanged { sheets.measured(part, pt(it.height)) }) { content() }
}
