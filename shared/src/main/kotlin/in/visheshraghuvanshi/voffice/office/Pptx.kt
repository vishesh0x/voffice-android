package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import documents.core.SlideShapeStyle

/**
 * One paragraph of slide text. [align]: -1 follow the shape (centred when [SShape.center]), 0 left, 1 centre, 2 right.
 * [level] is the outline level (indent); [bulletChar] is drawn when [bullet] ("1." style numbers are given as text).
 */
class SLine(val text: String, val sizePt: Float, val bold: Boolean = false, val bullet: Boolean = false, val color: Int? = null, val ref: Node? = null,
            val italic: Boolean = false, val align: Int = -1, val level: Int = 0, val bulletChar: String = "•", val underline: Boolean = false,
            /** A list number drawn before the text ("1. "): part of [text] for drawing, not of the words that editing changes. */
            val prefix: String = "",
            /** The font family named in the file (null: the theme's), and the line spacing as a multiple of single. */
            val font: String? = null, val spacing: Float = 1f,
            /** Space before and after the paragraph in points; -1: the file does not say. */
            val spaceBefore: Float = -1f, val spaceAfter: Float = -1f,
            /** The parts of the words with their own look; empty: all as the fields above say. */
            val runs: List<SRun> = emptyList(),
            /** [Lists]; an empty list item shows no bullet, but has its kind here. */
            val list: Int = Lists.NONE,
            /** Which paragraph of its text this is, with the empty ones counted: the animations of paragraphs name it. */
            val at: Int = 0,
            /** The measures of the paragraph as the file has them; null: placed by its [level]. */
            val para: SPara? = null) {
    /** The words themselves, without a list number. */
    val words: String get() = text.removePrefix(prefix)
    val numbered: Boolean get() = prefix.isNotEmpty()
}
/**
 * A part of the words of a line with its own look. It starts where the one before it ends; [end] counts characters.
 * [caps]: 0 as written, 1 small capitals, 2 capitals. [rise]: raised (above 0) or lowered, in percent of its size.
 */
class SRun(val end: Int, val sizePt: Float, val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false, val color: Int? = null,
           val font: String? = null, val caps: Int = 0, val rise: Int = 0, val strike: Boolean = false, val letterPt: Float = 0f, val back: Int? = null,
           /** Where a tap on the words goes in a show: an address, or a place in the file such as "#3" or "#next". */
           val link: String? = null)
/**
 * The measures of a paragraph, in points: [margin] is the space at the start side, [indent] how much further in (or out, below
 * 0) the first line starts, where a bullet or number stands. [linePt] is the height of each line (0: from the font).
 * [markSize]: above 0 a share of the text, below 0 points.
 */
class SPara(val margin: Float = 0f, val indent: Float = 0f, val endMargin: Float = 0f, val rtl: Boolean = false, val linePt: Float = 0f, val even: Boolean = false,
            val justify: Boolean = false, val markColor: Int? = null, val markSize: Float = 0f)
/** A chart drawn from the values cached in the file. [kind]: 0 column, 1 bar (horizontal), 2 line, 3 pie. */
class SChart(val kind: Int, val categories: List<String>, val series: List<Pair<String, List<Double>>>, val title: String = "", art: documents.core.ChartArt? = null) {
    /** How it looks: as the file says, else the usual look. */
    val art: documents.core.ChartArt by lazy { art ?: documents.core.ChartArt.simple(kind, title, categories, series.map { documents.core.DeckSeries(it.first, it.second) }) }

    /** The last drawing of it, with the size and the colour of its text, because a slide is drawn again and again. */
    @Volatile var drawn: Triple<Pair<Float, Float>, Int, documents.core.MetaPicture>? = null
}
/** Kinds of embedded media on a slide ([SMedia.kind]). */
object MediaKinds { const val AUDIO = 0; const val VIDEO = 1 }
/**
 * Audio or video embedded in a slide: the media [bytes] themselves (mp4, mp3, ...), their [mime] type, and the [poster]
 * picture drawn in its place on the slide (a video's still frame, an audio clip's icon; null when the file has none).
 */
class SMedia(val kind: Int, val mime: String, val bytes: ByteArray, val poster: Picture? = null, val name: String = "") {
    val isVideo: Boolean get() = kind == MediaKinds.VIDEO
}
/** How much of a picture is cropped away on each side, as fractions of the whole picture (0 = nothing cropped). */
data class SCrop(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    val isEmpty: Boolean get() = left <= 0f && top <= 0f && right <= 0f && bottom <= 0f
}
/**
 * What a connector is attached to: the object ids ([SObject.id]) of the shapes at its start and end (null: that end is
 * free), and the side of each it attaches to ([Sides]: 0 top, 1 right, 2 bottom, 3 left, the Rust core's sides).
 */
class SConnector(val startId: Int? = null, val startSide: Int = Sides.RIGHT, val endId: Int? = null, val endSide: Int = Sides.LEFT)
/** The side of a shape a connector attaches to. */
object Sides { const val TOP = 0; const val RIGHT = 1; const val BOTTOM = 2; const val LEFT = 3 }
/** Table styles offered for a slide table ([DeckDoc.setTableStyle]); "none" takes the style off. */
object SlideTableStyles { val ALL = listOf("blue", "orange", "green", "grey", "none") }
/**
 * A shape on a slide, in fractions of the slide. [anchor]: -1 top (middle when [center]), 0 top, 1 middle, 2 bottom.
 * [line] is an outline colour, [table] a grid of cell texts, [chart] a chart.
 */
class SShape(val x: Float, val y: Float, val w: Float, val h: Float, val lines: List<SLine> = emptyList(),
             val fill: Int? = null, val image: Picture? = null, val center: Boolean = false, val geom: String = "rect",
             val anchor: Int = -1, val line: Int? = null, val table: List<List<String>>? = null, val chart: SChart? = null, val rotation: Float = 0f,
             /** Each table cell's own fill, when the file gives one. */
             val tableFill: List<List<Int?>>? = null,
             /** The full look (gradient, transparency, outline width, dash, arrow ends, shadow) when the file gives more than [fill] and [line]. */
             val look: documents.core.SlideShapeStyle? = null) {
    /** Which shape of the slide this is, for [DeckDoc.setBuilds] (null: master / layout artwork, which cannot be animated). */
    var key: Int? = null
    /** The click on which it appears when presenting; 0 = shown from the start. */
    var build: Int = 0
    /** How it comes in on its click ([Effects]). */
    var effect: Int = Effects.FADE
    /** Mirrored left to right / top to bottom (DrawingML flipH / flipV, ODF draw:mirror-*), drawn before [rotation]. */
    var flipH: Boolean = false
    var flipV: Boolean = false
    /** The preset's adjust values in file order (DrawingML a:avLst, 1/100000 units); empty: the defaults. */
    var adj: List<Float> = emptyList()
    /** Line ends of a line or connector: 0 none, 1 triangle, 2 stealth, 3 diamond, 4 oval, 5 arrow. */
    var head: Int = 0
    var tail: Int = 0
    /** Outline width in points (0: the default hairline). */
    var lineW: Float = 0f
    /** The shape's name in the file (p:cNvPr name, draw:name), which Morph matches between slides. */
    var name: String? = null
    /** The hyperlink a click on the shape opens ([DeckDoc.linkOf]), or null. */
    var link: String? = null
    /** Embedded audio/video this shape plays ([DeckDoc.mediaOf]); [image] is then its poster picture. */
    var media: SMedia? = null
    /** Alternative text for screen readers ([DeckDoc.altTextOf]), or null when the file gives none. */
    var altText: String? = null
    /** How the picture is cropped ([DeckDoc.cropOf]); null when it is shown whole. */
    var crop: SCrop? = null
    /** For a connector, the shapes its ends are attached to ([DeckDoc.connectorOf]); null for other shapes. */
    var connector: SConnector? = null
    /** How opaque the shape is drawn, 0 to 1 (a picture's transparency). */
    var opacity: Float = 1f
    /** Text that does not fit: -1 not known (shrunk to fit), 0 runs over the box, 1 already shrunk by the file, 2 the box grows. */
    var textFit: Int = -1
    /** Space between the box and its text in points (left, top, right, bottom); empty: 7.2 and 3.6 pt. */
    var insets: List<Float> = emptyList()
    /** Text wraps at the box's width; false: one line per paragraph. */
    var wrap: Boolean = true
    /** How far the text is turned in its shape, clockwise in degrees. */
    var textTurn: Float = 0f
    /** The text as a block stands in the middle of the width (its lines keep their side). */
    var blockCenter: Boolean = false
    /** The picture repeats over the shape, and its colours change as these say. */
    var tile: documents.core.DeckTile? = null
    var recolor: List<documents.core.DeckRecolor> = emptyList()
    /** The place of the text as shares of the shape (left, top, width, height); empty: that of its outline. */
    var textBox: List<Float> = emptyList()
    /** An empty place of the layout, with what it waits for ("title", "body", "pic", "tbl", ...): only an editor shows it. */
    var place: String? = null
    /** The words of the layout for the empty place; null: the usual ones of the app. */
    var prompt: String? = null
    /** The [table] with its sizes, cells and lines, as the file says it; null: an app made the table and no file has it yet. */
    var grid: SGrid? = null
    /** The place takes a picture, a table or a chart, and no words. */
    val waitsForObject: Boolean get() = place in ObjectPlaces
}
/** Places of a layout that take no words. */
private val ObjectPlaces = setOf("pic", "tbl", "chart", "dgm", "media", "clipArt")
/** A table of a slide: the widths of the columns and the least heights of the rows in points, and the cells of each row, one for each column. */
class SGrid(val cols: List<Float>, val rows: List<Float>, val cells: List<List<SCell>>,
            /** The columns run from right to left, and the fill behind all cells. */
            val rtl: Boolean = false, val back: documents.core.SlideFill? = null) {
    /** The heights of the rows when they are known already: a table that is drawn without the words of its open cell keeps its size. */
    var held: List<Float>? = null
}
/** A cell of an [SGrid]. */
class SCell(val lines: List<SLine>, val fill: documents.core.SlideFill?, val image: Picture?,
            /** The lines at the left, right, top and bottom (null: no line). */
            val edges: List<documents.core.SlideLine?>,
            /** Space between the lines and the text in points: left, top, right, bottom. */
            val insets: List<Float>,
            /** 0 top, 1 middle, 2 bottom. */
            val anchor: Int, val textTurn: Float,
            /** Columns and rows that the cell covers; a cell that another one covers has 0. */
            val cols: Int, val rows: Int)
/** The row and the column of a cell. */
data class SCellAt(val row: Int, val col: Int)
/** A slide layout that the file has itself: [part] names it for the editor, [name] is for the user, [boxes] are for a small picture. */
class SLayout(val part: String, val name: String, val boxes: List<SLayoutBox>)
/** A place of a layout, in fractions of the slide. */
class SLayoutBox(val kind: String, val x: Float, val y: Float, val w: Float, val h: Float)
/** What a typed letter made: the shape, and the look at the caret. */
class STyped(val shape: SShape, val look: SLine?)
/** The text of a shape as one text: "\n" is between two paragraphs, and also a line break inside one. [starts]: where each paragraph starts. */
class SText(val text: String, val starts: List<Int>)

/** Entrance effects for shapes that appear on click, written as PowerPoint's and Impress's own presets so both play them. */
object Effects {
    const val FADE = 0; const val APPEAR = 1; const val FLY_IN = 2; const val ZOOM = 3; const val WIPE = 4
    val ALL = listOf(APPEAR, FADE, FLY_IN, ZOOM, WIPE)
    /** PowerPoint presetID -> effect (Fly In 2, Appear 1, Fade 10, Wipe 22, Zoom 53 / 23 / 21). The mapping is in the Rust core. */
    fun fromPptx(id: Int?): Int = documents.core.effectFromPptx(id)
    fun fromOdf(id: String?): Int = documents.core.effectFromOdf(id)
}
/** A picture or shape added in this app (named "Voffice …" in the file; "Documents …" from earlier versions is recognised too) that can be moved, resized and recoloured. Sizes are fractions of the slide. */
class SObject(val id: Int, val kind: String, val x: Float, val y: Float, val w: Float, val h: Float, val color: Int?, val aspect: Float,
              /** Outline colour (null: none or the theme's), rotation in degrees clockwise, and whether it came from the file (not added here). */
              val outline: Int? = null, val rotation: Float = 0f, val fromFile: Boolean = false, val label: String = "",
              /** Mirrored left to right / top to bottom, and a line's ends ([SShape.head]). */
              val flipH: Boolean = false, val flipV: Boolean = false, val head: Int = 0, val tail: Int = 0,
              /** The hyperlink a click on the object opens ([DeckDoc.linkOf]), or null. */
              val link: String? = null,
              /** Embedded audio/video ([DeckDoc.mediaOf]), alternative text, picture crop and connector attachment, when the object has them. */
              val media: SMedia? = null, val altText: String? = null, val crop: SCrop? = null, val connector: SConnector? = null,
              /** The [SShape.key] of the shapes that this object is drawn as. */
              val key: Int? = null) {
    /** The same object, at least [h] high (a fraction of the slide). */
    fun tall(h: Float): SObject = if (h <= this.h) this else SObject(id, kind, x, y, w, h, color, aspect, outline, rotation, fromFile, label, flipH, flipV, head, tail, link, media, altText, crop, connector, key)
}
/** A slide as drawn, with its speaker notes (plain text, one paragraph per line) and the [transition] into it ([Transitions]). */
class SlideM(val shapes: List<SShape>, val bg: Int? = null, val notes: String = "", val transition: Int = 0,
             /** Left out of the slide show (still edited and exported). */
             val hidden: Boolean = false,
             /** Only the shapes, no background (an overlay that animates in over the slide). */
             val layer: Boolean = false,
             /** The whole transition (kind, duration, direction, auto advance) when the file's could be read; [transition] is its kind. */
             val fx: documents.core.SlideTransition? = null,
             /** Every animation of the slide (entrance, emphasis, exit), in sequence order; keys are [SShape.key]s. */
             val anims: List<documents.core.SlideAnim> = emptyList()) {
    /** Number of clicks that reveal shapes ([SShape.build]) before the next slide. */
    val clicks: Int get() = shapes.maxOfOrNull { it.build } ?: 0
    private val steps = HashMap<Int, SlideM>()
    /** The slide as shown after [step] clicks: shapes that appear later are left out (the same object each time, so it can be cached). */
    fun atStep(step: Int): SlideM = if (step >= clicks) this else synchronized(steps) {
        steps.getOrPut(step) { SlideM(shapes.filter { it.build <= step }, bg, notes, transition, hidden) }
    }
    private val layers = HashMap<Int, SlideM>()
    /** Just the shapes that come in on click [step], without the background (cached like [atStep]). */
    fun layerAt(step: Int): SlideM = synchronized(layers) { layers.getOrPut(step) { SlideM(shapes.filter { it.build == step }, bg, notes, transition, hidden, layer = true) } }
    /** The effect click [step] plays (the first of its shapes'). */
    fun effectAt(step: Int): Int = shapes.firstOrNull { it.build == step }?.effect ?: Effects.FADE
}

/** Slide transitions: 0 none, 1 fade, 2 push, 3 wipe, 4 cover, 5 zoom ([ALL], the first set), then 6 morph, 7 split, 8 reveal,
 *  9 cut, 10 dissolve, 11 random ([KINDS] has them all; the ids are the Rust core's). */
object Transitions { const val NONE = 0; const val FADE = 1; const val PUSH = 2; const val WIPE = 3; const val COVER = 4; const val ZOOM = 5; val ALL = 0..5
    const val MORPH = 6; const val SPLIT = 7; const val REVEAL = 8; const val CUT = 9; const val DISSOLVE = 10; const val RANDOM = 11; val KINDS = 0..11 }

/** A change to a line of slide text: each non-null field is set (align: 0 left, 1 centre, 2 right). */
data class LineFmt(val bold: Boolean? = null, val italic: Boolean? = null, val underline: Boolean? = null, val sizePt: Float? = null,
                   val color: Int? = null, val align: Int? = null,
                   /** Font family; list: [Lists]; indent level 0..4; line spacing as a multiple (1, 1.15, 1.5, 2). */
                   val font: String? = null, val list: Int? = null, val level: Int? = null, val spacing: Float? = null)
/** Kinds of list a line can be in. */
object Lists { const val NONE = 0; const val BULLET = 1; const val NUMBER = 2 }
/** Fonts offered for slide text: present on Android (or mapped to one there) and in office suites. */
val SlideFonts = listOf("Arial", "Calibri", "Georgia", "Times New Roman", "Verdana", "Courier New")

/**
 * Slide layouts for a new slide. The geometry lives in the Rust core (`slides/layout.rs`, reached through UniFFI) so
 * every platform places the same boxes; the table below is only the fallback for when the native library cannot load.
 * Ids 0..4 are the original five; 5..8 are two content, comparison, content with caption and picture with caption.
 * A box's [Box.which] is the index of its text in the list given for a new slide: 0 title, 1 subtitle, 2 body,
 * 3 second body, 4 first heading, 5 second heading, 6 picture.
 */
object SlideLayouts {
    const val TITLE = 0; const val CONTENT = 1; const val SECTION = 2; const val TITLE_ONLY = 3; const val BLANK = 4
    const val TWO_CONTENT = 5; const val COMPARISON = 6; const val CONTENT_CAPTION = 7; const val PICTURE_CAPTION = 8
    /** Every layout, in menu order. */
    val ALL: List<Int> by lazy {
        runCatching { documents.core.slideLayoutIds().map { it.toInt() } }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: listOf(TITLE, CONTENT, TWO_CONTENT, COMPARISON, SECTION, TITLE_ONLY, CONTENT_CAPTION, PICTURE_CAPTION, BLANK)
    }
    internal fun boxes(layout: Int): List<Box> =
        runCatching { documents.core.slideLayoutBoxes(layout.toUInt()).map { Box(it.x, it.y, it.w, it.h, it.sizePt, it.bold, it.center, it.bullet, it.role.toInt()) } }
            .getOrNull()?.takeIf { it.isNotEmpty() || layout == BLANK } ?: fallback(layout)
    private fun fallback(layout: Int): List<Box> = when (layout) {
        TITLE -> listOf(Box(0.08f, 0.30f, 0.84f, 0.2f, 44f, true, true, false, 0), Box(0.15f, 0.54f, 0.7f, 0.12f, 24f, false, true, false, 1))
        CONTENT -> listOf(Box(0.06f, 0.06f, 0.88f, 0.16f, 36f, true, false, false, 0), Box(0.06f, 0.26f, 0.88f, 0.64f, 24f, false, false, true, 2))
        SECTION -> listOf(Box(0.08f, 0.38f, 0.84f, 0.18f, 40f, true, false, false, 0), Box(0.08f, 0.57f, 0.84f, 0.1f, 20f, false, false, false, 1))
        TITLE_ONLY -> listOf(Box(0.06f, 0.06f, 0.88f, 0.16f, 36f, true, false, false, 0))
        TWO_CONTENT -> listOf(Box(0.06f, 0.06f, 0.88f, 0.16f, 36f, true, false, false, 0),
            Box(0.06f, 0.26f, 0.43f, 0.64f, 22f, false, false, true, 2), Box(0.51f, 0.26f, 0.43f, 0.64f, 22f, false, false, true, 3))
        COMPARISON -> listOf(Box(0.06f, 0.06f, 0.88f, 0.14f, 36f, true, false, false, 0),
            Box(0.06f, 0.22f, 0.43f, 0.09f, 24f, true, false, false, 4), Box(0.51f, 0.22f, 0.43f, 0.09f, 24f, true, false, false, 5),
            Box(0.06f, 0.32f, 0.43f, 0.58f, 20f, false, false, true, 2), Box(0.51f, 0.32f, 0.43f, 0.58f, 20f, false, false, true, 3))
        CONTENT_CAPTION -> listOf(Box(0.06f, 0.08f, 0.32f, 0.2f, 28f, true, false, false, 0),
            Box(0.42f, 0.08f, 0.52f, 0.82f, 22f, false, false, true, 2), Box(0.06f, 0.3f, 0.32f, 0.6f, 16f, false, false, false, 1))
        PICTURE_CAPTION -> listOf(Box(0.2f, 0.06f, 0.6f, 0.6f, 18f, false, true, false, 6),
            Box(0.2f, 0.69f, 0.6f, 0.1f, 28f, true, false, false, 0), Box(0.2f, 0.8f, 0.6f, 0.12f, 16f, false, false, false, 1))
        else -> emptyList()
    }
    /**
     * The text for [box] from [texts]. Callers that only have title/subtitle/body (the old three) still fill the new
     * layouts sensibly: the body lines are split between the two content boxes, headings fall back to the subtitle
     * text and the picture box to a placeholder word the user replaces by inserting a picture over it.
     */
    internal fun textFor(layout: Int, box: Box, texts: List<String>): String =
        documents.core.slideLayoutTextFor(layout, box.which, texts)
    internal class Box(val x: Float, val y: Float, val w: Float, val h: Float, val size: Float, val bold: Boolean, val center: Boolean, val bullet: Boolean, val which: Int)
}
class Deck(val slides: List<SlideM>, val wPt: Float = 960f, val hPt: Float = 540f) {
    /** Width / height as the screens use it: a file can have a slide of 0.1 x 200 inches, and a box of that shape is higher than a screen can have. */
    val shape: Float get() = (wPt / hPt).let { if (it.isFinite() && it > 0f) it.coerceIn(0.02f, 50f) else 16f / 9f }
}

/** The preset shapes that can be added to a slide: DrawingML preset names, with their ODF draw:type. */
object SlideShapes {
    private val odf = linkedMapOf("rect" to "rectangle", "roundRect" to "round-rectangle", "ellipse" to "ellipse", "triangle" to "isosceles-triangle",
        "diamond" to "diamond", "pentagon" to "pentagon", "hexagon" to "hexagon", "octagon" to "octagon", "parallelogram" to "parallelogram",
        "rightArrow" to "right-arrow", "leftArrow" to "left-arrow", "upArrow" to "up-arrow", "downArrow" to "down-arrow", "chevron" to "chevron",
        "star5" to "star5", "heart" to "heart", "plus" to "cross", "wedgeRectCallout" to "rectangular-callout")
    /** Every kind, in menu order. */
    val ALL: List<String> = odf.keys.toList()
    /** The ODF draw:type of a preset (every preset of the shared geometry engine; the table above when it cannot be loaded). */
    fun odfType(kind: String) = runCatching { documents.core.slideShapeOdfType(kind) }.getOrNull() ?: odf[kind] ?: "rectangle"
    /** The kind for an ODF draw:type (LibreOffice also writes "ooxml-" names for shapes from PowerPoint). */
    fun fromOdf(type: String?): String {
        if (type == null) return "rect"
        runCatching { documents.core.slideShapeFromOdf(type) }.getOrNull()?.let { return it }
        val t = type.removePrefix("ooxml-"); return if (t in odf) t else odf.entries.firstOrNull { it.value == t }?.key ?: "rect" }
    /** The preset groups of the Shape menu ("lines", "basic", "arrows", "flowchart", "stars", "callouts"), or the kinds above. */
    val menu: List<Pair<String, List<String>>> by lazy {
        runCatching { documents.core.slideShapeMenu().map { it.name to it.shapes } }.getOrNull()?.takeIf { it.isNotEmpty() } ?: listOf("basic" to ALL) }
    /** Lines and connectors: added as lines, with no inside. */
    fun isLine(kind: String) = kind == "line" || kind == "lineInv" || (kind.contains("Connector") && !kind.startsWith("flowChart"))   // the flow chart's connector is a circle
}

/** Editable outline slide used by the deck builder. */
class BSlide(title: String = "", body: String = "", notes: String = "") {
    var title by mutableStateOf(title)
    var body by mutableStateOf(body)
    /** Speaker notes, shown in the presenter view and saved as the slide's notes page. */
    var notes by mutableStateOf(notes)
}

class BTheme(val name: String, val bg: Int, val title: Int, val body: Int, val accent: Int)
val BThemes = listOf(
    BTheme("Cream", 0xFFFFF3E7.toInt(), 0xFF181816.toInt(), 0xFF3A372F.toInt(), 0xFFFDE99B.toInt()),
    BTheme("Midnight", 0xFF161512.toInt(), 0xFFF5EFE6.toInt(), 0xFFCFC8BA.toInt(), 0xFFB8CAF5.toInt()),
    BTheme("Mint", 0xFFEAF6EC.toInt(), 0xFF0B2A15.toInt(), 0xFF234632.toInt(), 0xFF9BD8A9.toInt()),
    BTheme("Highlighter", 0xFFF9F9F7.toInt(), 0xFF000000.toInt(), 0xFF333333.toInt(), 0xFFEDFE5E.toInt()),
)

/** The deck an outline makes: the layout is decided in the Rust core; this copies it into the model. */
fun outlineToDeck(slides: List<BSlide>, t: BTheme): Deck = Deck(
    documents.core.outlineToDeckPlan(
        slides.map { it.title }, slides.map { it.body }, slides.map { it.notes },
        t.bg, t.title, t.body, t.accent,
    ).mapIndexed { i, slide ->
        SlideM(
            slide.shapes.map { sh ->
                SShape(
                    sh.x, sh.y, sh.w, sh.h,
                    sh.lines.map { l -> SLine(l.text, l.size, l.bold, bullet = l.bullet, color = l.color) },
                    fill = sh.fill, center = sh.center,
                )
            },
            slide.bg, slides[i].notes,
        )
    }
)
