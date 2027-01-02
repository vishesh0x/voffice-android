package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.office.DocScene
import `in`.visheshraghuvanshi.voffice.office.ImageBlock
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.TableData
import `in`.visheshraghuvanshi.voffice.office.WholeObjects
import `in`.visheshraghuvanshi.voffice.office.labelsInCell
import `in`.visheshraghuvanshi.voffice.office.shownInCell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.office.TableEdge
import `in`.visheshraghuvanshi.voffice.office.TableGrid
import `in`.visheshraghuvanshi.voffice.office.place
import `in`.visheshraghuvanshi.voffice.office.plainPlace
import `in`.visheshraghuvanshi.voffice.office.space
import `in`.visheshraghuvanshi.voffice.office.start

/** The columns of a table on the screen, in dp from its left edge: [left] and [wide] of some columns from one on. */
internal class CellColumns(val total: Float, val left: (Int, Int) -> Float, val wide: (Int, Int) -> Float)

/**
 * The cells of a table: [cell] shows the one at a row and a column (not those that a merged cell covers). A row is as high as its
 * highest cell and as its file asks; a cell over more rows goes on to the end of its last one.
 */
@Composable
internal fun CellGrid(grid: TableGrid, at: CellColumns, render: DocRender, modifier: Modifier, cell: @Composable (Int, Int) -> Unit) {
    val spots = ArrayList<Pair<Int, Int>>()
    for (r in 0 until grid.rows) for (c in 0 until grid.cols) if (!grid.isCovered(r, c)) spots += r to c
    val k = render.scale.safePt(8f)
    // The top of each row in pixels, known after the cells are measured: the lines of the file are drawn from them, over the cells.
    var tops by remember { mutableStateOf(IntArray(0)) }
    val lines = if (!grid.fileLines) Modifier else Modifier.drawWithContent { drawContent(); val t = tops
        if (t.size == grid.rows + 1) for ((r, c) in spots) {
            val (rs, cs) = grid.span(r, c)
            fun bar(e: TableEdge, x0: Float, y0: Float, x1: Float, y1: Float) = drawRect(if (e.color == 0) render.ink else render.readable(e.color), Offset(x0, y0), Size(x1 - x0, y1 - y0))
            fun thick(e: TableEdge) = (e.width.safePt(24f) * k).dp.toPx().coerceAtLeast(1f)
            val x0 = at.left(c, cs).dp.toPx(); val x1 = x0 + at.wide(c, cs).dp.toPx(); val y0 = t[r].toFloat(); val y1 = t[r + rs].toFloat()
            for (n in c until c + cs) grid.side(r, c, 0, n)?.let { val x = at.left(n, 1).dp.toPx(); bar(it, x, y0, x + at.wide(n, 1).dp.toPx(), y0 + thick(it)) }
            grid.side(r, c, 2)?.let { bar(it, x0, y1 - thick(it), x1, y1) }
            val (a, b) = if (grid.mirrored) x1 to x0 else x0 to x1
            grid.side(r, c, 1)?.let { val w = thick(it) / 2; bar(it, a - w, y0, a + w, y1) }
            grid.side(r, c, 3)?.let { val w = thick(it) / 2; bar(it, b - w, y0, b + w, y1) }
        }
    }
    Layout({ for ((r, c) in spots) androidx.compose.runtime.key(r, c) { Box(propagateMinConstraints = true) { cell(r, c) } } }, modifier.then(lines)) { items, _ ->
        fun x(c: Int, n: Int) = at.left(c, n).dp.roundToPx()
        fun w(c: Int, n: Int) = ((at.left(c, n) + at.wide(c, n)).dp.roundToPx() - x(c, n)).coerceAtLeast(1)
        // A cell of more pixels than one box on the screen can have takes the height that it has.
        fun most(w: Int) = if (w < 8_000) 260_000 else 32_000
        val need = IntArray(spots.size) { i -> val (r, c) = spots[i]; items[i].minIntrinsicHeight(w(c, grid.span(r, c).second)) }
        val high = IntArray(grid.rows) { r -> ((grid.height(r)?.first ?: 0f) * k).dp.roundToPx() }
        for (i in spots.indices) { val (r, c) = spots[i]; if (grid.span(r, c).first == 1 && grid.height(r)?.second != true) high[r] = maxOf(high[r], need[i]) }
        for (i in spots.indices) { val (r, c) = spots[i]; val n = grid.span(r, c).first
            if (n > 1) { val have = (r until r + n).sumOf { high[it].toLong() }; if (need[i] > have) high[r + n - 1] += (need[i] - have).toInt() } }
        val top = IntArray(grid.rows + 1); for (r in 0 until grid.rows) top[r + 1] = (top[r].toLong() + high[r]).coerceAtMost(16_000_000).toInt()
        val placed = items.mapIndexed { i, m -> val (r, c) = spots[i]; val (rs, cs) = grid.span(r, c); val h = top[r + rs] - top[r]; val w = w(c, cs)
            m.measure(if (h <= most(w)) Constraints.fixed(w, h) else Constraints(minWidth = w, maxWidth = w)) }
        if (!tops.contentEquals(top)) tops = top
        layout(at.total.dp.roundToPx().coerceAtLeast(0), top.last()) { placed.forEachIndexed { i, p -> val (r, c) = spots[i]; p.place(x(c, grid.span(r, c).second), top[r]) } }
    }
}

/** A table in a cell. It only shows: a tap opens the text of the cell. */
@Composable
private fun InnerTable(p: Para, render: DocRender, width: Float) {
    val t = p.table ?: return; val k = render.scale.safePt(8f)
    val grid = remember(p, render, width) { TableGrid(p, render.kept, width) }
    val rule = if (t.borders) render.ink else Color.Transparent
    CellGrid(grid, CellColumns(grid.width * k, { c, n -> grid.left(c, n) * k }, { c, n -> grid.wide(c, n) * k }), render,
        Modifier.padding(top = ((grid.place?.over ?: 0f).safePt() * k).dp.safePad(24.dp), bottom = ((grid.place?.under ?: 0f).safePt() * k).dp.safePad(24.dp)).fromLeft((grid.x * k).dp)) { r, c ->
        val key = TableData.richKey(r, c); val shade = t.shading[key]; val inCell = if (shade != null) render.asPrinted() else render
        val own = grid.room(r, c); val room = own.map { (it * k).dp.safePad(32.dp) }
        val ps = t.richAt(r, c) ?: remember(p, r, c) { listOf(Para(PStyle.BODY, listOf(Run(t.cells[r].getOrElse(c) { "" })))) }
        RichCell(ps, inCell, (grid.wide(c, grid.span(r, c).second) - own[1] - own[3]).coerceAtLeast(1f), Modifier.background(if (shade != null) Color(shade) else Color.Transparent)
            .then(if (grid.fileLines) Modifier else Modifier.border(0.5.dp, rule))
            .absolutePadding(top = room[0], left = if (grid.mirrored) room[3] else room[1], bottom = room[2], right = if (grid.mirrored) room[1] else room[3]), t.vAlign[key] ?: 0)
    }
}

/** Objects over or under the text of a cell, each at its place from the top of the text. It takes no room. */
@Composable
private fun LooseArt(list: List<DocScene>, render: DocRender) {
    val k = render.scale.safePt(8f)
    for (d in list) { val at = d.place ?: continue
        Canvas(Modifier.layout { m, _ -> val q = m.measure(Constraints.fixed((d.w * k).dp.roundToPx().coerceIn(1, 8000), (d.h * k).dp.roundToPx().coerceIn(1, 8000))); layout(0, 0) { q.place((at.x * k).dp.roundToPx(), (at.y * k).dp.roundToPx()) } }
            .semantics { contentDescription = d.alt }) { scene(d, size.width / d.w, render.paper) } }
}

/** What stands in a cell of a table, [width] points wide: its own paragraphs, drawn with their styles and run formatting like body text, its tables and its drawings. */
@Composable
internal fun RichCell(own: List<Para>, render: DocRender, width: Float, modifier: Modifier, vAlign: Int = 0) {
    val k = render.scale.safePt(8f)
    val rules = remember(render) { render.kept?.spacing() }
    val labels = remember(own, render) { HashMap<Para, String>().also { l -> labelsInCell(own, render.looks, render.kept).forEachIndexed { i, s -> l[own[i]] = s } } }
    val ps = remember(own, render) { shownInCell(own, render.kept) }
    val wholes = remember(ps) { WholeObjects(ps) }
    Column(modifier, verticalArrangement = when (vAlign) { 1 -> Arrangement.Center; 2 -> Arrangement.Bottom; else -> Arrangement.Top }) {
        // Those at a place in the cell (not in its text) stand from its first line, which is at its top as a rule.
        LooseArt(ps.flatMap { p -> wholes.drawings(p).filter { it.place?.ofSheet == true } }, render)
        for ((i, p) in ps.withIndex()) {
            val drawings = wholes.drawings(p); val (loose, inText) = drawings.partition { it.place != null }
            LooseArt(loose.filter { it.place?.ofSheet == false }, render)
            for (d in inText) { val by = minOf(1f, width / d.w)
                val at = if (d.x != null && by == 1f) d.x!! else when (d.align) { 1 -> (width - d.w * by) / 2; 2 -> width - d.w * by; else -> 0f }
                Canvas(Modifier.fromLeft((at * k).dp).size((d.w * by * k).dp.safePad(8192.dp), (d.h * by * k).dp.safePad(8192.dp)).semantics { contentDescription = d.alt }) { scene(d, size.width / d.w, render.paper) } }
            if (wholes.hides(p) || p.drawnAlone && p.text.isEmpty()) continue
            if (p.table != null) { InnerTable(p, render, width); continue }
            p.image?.let { CellPicture(it, p.align, render, width) }
            if (p.image != null) continue
            val look = render.looks.of(p)
            val place = p.place(render.kept)
            fun pts(v: Float) = (v.safePt() * k).dp.safePad(24.dp)
            val before = pts(if (place != null) space(ps, render.looks, rules, i, top = true) else p.before ?: look.before)
            val after = pts(if (place != null) space(ps, render.looks, rules, i, top = false) else p.after ?: look.after)
            if (place == null) {
                val lead = labels[p].orEmpty().let { if (it.isEmpty()) "" else "$it  " }
                CellText(p, render, docTextStyle(look, p, render), lead, null, 0f, width, Modifier.fillMaxWidth().padding(start = (p.indent.safePt() * k).dp.safePad(), top = before, bottom = after))
                continue
            }
            // The file says where the text, its number and its lines stand.
            val own = docTextStyle(look, p, render); val label = labels[p].orEmpty()
            val mark = place.mark?.takeIf { label.isNotEmpty() }; val markStyle = mark?.let { markStyle(own, it, render) }
            val measurer = rememberTextMeasurer(); val unit = k * LocalDensity.current.density
            val number = if (mark == null || !(unit > 0f)) null else NumberAt(place, mark, measurer.measure(label, markStyle!!, softWrap = false).size.width / unit, render.tabEvery, width)
            val from = number?.text ?: (place.left + place.first)
            val style = own.copy(textIndent = TextIndent(((from - place.start).coerceAtLeast(0f) * k).sp, ((place.left - place.start) * k).sp))
            val right = place.rtl == true; val frame = paraFrame(ps, render.kept, i)
            fun Float.at(): Dp = (this * k).dp.safePad()
            Box(Modifier.fillMaxWidth().absolutePadding(left = (if (right) place.right else place.start).at(), right = (if (right) place.start else place.right).at())
                .then(if (frame != null) Modifier.paraFrame(frame, render, before, after) else Modifier.padding(top = before, bottom = after))) {
                if (number != null) {
                    val far = ((number.number - place.start) * k).dp
                    Text(label, Modifier.align(if (right) Alignment.TopEnd else Alignment.TopStart).absoluteOffset(x = if (right) -far else far).wrapContentWidth(if (right) Alignment.End else Alignment.Start, unbounded = true),
                        style = markStyle!!, maxLines = 1, softWrap = false)
                }
                CellText(p, render, style, if (number == null && label.isNotEmpty()) "$label  " else "", place, from, width, Modifier.fillMaxWidth())
            }
        }
    }
}

/** A picture in a cell, as wide as in the text of the page but not wider than the cell. */
@Composable
private fun CellPicture(im: ImageBlock, align: Int, render: DocRender, width: Float) {
    val k = render.scale.safePt(8f); val w = (im.frac * render.looks.page.sane().textWidth).coerceIn(1f, width.coerceAtLeast(1f)); val h = w * im.hPx.coerceAtLeast(1) / im.wPx.coerceAtLeast(1)
    val bm = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, im) { value = withContext(Dispatchers.Default) { ImageProc.decodeBytes(im.bytes, 1200)?.asImageBitmap() } }.value
    Box(Modifier.fillMaxWidth(), contentAlignment = when (align) { 1 -> Alignment.TopCenter; 2 -> Alignment.TopEnd; else -> Alignment.TopStart }) {
        Canvas(Modifier.size((w * k).dp.safePad(8192.dp), (h * k).dp.safePad(8192.dp)).semantics { contentDescription = "" }) {
            if (bm != null) drawImage(bm, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())) }
    }
}

/** The text of a paragraph in a cell, after [lead]. With [place] its tabs go to the stops of the file. */
@Composable
private fun CellText(p: Para, render: DocRender, style: androidx.compose.ui.text.TextStyle, lead: String, place: documents.core.DocParaPlace?, from: Float, width: Float, modifier: Modifier) {
    val k = render.scale.safePt(8f); val measurer = rememberTextMeasurer(); val unit = k * LocalDensity.current.density
    val raw = lead + p.runs.filterNot { it.hidden }.joinToString("") { it.text }
    val tabs = remember(p) { TabsNow() }
    val text = buildAnnotatedString {
        append(lead)
        for (run in p.runs) { if (run.hidden) continue; val t = shownCase(showTabs(run.text), run); val sp = runSpan(run, render); if (sp != null) withStyle(sp) { append(t) } else append(t) }
    }.let { a -> if (raw.length != a.text.length) a else tabs.fill(a, raw) { part -> measurer.measure(part, style.copy(textIndent = null), softWrap = false).multiParagraph.maxIntrinsicWidth }.apply(unit, place ?: plainPlace(), from, render.tabEvery, width) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Double strikethrough is drawn from the layout (the number in front shifts the runs by its length).
    val struck = if (p.runs.any { it.doubleStrike }) listOf(Run(lead)) + p.runs.filterNot { it.hidden } else emptyList()
    val small = if (p.runs.any { it.asian != null }) listOf(Run(lead)) + p.runs.filterNot { it.hidden } else emptyList()
    Text(if (small.isEmpty()) text else asianRoom(text, small, unit, LocalDensity.current, render.looks.of(p).sizePt) { part -> measurer.measure(part, style.copy(textIndent = null), softWrap = false).multiParagraph.maxIntrinsicWidth }, modifier.drawWithContent {
        drawContent(); val l = layout
        if (l != null && l.layoutInput.text.length == raw.length && tabs.gaps.any { it.lead != null }) drawTabLeads(l, tabs.gaps, style.color)
        if (l != null && small.isNotEmpty()) drawSmallLetters(l, small, render, render.looks.of(p).sizePt, style.color)
        if (l != null && struck.isNotEmpty()) drawDoubleStrikes(l, struck, render) { run ->
            if (run.size > 0f) (run.size * render.scale).sp.toPx() else if (style.fontSize.isSpecified) style.fontSize.toPx() else 14.sp.toPx() }
    }, style = style, onTextLayout = { layout = it })
}
