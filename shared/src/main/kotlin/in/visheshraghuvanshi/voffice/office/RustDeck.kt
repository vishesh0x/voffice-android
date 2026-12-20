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
import documents.core.DeckObject
import documents.core.DeckPicture
import documents.core.DeckSeries
import documents.core.DeckShape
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

    private fun DeckLine.kotlin() = SLine(
        text, sizePt, bold, bullet, color, refId?.let { Node("a:p", mapOf("data-ref" to it.toString())) },
        italic, align, level, bulletChar, underline, prefix, font, spacing,
    )

    // The Kotlin model does not hold space before and after a paragraph yet: -1 is "not given", as for a new line.
    private fun SLine.native() = DeckLine(
        text, sizePt, bold, bullet, color, refId(), italic, align, level, bulletChar, underline, prefix, font, spacing,
        spaceBefore = -1f, spaceAfter = -1f,
    )

    fun SLine.refId(): Long? = ref?.attr("data-ref")?.toLongOrNull()

    fun DeckChart.kotlin() = SChart(kind, categories, series.map { it.name to it.values }, title)
    private fun SChart.native() = DeckChart(kind, categories, series.map { DeckSeries(it.first, it.second) }, title)
    fun DeckMedia.kotlin() = SMedia(kind, mime, bytes, poster?.kotlin(), name)
    private fun SMedia.native() = DeckMedia(kind, mime, bytes, poster?.native(), name)
    fun DeckCrop.kotlin() = SCrop(left, top, right, bottom)
    fun SCrop.native() = DeckCrop(left, top, right, bottom)
    fun DeckConnector.kotlin() = SConnector(startId, startSide, endId, endSide)
    private fun SConnector.native() = DeckConnector(startId, startSide, endId, endSide)

    private fun DeckShape.kotlin(): SShape {
        val s = SShape(
            x, y, w, h, lines.map { it.kotlin() }, fill, image?.kotlin(), center, geom, anchor, line,
            table?.rows, chart?.kotlin(), rotation, table?.fills?.ifEmpty { null }, look,
        )
        s.key = key; s.build = build; s.effect = effect; s.flipH = flipH; s.flipV = flipV; s.adj = adj
        s.head = head; s.tail = tail; s.lineW = lineW; s.name = name; s.link = link; s.media = media?.kotlin()
        s.altText = altText; s.crop = crop?.kotlin(); s.connector = connector?.kotlin()
        return s
    }

    private fun SShape.native() = DeckShape(
        x, y, w, h, lines.map { it.native() }, fill, image?.native(), center, geom, anchor, line,
        table?.let { DeckTable(it, tableFill ?: emptyList()) }, chart?.native(), rotation, look,
        key, build, effect, flipH, flipV, adj, head, tail, lineW, name, link, media?.native(),
        altText, crop?.native(), connector?.native(),
        // Not in the Kotlin model yet: the core's defaults for a new shape (opaque, fit not known, default insets, wrap).
        opacity = 1f, textFit = -1, insets = emptyList(), wrap = true,
    )

    fun DeckObject.kotlin() = SObject(
        id, kind, x, y, w, h, color, aspect, outline, rotation, fromFile, label, flipH, flipV, head, tail,
        link, media?.kotlin(), altText, crop?.kotlin(), connector?.kotlin(),
    )

    fun SlideDeck.kotlin() = Deck(
        slides.map { SlideM(it.shapes.map { sh -> sh.kotlin() }, it.bg, it.notes, it.transition, it.hidden, fx = it.fx, anims = it.anims) },
        wPt, hPt,
    )

    fun Deck.native() = SlideDeck(
        slides.map { s ->
            documents.core.DeckSlide(s.shapes.map { it.native() }, s.bg, s.notes, s.transition, s.hidden, s.fx, s.anims)
        },
        wPt, hPt,
    )

    fun LineFmt.native() = DeckLineFmt(bold, italic, underline, sizePt, color, align, font, list, level, spacing)
    fun series(s: List<Pair<String, List<Double>>>) = s.map { DeckSeries(it.first, it.second) }
}

/** A [DeckDoc] whose package lives in the Rust core; every call delegates to the [handle]. */
abstract class RustDeckDoc(private val handle: DeckHandle) : DeckDoc {
    // Observable, as the Kotlin codecs' version was: the editor reads it in composition
    // (remember(doc, doc.version) { doc.deck() }), so a plain getter left the UI showing
    // the pre-edit deck whenever no other state happened to change.
    private var versionState by mutableIntStateOf(handle.version())
    override val version: Int get() = versionState

    /** Runs a mutation, then publishes the core's new version so the UI recomposes. */
    private fun <T> mut(block: () -> T): T {
        val r = block()
        versionState = handle.version()
        return r
    }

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

    override fun deck(): Deck = with(RustDeck) { handle.deck().kotlin() }
    override fun setText(line: SLine, text: String) { mut { with(RustDeck) { line.refId() }?.let { handle.setText(it, text) } } }
    override fun move(i: Int, to: Int) = mut { handle.moveSlide(i, to) }
    override fun delete(i: Int) = mut { handle.delete(i) }
    override fun duplicate(i: Int) = mut { handle.duplicate(i) }
    override fun write(out: OutputStream) { out.write(handle.write()) }

    override fun objects(slide: Int): List<SObject> = with(RustDeck) { handle.objects(slide).map { it.kotlin() } }
    override fun addPicture(slide: Int, img: ImageBlock): Boolean = mut { with(RustDeck) { handle.addPicture(slide, img.native()) } }
    override fun addShape(slide: Int, kind: String, color: Int): Boolean = mut { handle.addShape(slide, kind, color) }
    override fun updateObject(slide: Int, id: Int, x: Float, y: Float, w: Float, h: Float, color: Int?) =
        mut { handle.updateObject(slide, id, x, y, w, h, color) }
    override fun removeObject(slide: Int, id: Int) = mut { handle.removeObject(slide, id) }
    override fun addSlide(after: Int, layout: Int, texts: List<String>): Boolean = mut { handle.addSlide(after, layout, texts) }
    override fun addTextBox(slide: Int, text: String): Boolean = mut { handle.addTextBox(slide, text) }
    override fun formatLine(line: SLine, f: LineFmt) {
        val ref = with(RustDeck) { line.refId() } ?: return
        mut { handle.formatLine(ref, with(RustDeck) { f.native() }) }
    }
    override fun setBackground(slide: Int, color: Int?) = mut { handle.setBackground(slide, color) }
    override fun setNotes(slide: Int, text: String) = mut { handle.setNotes(slide, text) }
    override fun reorderObject(slide: Int, id: Int, forward: Boolean) = mut { handle.reorderObject(slide, id, forward) }
    override fun duplicateObject(slide: Int, id: Int): Int? = mut { handle.duplicateObject(slide, id) }
    override fun setFill(slide: Int, id: Int, color: Int?) = mut { handle.setFill(slide, id, color) }
    override fun setOutline(slide: Int, id: Int, color: Int?, widthPt: Float) = mut { handle.setOutline(slide, id, color, widthPt) }
    override fun setRotation(slide: Int, id: Int, degrees: Float) = mut { handle.setRotation(slide, id, degrees) }
    override fun setTransition(slide: Int, kind: Int) = mut { handle.setTransition(slide, kind) }
    override fun setBuilds(slide: Int, keys: List<Int>, effects: List<Int>) = mut { handle.setBuilds(slide, keys, effects) }
    override fun setTransitionFx(slide: Int, t: documents.core.SlideTransition) = mut { handle.setTransitionFx(slide, t) }
    override fun setAnims(slide: Int, anims: List<documents.core.SlideAnim>) = mut { handle.setAnims(slide, anims) }
    override fun setHidden(slide: Int, hidden: Boolean) = mut { handle.setHidden(slide, hidden) }
    override fun setSlideNumbers(on: Boolean) = mut { handle.setSlideNumbers(on) }
    override fun addTable(slide: Int, rows: Int, cols: Int): Int? = mut { handle.addTable(slide, rows, cols) }
    override fun tableCells(slide: Int, id: Int): List<List<String>>? = handle.tableCells(slide, id)
    override fun setTable(slide: Int, id: Int, cells: List<List<String>>): Boolean = mut { handle.setTable(slide, id, cells) }
    override fun tableHasMergedCells(slide: Int, id: Int): Boolean = handle.tableHasMergedCells(slide, id)
    override fun linkOf(slide: Int, id: Int): String? = handle.linkOf(slide, id)
    override fun setLink(slide: Int, id: Int, url: String?) = mut { handle.setLink(slide, id, url) }
    override fun addChart(slide: Int, kind: Int, categories: List<String>, series: List<Pair<String, List<Double>>>, title: String): Int? =
        mut { handle.addChart(slide, kind, categories, RustDeck.series(series), title) }
    override fun addLine(slide: Int, kind: String, color: Int, head: Int, tail: Int): Int? = mut { handle.addLine(slide, kind, color, head, tail) }
    override fun setLineEnds(slide: Int, id: Int, head: Int, tail: Int) = mut { handle.setLineEnds(slide, id, head, tail) }
    override fun flipObject(slide: Int, id: Int, horizontal: Boolean) = mut { handle.flipObject(slide, id, horizontal) }
    override fun orderObjects(slide: Int, ids: List<Int>, how: Int) = mut { handle.orderObjects(slide, ids, how) }
    override fun groupObjects(slide: Int, ids: List<Int>): Int? = mut { handle.groupObjects(slide, ids) }
    override fun ungroupObject(slide: Int, id: Int): List<Int> = mut { handle.ungroupObject(slide, id) }
    override fun shapeStyle(slide: Int, id: Int): documents.core.SlideShapeStyle? = handle.shapeStyle(slide, id)
    override fun setShapeStyle(slide: Int, id: Int, style: documents.core.SlideShapeStyle) = mut { handle.setShapeStyle(slide, id, style) }
    override fun setBackgroundFill(slide: Int, fill: documents.core.SlideFill?) = mut { handle.setBackgroundFill(slide, fill) }
    override fun setBackgroundPicture(slide: Int, img: ImageBlock): Boolean =
        mut { with(RustDeck) { handle.setBackgroundPicture(slide, img.native()) } }
    override fun applyBackgroundToAll(from: Int) = mut { handle.applyBackgroundToAll(from) }
    override fun theme(): documents.core.SlideTheme? = handle.theme()
    override fun applyTheme(theme: documents.core.SlideTheme) = mut { handle.applyTheme(theme) }
    override fun setSlideSize(wPt: Float, hPt: Float, fit: Int) = mut { handle.setSlideSize(wPt, hPt, fit) }
    override fun addMedia(slide: Int, bytes: ByteArray, mime: String, kind: Int, poster: ImageBlock?, name: String): Int? =
        mut { with(RustDeck) { handle.addMedia(slide, bytes, mime, kind, poster?.native(), name) } }
    override fun mediaOf(slide: Int, id: Int): SMedia? = with(RustDeck) { handle.mediaOf(slide, id)?.kotlin() }
    override fun connectShapes(slide: Int, startId: Int, endId: Int, startSide: Int, endSide: Int, color: Int, kind: String): Int? =
        mut { handle.connectShapes(slide, startId, endId, startSide, endSide, color, kind) }
    override fun connectorOf(slide: Int, id: Int): SConnector? = with(RustDeck) { handle.connectorOf(slide, id)?.kotlin() }
    override fun setConnectorEnds(slide: Int, id: Int, startId: Int?, startSide: Int, endId: Int?, endSide: Int): Boolean =
        mut { handle.setConnectorEnds(slide, id, startId, startSide, endId, endSide) }
    override fun altTextOf(slide: Int, id: Int): String? = handle.altTextOf(slide, id)
    override fun setAltText(slide: Int, id: Int, text: String?) = mut { handle.setAltText(slide, id, text) }
    override fun cropOf(slide: Int, id: Int): SCrop? = with(RustDeck) { handle.cropOf(slide, id)?.kotlin() }
    override fun setCrop(slide: Int, id: Int, crop: SCrop?): Boolean = mut { with(RustDeck) { handle.setCrop(slide, id, crop?.native()) } }
    override fun replacePicture(slide: Int, id: Int, img: ImageBlock): Boolean =
        mut { with(RustDeck) { handle.replacePicture(slide, id, img.native()) } }
    override fun chartOf(slide: Int, id: Int): SChart? = with(RustDeck) { handle.chartOf(slide, id)?.kotlin() }
    override fun updateChart(slide: Int, id: Int, categories: List<String>, series: List<Pair<String, List<Double>>>, title: String): Boolean =
        mut { handle.updateChart(slide, id, categories, RustDeck.series(series), title) }
    override fun changeLayout(slide: Int, layout: Int): Boolean = mut { handle.changeLayout(slide, layout) }
    override fun mergeTableCells(slide: Int, id: Int, r1: Int, c1: Int, r2: Int, c2: Int): Boolean =
        mut { handle.mergeTableCells(slide, id, r1, c1, r2, c2) }
    override fun splitTableCell(slide: Int, id: Int, row: Int, col: Int): Boolean = mut { handle.splitTableCell(slide, id, row, col) }
    override fun tableStyleOf(slide: Int, id: Int): String? = handle.tableStyleOf(slide, id)
    override fun setTableStyle(slide: Int, id: Int, style: String): Boolean = mut { handle.setTableStyle(slide, id, style) }
}

/** Opens a Rust deck editor, turning the core's error into the [IOException] the Kotlin codecs threw. */
internal fun deckHandle(open: () -> DeckHandle): DeckHandle =
    try {
        open()
    } catch (e: documents.core.CoreException) {
        throw IOException(e.message, e)
    }
