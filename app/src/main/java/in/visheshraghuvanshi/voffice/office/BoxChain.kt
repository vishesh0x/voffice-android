package `in`.visheshraghuvanshi.voffice.office

import documents.core.DocBoxLink

// The text of a box that goes on in the next one: each box shows the lines that fit in it, and the next one goes on from there.

/** The lines of a text from [from] until [to] in [lay], which show in one box. */
internal class BoxPart(val lay: TableLay, val from: Float, val to: Float)

/** The boxes in the text of [m] whose words go from one to the next. */
internal class BoxChains(private val m: DocModel) {
    private class Box(val scene: DocScene, val shape: Int, val link: DocBoxLink)
    private class Chain(val boxes: List<Box>) { var parts: Map<Boolean, List<BoxPart?>> = emptyMap() }
    private val of = HashMap<Pair<DocScene, Int>, Pair<Chain, Int>>()

    init {
        val wholes = WholeObjects(m.paras)
        val all = m.paras.flatMap { wholes.drawings(it) }.flatMap { d -> d.links.map { Box(d, it.shape.toInt(), it) } }
        val named = HashMap<String, Box>(); for (b in all) named.putIfAbsent(b.link.name, b)
        fun next(b: Box) = b.link.next?.let { named[it] }?.takeIf { it !== b }
        val after = all.mapNotNullTo(HashSet()) { next(it) }
        for (b in all) {
            if (b in after || next(b) == null || b.shape !in b.scene.texts) continue
            val list = ArrayList<Box>(); var at: Box? = b
            while (at != null && at !in list && list.size < 200) { list += at; at = next(at) }
            val chain = Chain(list)
            list.forEachIndexed { k, x -> of.putIfAbsent(x.scene to x.shape, chain to k) }
        }
    }

    /** What shape number [shape] of [scene] shows of a text that goes through more than one box (null: its text is its own, or the text ends before it). [lay] lays the text out for a width. */
    fun part(scene: DocScene, shape: Int, dark: Boolean, lay: (DocScene, Int, Float) -> TableLay?): BoxPart? {
        val (chain, k) = of[scene to shape] ?: return null
        val parts = chain.parts[dark] ?: run {
            val first = chain.boxes[0]; val laid = HashMap<Float, TableLay?>()
            var mark: Pair<Int, Int>? = 0 to 0
            chain.boxes.map { b ->
                val sh = b.scene.slide.shapes.getOrNull(b.shape); val from = mark
                if (sh == null || from == null) return@map null
                val r = SlideText.room(sh, sh.w * b.scene.w, sh.h * b.scene.h, 1f); val wide = r.width().coerceAtLeast(8f)
                val l = laid.getOrPut(wide) { lay(first.scene, first.scene.texts.indexOf(first.shape), wide) } ?: return@map null
                val y = l.at(from); val to = l.cut(0, y, r.height().coerceAtLeast(0f))
                mark = l.mark(to)
                BoxPart(l, y, to)
            }.also { chain.parts = chain.parts + (dark to it) }
        }
        return parts.getOrNull(k)
    }
}
