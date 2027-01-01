package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import documents.core.DocParaPlace
import documents.core.DocRule
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.TabGap
import `in`.visheshraghuvanshi.voffice.office.framed
import `in`.visheshraghuvanshi.voffice.office.joins
import `in`.visheshraghuvanshi.voffice.office.place

/** The lines and the colour around a paragraph. [above], [below]: the box goes on in the paragraph before, or in the one after. */
class ParaFrame(val place: DocParaPlace, val above: Boolean, val below: Boolean)

/** The box around paragraph [i], or null. Neighbours with the same lines, colour and indents stand in one box, as in Word. */
internal fun paraFrame(m: DocModel, i: Int): ParaFrame? = paraFrame(m.paras, m.kept, i)
internal fun paraFrame(ps: List<Para>, kept: documents.core.DocKept?, i: Int): ParaFrame? {
    val p = ps[i].place(kept)?.takeIf { it.framed } ?: return null
    return ParaFrame(p, i > 0 && !ps[i].pageBreak && p.joins(ps[i - 1].place(kept)), i < ps.lastIndex && !ps[i + 1].pageBreak && p.joins(ps[i + 1].place(kept)))
}

private const val TOP = 0; private const val LEFT = 1; private const val BOTTOM = 2; private const val RIGHT = 3
private fun DocRule.room() = if (width > 0f) width.safePt(100f) + space.safePt(100f) else 0f

/** Draws [f] around the content, with the room that its lines need; the space between paragraphs of one box is in the box. */
internal fun Modifier.paraFrame(f: ParaFrame, r: DocRender, spaceTop: Dp, spaceBottom: Dp): Modifier {
    val k = r.scale.safePt(8f); val rules = f.place.rules
    fun Float.at() = (this * k).dp.safePad()
    val top = if (f.above) 0f else rules[TOP].room(); val bottom = if (f.below) 0f else rules[BOTTOM].room()
    return padding(top = if (f.above) 0.dp else spaceTop, bottom = if (f.below) 0.dp else spaceBottom)
        .drawBehind {
            val u = k * density
            val x0 = -rules[LEFT].room() * u; val x1 = size.width + rules[RIGHT].room() * u
            // The dark reading page keeps its own colours: its light text could not be read on the colour of the file.
            if (f.place.shade != 0 && r.mode == 0) drawRect(Color(f.place.shade), Offset(x0, 0f), Size(x1 - x0, size.height))
            fun line(rule: DocRule, a: Offset, b: Offset, inwards: Offset) {
                if (rule.width <= 0f) return
                val w = (rule.width.safePt(100f) * u).coerceAtLeast(1f); val mid = Offset(inwards.x * w / 2, inwards.y * w / 2)
                val color = if (rule.color != 0) r.readable(rule.color) else r.ink
                if (rule.kind.toInt() == 1) {   // two thin lines
                    drawLine(color, a + mid / 3f, b + mid / 3f, (w / 3f).coerceAtLeast(1f)); drawLine(color, a + mid * (5f / 3f), b + mid * (5f / 3f), (w / 3f).coerceAtLeast(1f))
                } else drawLine(color, a + mid, b + mid, w, pathEffect = when (rule.kind.toInt()) { 2 -> PathEffect.dashPathEffect(floatArrayOf(w * 4, w * 3)); 3 -> PathEffect.dashPathEffect(floatArrayOf(w, w)); else -> null })
            }
            if (!f.above) line(rules[TOP], Offset(x0, 0f), Offset(x1, 0f), Offset(0f, 1f))
            if (!f.below) line(rules[BOTTOM], Offset(x0, size.height), Offset(x1, size.height), Offset(0f, -1f))
            line(rules[LEFT], Offset(x0, 0f), Offset(x0, size.height), Offset(1f, 0f))
            line(rules[RIGHT], Offset(x1, 0f), Offset(x1, size.height), Offset(-1f, 0f))
        }
        .padding(top = top.at() + if (f.above) spaceTop else 0.dp, bottom = bottom.at() + if (f.below) spaceBottom else 0.dp)
}

/** Fills the tabs of [layout] that have a leader: dots, dashes or a line from the text before the tab to the text after it. */
internal fun DrawScope.drawTabLeads(layout: TextLayoutResult, tabs: List<TabGap>, color: Color) {
    for (t in tabs) {
        val lead = t.lead ?: continue
        if (t.at >= layout.layoutInput.text.length) continue
        val b = layout.getBoundingBox(t.at); val line = layout.getLineForOffset(t.at); val em = layout.layoutInput.style.fontSize.let { if (it.isSp) it.toPx() else 14f }
        val base = layout.getLineBaseline(line); val w = (em * 0.06f).coerceAtLeast(1f)
        if (b.width < em * 0.3f) continue
        when (lead) {
            '_' -> drawLine(color, Offset(b.left, base + w), Offset(b.right, base + w), w)
            else -> {
                // The marks stand on one grid in all lines, so that those of two lines are one under the other.
                val step = (em * if (lead == '-') 0.35f else 0.27f).coerceAtLeast(3f); val y = if (lead == '.') base - w else base - em * 0.27f
                var x = (kotlin.math.ceil(b.left / step) * step)
                while (x + step * 0.6f <= b.right) { if (lead == '-') drawLine(color, Offset(x, y), Offset(x + step * 0.6f, y), w) else drawCircle(color, w, Offset(x + step * 0.3f, y)); x += step }
            }
        }
    }
}
