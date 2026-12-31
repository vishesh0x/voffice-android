package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Rect
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.office.PptxDoc
import `in`.visheshraghuvanshi.voffice.office.readZip
import java.io.File

/**
 * Small decks with animations as PowerPoint writes them, and eyes for the tests of the slide show: where a red, a green or a blue
 * thing is on the screen, and how strong its colour is there (0 not seen, 1 solid) over a white slide.
 */
object ShowOnScreen {
    const val RED = 0; const val GREEN = 1; const val BLUE = 2
    private val hex = listOf("FF0000", "00FF00", "0000FF")
    private const val W = 12192000; private const val H = 6858000

    /** A box with no outline, in hundredths of the slide. */
    fun box(id: Int, colour: Int, x: Int, y: Int, w: Int, h: Int) =
        "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Box $id\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr>${xfrm(x, y, w, h)}" +
            "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"${hex[colour]}\"/></a:solidFill><a:ln><a:noFill/></a:ln></p:spPr></p:sp>"

    /** A text box with one paragraph for each colour (null: an empty paragraph). */
    fun text(id: Int, colours: List<Int?>, x: Int, y: Int, w: Int, h: Int) =
        "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Text $id\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr>${xfrm(x, y, w, h)}" +
            "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr><p:txBody><a:bodyPr wrap=\"square\"><a:noAutofit/></a:bodyPr><a:lstStyle/>" +
            colours.joinToString("") { c -> if (c == null) "<a:p><a:endParaRPr lang=\"en-US\" sz=\"4000\"/></a:p>" else
                "<a:p><a:r><a:rPr lang=\"en-US\" sz=\"4000\" b=\"1\"><a:solidFill><a:srgbClr val=\"${hex[c]}\"/></a:solidFill></a:rPr><a:t>MMMMMM</a:t></a:r></a:p>" } +
            "</p:txBody></p:sp>"

    private fun xfrm(x: Int, y: Int, w: Int, h: Int) =
        "<a:xfrm><a:off x=\"${W / 100 * x}\" y=\"${H / 100 * y}\"/><a:ext cx=\"${W / 100 * w}\" cy=\"${H / 100 * h}\"/></a:xfrm>"

    fun target(id: Int, para: Int? = null) = "<p:tgtEl><p:spTgt spid=\"$id\"" +
        (if (para == null) "/>" else "><p:txEl><p:pRg st=\"$para\" end=\"$para\"/></p:txEl></p:spTgt>") + "</p:tgtEl>"

    /** One effect: its preset, when it starts, and its behaviours ([body]) as PowerPoint writes them. */
    class Fx(val id: Int, val cls: String, val preset: Int, val sub: Int, val start: String, val delay: Int = 0, val para: Int? = null, val attrs: String = "", val each: String = "", val body: String)

    private fun visible(t: String, to: String, at: Int) = "<p:set><p:cBhvr><p:cTn id=\"0\" dur=\"1\" fill=\"hold\"><p:stCondLst><p:cond delay=\"$at\"/></p:stCondLst></p:cTn>$t" +
        "<p:attrNameLst><p:attrName>style.visibility</p:attrName></p:attrNameLst></p:cBhvr><p:to><p:strVal val=\"$to\"/></p:to></p:set>"
    private fun filter(t: String, dir: String, f: String, ms: Int) = "<p:animEffect transition=\"$dir\" filter=\"$f\"><p:cBhvr><p:cTn id=\"0\" dur=\"$ms\"/>$t</p:cBhvr></p:animEffect>"
    private fun move(t: String, attr: String, from: String, to: String, ms: Int) = "<p:anim calcmode=\"lin\" valueType=\"num\"><p:cBhvr additive=\"base\"><p:cTn id=\"0\" dur=\"$ms\" fill=\"hold\"/>$t" +
        "<p:attrNameLst><p:attrName>$attr</p:attrName></p:attrNameLst></p:cBhvr><p:tavLst><p:tav tm=\"0\"><p:val><p:strVal val=\"$from\"/></p:val></p:tav><p:tav tm=\"100000\"><p:val><p:strVal val=\"$to\"/></p:val></p:tav></p:tavLst></p:anim>"

    fun fadeIn(id: Int, start: String = "clickEffect", ms: Int = 500, delay: Int = 0, para: Int? = null) =
        Fx(id, "entr", 10, 0, start, delay, para, body = visible(target(id, para), "visible", 0) + filter(target(id, para), "in", "fade", ms))
    fun appear(id: Int, start: String = "clickEffect", delay: Int = 0, para: Int? = null) = Fx(id, "entr", 1, 0, start, delay, para, body = visible(target(id, para), "visible", 0))
    fun fadeOut(id: Int, start: String = "clickEffect", ms: Int = 500) = Fx(id, "exit", 10, 0, start, body = filter(target(id), "out", "fade", ms) + visible(target(id), "hidden", ms - 1))
    /** Fly In from the left (preset sub-type 8). */
    fun flyInLeft(id: Int, start: String = "clickEffect", ms: Int = 1000) = Fx(id, "entr", 2, 8, start,
        body = visible(target(id), "visible", 0) + move(target(id), "ppt_x", "0-#ppt_w/2", "#ppt_x", ms) + move(target(id), "ppt_y", "#ppt_y", "#ppt_y", ms))
    fun wipeLeft(id: Int, ms: Int = 1000) = Fx(id, "entr", 22, 8, "clickEffect", body = visible(target(id), "visible", 0) + filter(target(id), "in", "wipe(left)", ms))
    fun grow(id: Int, percent: Int, start: String = "clickEffect", ms: Int = 1000, attrs: String = "") = Fx(id, "emph", 6, 0, start, attrs = attrs,
        body = "<p:animScale><p:cBhvr><p:cTn id=\"0\" dur=\"$ms\" fill=\"hold\"/>${target(id)}</p:cBhvr><p:by x=\"${percent * 1000}\" y=\"${percent * 1000}\"/></p:animScale>")
    fun path(id: Int, path: String, start: String = "clickEffect", ms: Int = 1000) = Fx(id, "path", 63, 0, start,
        body = "<p:animMotion origin=\"layout\" path=\"$path\" pathEditMode=\"relative\" ptsTypes=\"\"><p:cBhvr><p:cTn id=\"0\" dur=\"$ms\" fill=\"hold\"/>${target(id)}" +
            "<p:attrNameLst><p:attrName>ppt_x</p:attrName><p:attrName>ppt_y</p:attrName></p:attrNameLst></p:cBhvr></p:animMotion>")

    /** [f] letter by letter ("lt") or word by word ("wd"), each [gap] ms after the one before it. */
    fun each(f: Fx, type: String, gap: Int) = Fx(f.id, f.cls, f.preset, f.sub, f.start, f.delay, f.para, f.attrs, "<p:iterate type=\"$type\"><p:tmAbs val=\"$gap\"/></p:iterate>", f.body)

    /**
     * The timing of a slide: a new click for each clickEffect, a new inner group for each afterEffect. [taps]: the effects that start with
     * a tap on a shape, by its id.
     */
    fun timing(fx: List<Fx>, taps: Map<Int, List<Fx>> = emptyMap()): String {
        if (fx.isEmpty() && taps.isEmpty()) return ""
        var id = 2
        val more = taps.entries.joinToString("") { (on, list) ->
            val cond = "<p:cond evt=\"onClick\" delay=\"0\"><p:tgtEl><p:spTgt spid=\"$on\"/></p:tgtEl></p:cond>"
            id += 100
            "<p:seq concurrent=\"1\" nextAc=\"seek\"><p:cTn id=\"$id\" restart=\"whenNotActive\" fill=\"hold\" evtFilter=\"cancelBubble\" nodeType=\"interactiveSeq\"><p:stCondLst>$cond</p:stCondLst>" +
                "<p:endSync evt=\"end\" delay=\"0\"><p:rtn val=\"all\"/></p:endSync><p:childTnLst>${clicks(list, id, "0")}</p:childTnLst></p:cTn><p:nextCondLst>$cond</p:nextCondLst></p:seq>"
        }
        return "<p:timing><p:tnLst><p:par><p:cTn id=\"1\" dur=\"indefinite\" restart=\"never\" nodeType=\"tmRoot\"><p:childTnLst><p:seq concurrent=\"1\" nextAc=\"seek\">" +
            "<p:cTn id=\"2\" dur=\"indefinite\" nodeType=\"mainSeq\"><p:childTnLst>${clicks(fx, 2, "indefinite")}</p:childTnLst></p:cTn>" +
            "<p:prevCondLst><p:cond evt=\"onPrev\" delay=\"0\"><p:tgtEl><p:sldTgt/></p:tgtEl></p:cond></p:prevCondLst>" +
            "<p:nextCondLst><p:cond evt=\"onNext\" delay=\"0\"><p:tgtEl><p:sldTgt/></p:tgtEl></p:cond></p:nextCondLst></p:seq>$more</p:childTnLst></p:cTn></p:par></p:tnLst></p:timing>"
    }

    private fun clicks(fx: List<Fx>, first: Int, wait: String): String {
        val clicks = ArrayList<ArrayList<ArrayList<Fx>>>()
        for (f in fx) when {
            f.start == "clickEffect" || clicks.isEmpty() -> clicks += arrayListOf(arrayListOf(f))
            f.start == "afterEffect" -> clicks.last() += arrayListOf(f)
            else -> clicks.last().last() += f
        }
        var id = first
        fun par(cond: String, attrs: String, inner: String, each: String = "") = "<p:par><p:cTn id=\"${++id}\"$attrs fill=\"hold\"><p:stCondLst>$cond</p:stCondLst>$each<p:childTnLst>$inner</p:childTnLst></p:cTn></p:par>"
        return clicks.joinToString("") { c ->
            val open = if (c[0][0].start == "clickEffect") "" else "<p:cond evt=\"onBegin\" delay=\"0\"><p:tn val=\"2\"/></p:cond>"
            par("<p:cond delay=\"$wait\"/>$open", "", c.joinToString("") { g ->
                par("<p:cond delay=\"0\"/>", "", g.joinToString("") { f ->
                    par("<p:cond delay=\"${f.delay}\"/>", " presetID=\"${f.preset}\" presetClass=\"${f.cls}\" presetSubtype=\"${f.sub}\" grpId=\"0\" nodeType=\"${f.start}\"${f.attrs}", f.body, f.each)
                })
            })
        }
    }

    /** A slide with a plain background: its shapes, its animations and the transition into it. */
    fun slide(shapes: String, fx: List<Fx> = emptyList(), transition: String = "", bg: String = "FFFFFF", taps: Map<Int, List<Fx>> = emptyMap()) =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:sld xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
            "xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" showMasterSp=\"0\">" +
            "<p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val=\"$bg\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>$shapes</p:spTree></p:cSld>" +
            "<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr>$transition${timing(fx, taps)}</p:sld>"

    /** The launch deck of the corpus with these slides in place of its first ones, read as the app reads a file. */
    fun deck(vararg slides: String, w: Int = W, h: Int = H): Deck {
        val f = File(javaClass.classLoader!!.getResource("corpus/launch.pptx")!!.toURI())
        val z = LinkedHashMap(f.inputStream().use { readZip(it) })
        slides.forEachIndexed { i, s -> z["ppt/slides/slide${i + 1}.xml"] = s.toByteArray() }
        val size = Regex("<p:sldSz[^>]*/>")
        z["ppt/presentation.xml"] = z["ppt/presentation.xml"]!!.decodeToString().replace(size, "<p:sldSz cx=\"$w\" cy=\"$h\"/>").toByteArray()
        val d = PptxDoc(z).deck()
        return Deck(d.slides.take(slides.size), d.wPt, d.hPt)
    }

    /** Where [colour] is in the picture (null: nowhere) and its strength. */
    class Seen(val at: Rect?, val strength: Float) { override fun toString() = "$at strength %.2f".format(strength) }
    fun look(b: Bitmap, colour: Int): Seen {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var bo = -1; var most = 0
        for (y in 0 until b.height) for (x in 0 until b.width) {
            val p = px[y * b.width + x]
            val c = intArrayOf(p shr 16 and 255, p shr 8 and 255, p and 255)
            val over = c[colour] - maxOf(c[(colour + 1) % 3], c[(colour + 2) % 3])
            if (over > 12) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bo) bo = y; if (over > most) most = over }
        }
        return Seen(if (r < 0) null else Rect(l, t, r + 1, bo + 1), most / 255f)
    }
}
