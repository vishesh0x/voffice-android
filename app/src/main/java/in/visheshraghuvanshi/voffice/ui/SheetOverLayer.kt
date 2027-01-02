package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.SheetOver
import `in`.visheshraghuvanshi.voffice.office.SheetOverDraw
import `in`.visheshraghuvanshi.voffice.office.SheetPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Things that are far from the view are not drawn, and the rows between are not measured. */
private const val FAR_ROWS = 2000
/** EMU to a point, and the largest place or size that is taken from a file. */
private const val EMU = 12700f
private const val MAX_EMU = 20_000_000L

/** What is over the cells of [s] now. The charts are worked out away from the screen, because they can read a large workbook. */
@Composable
internal fun rememberSheetOver(s: Sheet): State<List<SheetOver>> {
    val out = remember(s) { mutableStateOf(emptyList<SheetOver>()) }
    LaunchedEffect(s) {
        snapshotFlow { Triple(s.overStamp, s.charts.toList(), s.pictures.toList()) }.collectLatest {
            out.value = withContext(Dispatchers.Default) { runCatching { s.overCells() }.getOrDefault(emptyList()) }
        }
    }
    return out
}

/** The rows and columns that the grid needs to show all of it: a chart can be far on the right of the cells. */
internal fun reachOf(over: List<SheetOver>): Pair<Int, Int> =
    (over.maxOfOrNull { it.row2 + 2 } ?: 0).coerceAtMost(20_000) to (over.maxOfOrNull { it.col2 + 2 } ?: 0).coerceAtMost(1_000)

/**
 * The pictures, charts and shapes over the cells of [s] ([state]). The frozen rows and columns and the rest of the grid each show their part,
 * as the cells do. Touches go to the cells under it, but a button that starts a macro takes them for [onPress]. [cols]: where the columns that scroll start, in pixels; [list]: the rows, whose
 * keys are the row numbers.
 */
@Composable
internal fun SheetOverLayer(
    s: Sheet, state: State<List<SheetOver>>, list: LazyListState, modifier: Modifier, headW: Dp, headH: Dp, zoom: Float, frozenRows: Int, frozenCols: Int,
    cols: FloatArray, scroll: () -> Float, rowHeight: (Int) -> Dp, colWidth: (Int) -> Dp, onPress: ((documents.core.MacroPress) -> Unit)? = null,
) {
    val over = state.value; val pictures = s.pictures
    val seen by produceState(emptyMap<SheetPicture, Bitmap>(), pictures.toList()) {
        value = withContext(Dispatchers.Default) { pictures.toList().associateWith { runCatching { ImageProc.decodeBytes(it.bytes, 2400) }.getOrNull() }.filterValues { it != null }.mapValues { it.value!! } }
    }
    if (over.isEmpty()) return
    val kept = stringResource(R.string.chart_kept)
    val density = LocalDensity.current
    val places = OverPlaces(s, list, density, headW, headH, zoom, frozenRows, frozenCols, cols, scroll, rowHeight, colWidth)
    Canvas(modifier) {
        for (o in over) {
            val p = if (o.kind == SheetOver.PICTURE) pictures.getOrNull(o.index) ?: continue else null
            val bmp = if (p != null) seen[p] ?: continue else null
            places.parts(o, p, size.width, size.height) { b, area ->
                clipRect(area.left, area.top, area.right, area.bottom) { drawIntoCanvas { c ->
                    if (bmp != null) c.nativeCanvas.drawBitmap(bmp, null, b, smooth) else SheetOverDraw.draw(c.nativeCanvas, o, b, places.scale, kept)
                } }
            }
        }
    }
    // Only the buttons take touches, and all others go to the cells under them.
    val buttons = if (onPress == null) emptyList() else over.filter { it.press != null && (it.kind != SheetOver.PICTURE || it.index < pictures.size) }
    if (buttons.isNotEmpty() && onPress != null) Layout(modifier = modifier.clipToBounds(), content = {
        buttons.forEach { o ->
            val name = o.press!!.words.ifBlank { o.words }.ifBlank { stringResource(R.string.macro_button) }
            Box(Modifier.clickable(onClickLabel = stringResource(R.string.macro_run), role = Role.Button) { onPress(o.press!!) }.semantics { contentDescription = name })
        }
    }) { boxes, c ->
        val w = c.maxWidth; val h = c.maxHeight
        layout(w, h) {
            boxes.forEachIndexed { i, m ->
                // The largest part of it that shows: a button over the edge of the frozen cells has more than one.
                var best: RectF? = null
                val o = buttons[i]
                places.parts(o, if (o.kind == SheetOver.PICTURE) pictures.getOrNull(o.index) else null, w.toFloat(), h.toFloat()) { b, area ->
                    val seenPart = RectF(b); if (seenPart.intersect(area) && seenPart.width() * seenPart.height() > (best?.let { it.width() * it.height() } ?: 0f)) best = seenPart
                }
                best?.let { b -> m.measure(Constraints.fixed(b.width().toInt().coerceIn(0, w), b.height().toInt().coerceIn(0, h))).place(b.left.toInt(), b.top.toInt()) }
            }
        }
    }
}

/** Where the things over the cells of [s] are on the screen now. */
private class OverPlaces(
    private val s: Sheet, private val list: LazyListState, density: Density, headW: Dp, headH: Dp, zoom: Float, private val frozenRows: Int, private val frozenCols: Int,
    private val cols: FloatArray, private val scroll: () -> Float, private val rowHeight: (Int) -> Dp, private val colWidth: (Int) -> Dp,
) : Density by density {
    /** Pixels for a point of paper. */
    val scale = 160f / 72f * density.density * zoom
    private val edge = 2.dp.toPx(); private val left = headW.toPx(); private val top = headH.toPx()
    private fun row(r: Int) = if (s.rowVisible(r)) rowHeight(r).toPx() else 0f
    private fun frozenTop(r: Int): Float { var y = top; for (i in 0 until minOf(r, frozenRows)) y += row(i); return y }
    private fun frozenLeft(c: Int): Float { var x = left; for (i in 0 until minOf(c, frozenCols)) x += colWidth(i).toPx(); return x }

    /** Gives [show] the place of [o] ([p]: its picture) and the part of the grid that it shows in, for each part that has some of it. */
    fun parts(o: SheetOver, p: SheetPicture?, width: Float, height: Float, show: (RectF, RectF) -> Unit) {
        val bodyX = frozenLeft(frozenCols) + if (frozenCols > 0) edge else 0f; val bodyY = frozenTop(frozenRows) + if (frozenRows > 0) edge else 0f
        val lines = list.layoutInfo.visibleItemsInfo.filter { it.key is Int }
        val first = lines.firstOrNull(); val last = lines.lastOrNull()
        // Where a place is in the columns that scroll and in the rows that scroll; the frozen cells come before them.
        fun x(c: Int, share: Float, still: Boolean): Float {
            val w = colWidth(c).toPx() * share
            if (still) return if (c <= frozenCols) frozenLeft(c) + w else frozenLeft(frozenCols) + cols[(c - frozenCols).coerceAtMost(cols.size - 1)] + w
            return if (c >= frozenCols) bodyX - scroll() + cols[(c - frozenCols).coerceAtMost(cols.size - 1)] + w else bodyX - scroll() - (frozenLeft(frozenCols) - frozenLeft(c)) + w
        }
        fun y(r: Int, share: Float, still: Boolean): Float? {
            val from = if (still) 0 else first?.key as? Int ?: return null
            if (kotlin.math.abs(r - from) > FAR_ROWS) return null
            var y = if (still) top else first!!.offset.toFloat()
            if (r >= from) for (i in from until r) y += row(i) else for (i in r until from) y -= row(i)
            return y + row(r) * share
        }
        val (r1, r2) = if (p != null) p.row to p.row else o.row to o.row2
        val (c1, c2) = if (p != null) p.col to p.col else o.col to o.col2
        // A place far outside the sheet (row 2 billion) is skipped, not walked to.
        if (r1 < 0 || c1 < 0 || r1 > s.rows + 1000 || c1 > s.cols + 100) return
        fun box(stillX: Boolean, stillY: Boolean): RectF? {
            val l = x(c1, o.x, stillX); val t = y(r1, o.y, stillY)
            if (p == null) { val b = y(r2, o.y2, stillY); return if (t == null && b == null) null else RectF(l, t ?: -1e5f, x(c2, o.x2, stillX), b ?: 1e5f) }
            fun px(emu: Long) = emu.coerceIn(-MAX_EMU, MAX_EMU) / EMU * scale
            return t?.let { RectF(l + px(p.dx), it + px(p.dy), l + px(p.dx) + px(p.cx), it + px(p.dy) + px(p.cy)) }
        }
        for (stillY in listOf(true, false)) for (stillX in listOf(true, false)) {
            val area = RectF(if (stillX) left else bodyX, if (stillY) top else bodyY, if (stillX) frozenLeft(frozenCols) else width, if (stillY) frozenTop(frozenRows) else height)
            if (area.width() <= 0f || area.height() <= 0f) continue
            if (stillY && r1 >= frozenRows || stillX && c1 >= frozenCols) continue
            // Above the first row or under the last row of the view: nothing to measure.
            if (!stillY && (last == null || r1 > last.key as Int || p == null && r2 < first!!.key as Int)) continue
            val b = box(stillX, stillY) ?: continue
            if (RectF.intersects(b, area)) show(b, area)
        }
    }
}

private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
