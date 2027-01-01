package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Canvas

/** The headers and footers of a document with a file ([DocModel.kept]), laid out for its pages. */
internal class PageHeads(private val m: DocModel, private val maker: ParaMaker, private val sheets: List<PaperPage>) {
    private val now = m.heads()
    private class Laid(val body: HeadBody, var lay: TableLay, var told: Pair<String, String>)
    private val laid = HashMap<Triple<UInt, Int, Boolean>, Laid?>()
    /** [lay] null: the header is only its [text]. */
    class Shown(val text: String, val lay: TableLay?) { val height: Float get() = lay?.heights?.sum() ?: 0f }

    /** The header or the footer of page [page] (from 1), which is in section [section]. [opens]: the section begins on that page. */
    fun on(page: Int, section: Int, opens: Boolean, footer: Boolean, number: String = "1", pages: String = "1"): Shown? {
        val kept = m.kept ?: return null
        val s = kept.head(now, footer, page.toUInt(), section.toUInt(), opens)
        val body = s.body ?: return Shown(s.text, null)
        maker.page = number to pages
        val sheet = sheets[section.coerceIn(0, sheets.lastIndex)]
        val l = laid.getOrPut(Triple(body, section, footer)) {
            m.headBody(body, section, sheet.page.textWidth)?.let { b -> if (b.counts) b.tell(number, pages); Laid(b, TableLay(maker, TableGrid(b.para, kept, sheet.page.textWidth)), number to pages) }
        } ?: return Shown(s.text, null)
        if (l.body.counts && l.told != number to pages) { l.body.tell(number, pages); l.lay = TableLay(maker, TableGrid(l.body.para, kept, sheet.page.textWidth)); l.told = number to pages }
        return Shown(s.text, l.lay)
    }

    /** Where the text of a page starts and ends: under a header and over a footer that are higher than the margins. */
    fun room(page: Int, section: Int, opens: Boolean): Pair<Float, Float> {
        val s = sheets[section.coerceIn(0, sheets.lastIndex)]; val h = s.page.hPt
        val head = on(page, section, opens, footer = false)?.height ?: 0f; val foot = on(page, section, opens, footer = true)?.height ?: 0f
        val top = maxOf(s.page.top, if (head > 0f) s.headAt + s.headGap + head else 0f).coerceAtMost(maxOf(s.page.top, h * 0.6f))
        val low = h - maxOf(s.page.bottom, if (foot > 0f) s.footAt + s.footGap + foot else 0f)
        return top to low.coerceAtLeast(minOf(h - s.page.bottom, h * 0.4f, top + 40f))
    }

    fun draw(c: Canvas, shown: Shown, section: Int, footer: Boolean) {
        val lay = shown.lay ?: return; val s = sheets[section.coerceIn(0, sheets.lastIndex)]
        lay.sheet = 0f to 0f
        lay.draw(c, s.page.left, if (footer) s.page.hPt - s.footAt - shown.height else s.headAt, 0, 0f, lay.heights[0], false)
    }
}
