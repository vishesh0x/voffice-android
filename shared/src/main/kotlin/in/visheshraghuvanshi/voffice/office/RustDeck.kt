package `in`.visheshraghuvanshi.voffice.office

import documents.core.DeckChart
import documents.core.DeckConnector
import documents.core.DeckCrop
import documents.core.DeckEntry
import documents.core.DeckHandle
import documents.core.DeckImage
import documents.core.DeckLine
import documents.core.DeckLineFmt
import documents.core.DeckMedia
import documents.core.DeckMoment
import documents.core.DeckObject
import documents.core.DeckPara
import documents.core.DeckPicture
import documents.core.DeckRun
import documents.core.DeckSeries
import documents.core.DeckShape
import documents.core.DeckSlide
import documents.core.DeckCell
import documents.core.DeckCellAt
import documents.core.DeckGrid
import documents.core.DeckTable
import documents.core.SlideDeck
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.io.OutputStream

/**
 * Glue to the Rust slide codecs (rust/core/src/slides/pptx.rs and odp.rs): a package is opened by Rust as a
 * [DeckHandle] and edited in place there; this copies the plain records it returns into the [Deck] model the app
 * draws, and the model back when a deck is written from scratch. A line's editable paragraph is named by the
 * `data-ref` attribute of its [SLine.ref] node (the app only checks the reference for null).
 */
internal object RustDeck {
    fun entries(z: Map<String, ByteArray>): List<DeckEntry> = z.map { (name, bytes) -> DeckEntry(name, bytes) }

    private fun DeckPicture.kotlin() = Picture(bytes, width, height)
    private fun Picture.native() = DeckPicture(bytes, width, height)
    fun ImageBlock.native() = DeckImage(bytes, ext, wPx, hPx)

    fun DeckLine.kotlin() = SLine(
        text, sizePt, bold, bullet, color, refId?.let { Node("a:p", mapOf("data-ref" to it.toString())) },
        italic, align, level, bulletChar, underline, prefix, font, spacing, spaceBefore, spaceAfter,
        runs.map { SRun(it.end, it.sizePt, it.bold, it.italic, it.underline, it.color, it.font, it.caps, it.rise, it.strike, it.letterPt, it.back, it.link) }, list, at,
        para?.let { SPara(it.margin, it.indent, it.endMargin, it.rtl, it.linePt, it.even, it.justify, it.markColor, it.markSize) },
    )

    private fun SLine.native() = DeckLine(
        text, sizePt, bold, bullet, color, refId(), italic, align, level, bulletChar, underline, prefix, font, spacing, spaceBefore, spaceAfter,
        runs.map { DeckRun(it.end, it.sizePt, it.bold, it.italic, it.underline, it.color, it.font, it.caps, it.rise, it.strike, it.letterPt, it.back, it.link) }, list, at,
        para?.let { DeckPara(it.margin, it.indent, it.endMargin, it.rtl, it.linePt, it.even, it.justify, it.markColor, it.markSize) },
    )

    fun SLine.refId(): Long? = ref?.attr("data-ref")?.toLongOrNull()

    fun DeckChart.kotlin() = SChart(kind, categories, series.map { it.name to it.values }, title, art)
    private fun SChart.native() = DeckChart(kind, categories, series.map { DeckSeries(it.first, it.second) }, title)
    fun DeckMedia.kotlin() = SMedia(kind, mime, bytes, poster?.kotlin(), name)
    private fun SMedia.native() = DeckMedia(kind, mime, bytes, poster?.native(), name)
    fun DeckCrop.kotlin() = SCrop(left, top, right, bottom)
    fun SCrop.native() = DeckCrop(left, top, right, bottom)
    fun DeckConnector.kotlin() = SConnector(startId, startSide, endId, endSide)
    private fun SConnector.native() = DeckConnector(startId, startSide, endId, endSide)

    /** [known]: pictures that are read already. A picture with the same bytes stays the same object, so it is not decoded again. */
    fun DeckShape.kotlin(known: List<Picture> = emptyList()): SShape {
        val s = SShape(
            x, y, w, h, lines.map { it.kotlin() }, fill, image?.let { i -> known.firstOrNull { it.width == i.width && it.height == i.height && it.bytes.contentEquals(i.bytes) } ?: i.kotlin() }, center, geom, anchor, line,
            table?.rows, chart?.kotlin(), rotation, table?.fills?.ifEmpty { null }, look,
        )
        s.key = key; s.build = build; s.effect = effect; s.flipH = flipH; s.flipV = flipV; s.adj = adj
        s.head = head; s.tail = tail; s.lineW = lineW; s.name = name; s.link = link; s.media = media?.kotlin()
        s.altText = altText; s.crop = crop?.kotlin(); s.connector = connector?.kotlin()
        s.opacity = opacity; s.textFit = textFit; s.insets = insets; s.wrap = wrap
        s.textTurn = textTurn; s.blockCenter = blockCenter; s.place = place; s.prompt = prompt
        s.tile = tile; s.recolor = recolor; s.textBox = textBox
        s.grid = table?.grid?.kotlin()
        return s
    }

    private fun DeckGrid.kotlin() = SGrid(cols, rows, cells.map { r -> r.map { SCell(it.lines.map { l -> l.kotlin() }, it.fill, it.image?.kotlin(), it.edges, it.insets, it.anchor, it.textTurn, it.cols, it.rows) } }, rtl, back)
    private fun SGrid.native() = DeckGrid(cols, rows, cells.map { r -> r.map { DeckCell(it.lines.map { l -> l.native() }, it.fill, it.image?.native(), it.edges, it.insets, it.anchor, it.textTurn, it.cols, it.rows) } }, rtl, back)
    fun SCellAt.native() = DeckCellAt(row, col)
    fun DeckCellAt.kotlin() = SCellAt(row, col)

    private fun SShape.native() = DeckShape(
        x, y, w, h, lines.map { it.native() }, fill, image?.native(), center, geom, anchor, line,
        table?.let { DeckTable(it, tableFill ?: emptyList(), grid?.native()) }, chart?.native(), rotation, look,
        key, build, effect, flipH, flipV, adj, head, tail, lineW, name, link, media?.native(),
        altText, crop?.native(), connector?.native(), opacity, textFit, insets, wrap,
        textTurn, blockCenter, place, prompt, tile, recolor, textBox,
    )

    fun DeckObject.kotlin() = SObject(
        id, kind, x, y, w, h, color, aspect, outline, rotation, fromFile, label, flipH, flipV, head, tail,
        link, media?.kotlin(), altText, crop?.kotlin(), connector?.kotlin(), key,
    )

    fun SlideDeck.kotlin() = Deck(
        slides.map { it.kotlin() },
        wPt, hPt,
    )
    fun DeckSlide.kotlin(known: List<Picture> = emptyList()) = SlideM(shapes.map { sh -> sh.kotlin(known) }, bg, notes, transition, hidden, fx = fx, anims = anims)

    fun Deck.native() = SlideDeck(
        slides.map { s ->
            DeckSlide(s.shapes.map { it.native() }, s.bg, s.notes, s.transition, s.hidden, s.fx, s.anims)
        },
        wPt, hPt,
    )

    fun LineFmt.native() = DeckLineFmt(bold, italic, underline, sizePt, color, align, font, list, level, spacing)
    fun series(s: List<Pair<String, List<Double>>>) = s.map { DeckSeries(it.first, it.second) }
}

/** A [DeckDoc] whose package lives in the Rust core; every call delegates to the [handle]. */
abstract class RustDeckDoc(private val handle: DeckHandle) : DeckDoc {
    // Each paragraph of the file is a line, also an empty one, and the empty places of the layouts are there to fill.
    init { handle.setExact(true) }

    // Observable, as the Kotlin codecs' version was: the editor reads it in composition
    // (remember(doc, doc.version) { doc.deck() }), so a plain getter left the UI showing
    // the pre-edit deck whenever no other state happened to change.
    private var versionState by mutableIntStateOf(handle.version())
    private var seen = versionState
    override val version: Int get() = versionState

    /** The slides as they were read last, and those that changed since (null: all of them). */
    private var read: Deck? = null
    private val stale = HashSet<Int>()

    /**
     * Runs a mutation, then publishes a new version so the UI recomposes. With [slide], only that slide is read again: the
     * others stay the same objects, so their pictures are not drawn again.
     */
    private fun <T> mut(slide: Int? = null, block: () -> T): T {
        val r = block()
        if (handle.version() != seen) {
            seen = handle.version()
            if (slide != null) stale += slide else read = null
            versionState++   // its own count: an undo goes back to a version that was seen before
        }
        return r
    }

    /** The slide of a line of text. */
    private fun slideOf(line: SLine): Int? = read?.slides?.indexOfFirst { s -> s.shapes.any { sh -> sh.lines.any { it === line } } }?.takeIf { it >= 0 }

    override val changed: Boolean get() = handle.changed()
    private val caps get() = handle.caps()
    override val supportsObjects: Boolean get() = caps.supportsObjects
    override val editsAllObjects: Boolean get() = caps.editsAllObjects
    override val supportsRotation: Boolean get() = caps.supportsRotation
    override val supportsBuilds: Boolean get() = caps.supportsBuilds
    override val hasSlideNumbers: Boolean get() = caps.hasSlideNumbers
    override val supportsTables: Boolean get() = caps.supportsTables
    override val supportsLinks: Boolean get() = caps.supportsLinks
    override val supportsCharts: Boolean get() = caps.supportsCharts
    override val supportsFlip: Boolean get() = caps.supportsFlip
    override val supportsGroups: Boolean get() = caps.supportsGroups
    override val supportsStyles: Boolean get() = caps.supportsStyles
    override val supportsMedia: Boolean get() = caps.supportsMedia
    override val supportsConnectors: Boolean get() = caps.supportsConnectors
    override val supportsChartEdit: Boolean get() = caps.supportsChartEdit
    override val supportsLayoutChange: Boolean get() = caps.supportsLayoutChange

    override fun deck(): Deck = with(RustDeck) {
        val old = read
        val now = when {
            old == null || stale.any { it !in old.slides.indices } -> handle.deck().kotlin()
            stale.isEmpty() -> old
            else -> Deck(old.slides.mapIndexed { i, s -> if (i in stale) handle.slide(i)?.kotlin(s.shapes.mapNotNull { it.image }) ?: s else s }, old.wPt, old.hPt)
        }
        stale.clear(); read = now
        now
    }
    override fun setText(line: SLine, text: String) { mut(slideOf(line)) { with(RustDeck) { line.refId() }?.let { handle.setText(it, text) } } }
    override fun replace(hits: List<SHit>, with: String): Int = hits.groupBy { it.slide to it.shape }.entries.sumOf { (at, l) ->
        mut(at.first) { handle.replaceText(at.first, at.second, l.map { it.from }, l.map { it.to }, with) }
    }
    override fun move(i: Int, to: Int) = mut { handle.moveSlide(i, to) }
    override fun delete(i: Int) = mut { handle.delete(i) }
    override fun duplicate(i: Int) = mut { handle.duplicate(i) }
    override fun write(out: OutputStream) { out.write(handle.write()) }

    override fun objects(slide: Int): List<SObject> = with(RustDeck) { handle.objects(slide).map { it.kotlin() } }
    override fun addPicture(slide: Int, img: ImageBlock): Boolean = mut(slide) { with(RustDeck) { handle.addPicture(slide, img.native()) } }
    override fun addShape(slide: Int, kind: String, color: Int): Boolean = mut(slide) { handle.addShape(slide, kind, color) }
    override fun updateObject(slide: Int, id: Int, x: Float, y: Float, w: Float, h: Float, color: Int?) =
        mut(slide) { handle.updateObject(slide, id, x, y, w, h, color) }
    override fun removeObject(slide: Int, id: Int) = mut(slide) { handle.removeObject(slide, id) }
    override fun addSlide(after: Int, layout: Int, texts: List<String>): Boolean = mut { handle.addSlide(after, layout, texts) }
    override fun addTextBox(slide: Int, text: String): Boolean = mut(slide) { handle.addTextBox(slide, text) }
    override fun formatLine(line: SLine, f: LineFmt) {
        val ref = with(RustDeck) { line.refId() } ?: return
        mut(slideOf(line)) { handle.formatLine(ref, with(RustDeck) { f.native() }) }
    }
    override fun setBackground(slide: Int, color: Int?) = mut(slide) { handle.setBackground(slide, color) }
    override fun setNotes(slide: Int, text: String) = mut(slide) { handle.setNotes(slide, text) }
    override fun comments(slide: Int): List<documents.core.DeckComment> = handle.comments(slide)
    override fun putComment(slide: Int, c: documents.core.DeckComment): String? = mut(slide) { handle.putComment(slide, c) }
    override fun removeComment(slide: Int, id: String) { mut(slide) { handle.removeComment(slide, id) } }
    override fun commentStates(slide: Int): Boolean = handle.commentStates(slide)
    override fun withComments(pptx: ByteArray): ByteArray = handle.withComments(pptx, false)
    override fun reorderObject(slide: Int, id: Int, forward: Boolean) = mut(slide) { handle.reorderObject(slide, id, forward) }
    override fun duplicateObject(slide: Int, id: Int): Int? = mut(slide) { handle.duplicateObject(slide, id) }
    override fun setFill(slide: Int, id: Int, color: Int?) = mut(slide) { handle.setFill(slide, id, color) }
    override fun setOutline(slide: Int, id: Int, color: Int?, widthPt: Float) = mut(slide) { handle.setOutline(slide, id, color, widthPt) }
    override fun setRotation(slide: Int, id: Int, degrees: Float) = mut(slide) { handle.setRotation(slide, id, degrees) }
    override fun setTransition(slide: Int, kind: Int) = mut(slide) { handle.setTransition(slide, kind) }
    override fun setBuilds(slide: Int, keys: List<Int>, effects: List<Int>) = mut(slide) { handle.setBuilds(slide, keys, effects) }
    override fun setTransitionFx(slide: Int, t: documents.core.SlideTransition) = mut(slide) { handle.setTransitionFx(slide, t) }
    override fun setAnims(slide: Int, anims: List<documents.core.SlideAnim>) = mut(slide) { handle.setAnims(slide, anims) }
    override fun setHidden(slide: Int, hidden: Boolean) = mut(slide) { handle.setHidden(slide, hidden) }
    override fun setSlideNumbers(on: Boolean) = mut { handle.setSlideNumbers(on) }
    override fun addTable(slide: Int, rows: Int, cols: Int): Int? = mut(slide) { handle.addTable(slide, rows, cols) }
    override fun tableCells(slide: Int, id: Int): List<List<String>>? = handle.tableCells(slide, id)
    override fun setTable(slide: Int, id: Int, cells: List<List<String>>): Boolean = mut(slide) { handle.setTable(slide, id, cells) }
    override fun tableHasMergedCells(slide: Int, id: Int): Boolean = handle.tableHasMergedCells(slide, id)
    override fun linkOf(slide: Int, id: Int): String? = handle.linkOf(slide, id)
    override fun setLink(slide: Int, id: Int, url: String?) = mut(slide) { handle.setLink(slide, id, url) }
    override fun addChart(slide: Int, kind: Int, categories: List<String>, series: List<Pair<String, List<Double>>>, title: String): Int? =
        mut(slide) { handle.addChart(slide, kind, categories, RustDeck.series(series), title) }
    override fun addLine(slide: Int, kind: String, color: Int, head: Int, tail: Int): Int? = mut(slide) { handle.addLine(slide, kind, color, head, tail) }
    override fun setLineEnds(slide: Int, id: Int, head: Int, tail: Int) = mut(slide) { handle.setLineEnds(slide, id, head, tail) }
    override fun flipObject(slide: Int, id: Int, horizontal: Boolean) = mut(slide) { handle.flipObject(slide, id, horizontal) }
    override fun orderObjects(slide: Int, ids: List<Int>, how: Int) = mut(slide) { handle.orderObjects(slide, ids, how) }
    override fun groupObjects(slide: Int, ids: List<Int>): Int? = mut(slide) { handle.groupObjects(slide, ids) }
    override fun ungroupObject(slide: Int, id: Int): List<Int> = mut(slide) { handle.ungroupObject(slide, id) }
    override fun shapeStyle(slide: Int, id: Int): documents.core.SlideShapeStyle? = handle.shapeStyle(slide, id)
    override fun setShapeStyle(slide: Int, id: Int, style: documents.core.SlideShapeStyle) = mut(slide) { handle.setShapeStyle(slide, id, style) }
    override fun setBackgroundFill(slide: Int, fill: documents.core.SlideFill?) = mut(slide) { handle.setBackgroundFill(slide, fill) }
    override fun setBackgroundPicture(slide: Int, img: ImageBlock): Boolean =
        mut(slide) { with(RustDeck) { handle.setBackgroundPicture(slide, img.native()) } }
    override fun applyBackgroundToAll(from: Int) = mut { handle.applyBackgroundToAll(from) }
    override fun theme(): documents.core.SlideTheme? = handle.theme()
    override fun applyTheme(theme: documents.core.SlideTheme) = mut { handle.applyTheme(theme) }
    override fun setSlideSize(wPt: Float, hPt: Float, fit: Int) = mut { handle.setSlideSize(wPt, hPt, fit) }
    override fun addMedia(slide: Int, bytes: ByteArray, mime: String, kind: Int, poster: ImageBlock?, name: String): Int? =
        mut(slide) { with(RustDeck) { handle.addMedia(slide, bytes, mime, kind, poster?.native(), name) } }
    override fun mediaOf(slide: Int, id: Int): SMedia? = with(RustDeck) { handle.mediaOf(slide, id)?.kotlin() }
    override fun connectShapes(slide: Int, startId: Int, endId: Int, startSide: Int, endSide: Int, color: Int, kind: String): Int? =
        mut(slide) { handle.connectShapes(slide, startId, endId, startSide, endSide, color, kind) }
    override fun connectorOf(slide: Int, id: Int): SConnector? = with(RustDeck) { handle.connectorOf(slide, id)?.kotlin() }
    override fun setConnectorEnds(slide: Int, id: Int, startId: Int?, startSide: Int, endId: Int?, endSide: Int): Boolean =
        mut(slide) { handle.setConnectorEnds(slide, id, startId, startSide, endId, endSide) }
    override fun altTextOf(slide: Int, id: Int): String? = handle.altTextOf(slide, id)
    override fun setAltText(slide: Int, id: Int, text: String?) = mut(slide) { handle.setAltText(slide, id, text) }
    override fun cropOf(slide: Int, id: Int): SCrop? = with(RustDeck) { handle.cropOf(slide, id)?.kotlin() }
    override fun setCrop(slide: Int, id: Int, crop: SCrop?): Boolean = mut(slide) { with(RustDeck) { handle.setCrop(slide, id, crop?.native()) } }
    override fun replacePicture(slide: Int, id: Int, img: ImageBlock): Boolean =
        mut(slide) { with(RustDeck) { handle.replacePicture(slide, id, img.native()) } }
    override fun chartOf(slide: Int, id: Int): SChart? = with(RustDeck) { handle.chartOf(slide, id)?.kotlin() }
    override fun updateChart(slide: Int, id: Int, categories: List<String>, series: List<Pair<String, List<Double>>>, title: String): Boolean =
        mut(slide) { handle.updateChart(slide, id, categories, RustDeck.series(series), title) }
    override fun changeLayout(slide: Int, layout: Int): Boolean = mut(slide) { handle.changeLayout(slide, layout) }
    override fun mergeTableCells(slide: Int, id: Int, r1: Int, c1: Int, r2: Int, c2: Int): Boolean =
        mut(slide) { handle.mergeTableCells(slide, id, r1, c1, r2, c2) }
    override fun splitTableCell(slide: Int, id: Int, row: Int, col: Int): Boolean = mut(slide) { handle.splitTableCell(slide, id, row, col) }
    override fun tableStyleOf(slide: Int, id: Int): String? = handle.tableStyleOf(slide, id)
    override fun addPicture(slide: Int, img: ImageBlock, into: Int?): Int? = mut(slide) { with(RustDeck) { handle.putPicture(slide, img.native(), into) } }
    override fun addTable(slide: Int, rows: Int, cols: Int, into: Int?): Int? = mut(slide) { handle.putTable(slide, rows, cols, into) }
    override fun addChart(slide: Int, kind: Int, categories: List<String>, series: List<Pair<String, List<Double>>>, title: String, into: Int?): Int? =
        mut(slide) { handle.putChart(slide, kind, categories, RustDeck.series(series), title, into) }
    override fun openText(slide: Int, id: Int, x: Float?, y: Float?): Int? = mut(slide) { handle.openText(slide, id, x, y) }
    override fun shape(slide: Int, shape: Int): SShape? = with(RustDeck) { handle.shape(slide, shape)?.kotlin() }
    override fun shapeText(slide: Int, shape: Int): SText = handle.shapeText(slide, shape).let { SText(it.text, it.starts) }
    override fun setShapeText(slide: Int, shape: Int, text: String, caret: Int, was: Int?): Boolean = mut(slide) { handle.setShapeText(slide, shape, text, caret, was) }
    override fun typeText(slide: Int, shape: Int, text: String, caret: Int, was: Int?, cell: SCellAt?): STyped? =
        mut(slide) { with(RustDeck) { handle.typeText(slide, shape, text, caret, was, cell?.native())?.let { STyped(it.shape.kotlin(), it.look?.kotlin()) } } }
    override fun formatShapeText(slide: Int, shape: Int, from: Int, to: Int, f: LineFmt, cell: SCellAt?) = mut(slide) { handle.formatShapeText(slide, shape, from, to, with(RustDeck) { f.native() }, with(RustDeck) { cell?.native() }) }
    override fun lookAt(slide: Int, shape: Int, from: Int, to: Int, cell: SCellAt?): SLine? = with(RustDeck) { handle.lookAt(slide, shape, from, to, cell?.native())?.kotlin() }
    override fun openCell(slide: Int, shape: Int, cell: SCellAt): Boolean = mut(slide) { with(RustDeck) { handle.openCell(slide, shape, cell.native()) } }
    override fun cellAt(slide: Int, shape: Int, heights: List<Float>, x: Float, y: Float): SCellAt? = with(RustDeck) { handle.cellAt(slide, shape, heights, x, y)?.kotlin() }
    override fun nextCell(slide: Int, shape: Int, cell: SCellAt, forward: Boolean): SCellAt? = with(RustDeck) { handle.nextCell(slide, shape, cell.native(), forward)?.kotlin() }
    override fun fitText(slide: Int, shape: Int, wasW: Float, wasH: Float, w: Float, h: Float): Boolean = mut(slide) { handle.fitText(slide, shape, wasW, wasH, w, h) }
    override fun fitRows(slide: Int, shape: Int, heights: List<Float>): Boolean = mut(slide) { handle.fitRows(slide, shape, heights) }
    override fun layouts(): List<SLayout> = handle.ownLayouts().map { l -> SLayout(l.part, l.name, l.boxes.map { SLayoutBox(it.kind, it.x, it.y, it.w, it.h) }) }
    override fun addSlide(after: Int, layout: SLayout): Boolean = mut { handle.addSlideOf(after, layout.part) }
    override fun changeLayout(slide: Int, layout: SLayout): Boolean = mut(slide) { handle.setLayoutOf(slide, layout.part) }
    override fun keep(last: DeckMoment?): DeckMoment = handle.keep(last)
    override fun goBack(to: DeckMoment) { handle.goBack(to); handle.setExact(true); seen = handle.version(); read = null; stale.clear(); versionState++ }
    override fun setTableStyle(slide: Int, id: Int, style: String): Boolean = mut(slide) { handle.setTableStyle(slide, id, style) }
}

/** Opens a Rust deck editor, turning the core's error into the [IOException] the Kotlin codecs threw. */
internal fun deckHandle(open: () -> DeckHandle): DeckHandle =
    try {
        open()
    } catch (e: documents.core.CoreException) {
        throw IOException(e.message, e)
    }
