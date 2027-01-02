package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.layout.offset

import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.input.pointer.isSecondaryPressed
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.core.shareUri
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.visheshraghuvanshi.voffice.core.Kind
import `in`.visheshraghuvanshi.voffice.core.PdfSource
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalKindColors
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import android.net.Uri

/** Colours and icon of a document family: one tonal hue per kind (blue documents, green sheets, orange slides, red PDFs, magenta images). */
data class KindStyle(val bg: Color, val fg: Color, val icon: ImageVector, val accent: Color)

@Composable
fun Kind.style(): KindStyle {
    val k = LocalKindColors.current
    return when (this) {
        Kind.PDF -> KindStyle(k.pdf.container, k.pdf.onContainer, Icons.Rounded.PictureAsPdf, k.pdf.color)
        Kind.DOC -> KindStyle(k.doc.container, k.doc.onContainer, Icons.Rounded.Description, k.doc.color)
        Kind.SLIDES -> KindStyle(k.slides.container, k.slides.onContainer, Icons.Rounded.Slideshow, k.slides.color)
        Kind.SHEET -> KindStyle(k.sheet.container, k.sheet.onContainer, Icons.Rounded.TableChart, k.sheet.color)
        Kind.IMAGE -> KindStyle(k.image.container, k.image.onContainer, Icons.Rounded.Image, k.image.color)
    }
}

/** The kind's ink for white paper (previews and thumbnails stay white in dark mode, where [KindStyle.accent] is a pale tone). */
@Composable
fun Kind.paperInk(): Color {
    val k = `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperKinds.current
    return when (this) { Kind.PDF -> k.pdf; Kind.DOC -> k.doc; Kind.SLIDES -> k.slides; Kind.SHEET -> k.sheet; Kind.IMAGE -> k.image }.color
}

/** Brand colours (docs/brand/README.md): they do not follow the app theme. */
private val BrandInk = Color(0xFF1A1917)
private val BrandPaper = Color(0xFFF7F5F0)
private val BrandVermilion = Color(0xFFC4421A)
private val BrandNight = Color(0xFF1F1D1A)

/** The two arms of the mark in the launcher's 108-unit space (same paths as ic_launcher_foreground.xml). */
private object MarkPaths {
    val ink: androidx.compose.ui.graphics.Path by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M44.27,76.05 L44.42,76.32 L44.62,76.55 L44.86,76.74 L45.14,76.88 L45.43,76.97 L45.73,77.00 L60.84,77.00 L61.16,76.97 L61.46,76.87 L61.74,76.72 L61.98,76.52 L62.18,76.27 L62.33,75.99 L62.42,75.68 L62.44,75.37 L62.40,75.05 L62.30,74.75 L42.38,30.00 L42.23,29.73 L42.02,29.49 L41.77,29.30 L41.49,29.16 L41.19,29.08 L40.88,29.06 L40.57,29.09 L40.27,29.19 L27.66,34.81 L27.39,34.96 L27.15,35.17 L26.96,35.41 L26.82,35.69 L26.74,36.00 L26.71,36.31 L26.75,36.62 L26.85,36.92 Z").toPath() }
    val vermilion: androidx.compose.ui.graphics.Path by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString("M45.70,74.75 L45.60,75.05 L45.56,75.37 L45.58,75.68 L45.67,75.99 L45.82,76.27 L46.02,76.52 L46.26,76.72 L46.54,76.87 L46.84,76.97 L47.16,77.00 L62.27,77.00 L62.57,76.97 L62.86,76.88 L63.14,76.74 L63.38,76.55 L63.58,76.32 L63.73,76.05 L81.15,36.92 L81.25,36.62 L81.29,36.31 L81.26,36.00 L81.18,35.69 L81.04,35.41 L80.85,35.17 L80.61,34.96 L80.34,34.81 L67.73,29.19 L67.43,29.09 L67.12,29.06 L66.81,29.08 L66.51,29.16 L66.23,29.30 L65.98,29.49 L65.77,29.73 L65.62,30.00 Z").toPath() }
    // The mark's own box in that space.
    const val LEFT = 26.71f; const val TOP = 29.06f; const val WIDTH = 81.29f - 26.71f; const val HEIGHT = 77.0f - 29.06f
}

/** True on a dark page (dark or AMOLED theme). */
@Composable
fun onDarkPage(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/**
 * The Voffice mark alone: a strip of paper folded into a V. On a light page the front arm is ink; on a dark page it is paper, as
 * the brand's paper mark (the vermilion arm stays vermilion). [size] is the mark's width; it is a little less tall.
 */
@Composable
fun VMark(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val front = if (onDarkPage()) BrandPaper else BrandInk
    androidx.compose.foundation.Canvas(modifier.size(size, size * (MarkPaths.HEIGHT / MarkPaths.WIDTH))) {
        val k = this.size.width / MarkPaths.WIDTH
        withTransform({ scale(k, k, androidx.compose.ui.geometry.Offset.Zero); translate(-MarkPaths.LEFT, -MarkPaths.TOP) }) {
            drawPath(MarkPaths.ink, front)
            drawPath(MarkPaths.vermilion, BrandVermilion)
        }
    }
}

/**
 * The Voffice icon: the mark on its tile, as on the launcher. On a dark page the tile is warm black and the front arm paper
 * (docs/brand/voffice-icon-dark.svg), so the icon does not glow as a bright square.
 */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val dark = onDarkPage()
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
        .background(if (dark) androidx.compose.ui.graphics.SolidColor(BrandNight) else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFBF9F4), Color(0xFFEFEBE3)))),
        contentAlignment = Alignment.Center) {
        // On the launcher the mark is 54.6 of the 72 units that show: the same share of the tile here.
        VMark(Modifier.offset(y = size * ((MarkPaths.TOP + MarkPaths.HEIGHT / 2f - 54f) / 72f)), size * (MarkPaths.WIDTH / 72f))
    }
}

/** A small square of paper holding an icon in one ink colour: the quiet replacement for coloured blob badges. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, size: Dp = 40.dp, desc: String? = null) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(size).clip(MaterialTheme.shapes.small).background(cs.surfaceContainer), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Card: a sheet of white (a step above the paper background) edged with a hairline; no shadow, no tint. */
@Composable
fun HairCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = container)
    val edge = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    if (onClick != null) {
        // Every tappable card answers a press the same way (tool cards, the scan card, result cards).
        val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Card(onClick, modifier.pressFeedback(src, 0.98f), shape = shape, colors = colors, border = edge, interactionSource = src, content = content)
    }
    else Card(modifier, shape = shape, colors = colors, border = edge, content = content)
}

/** Expressive connected button group (replaces the deprecated segmented button). */
@Composable
fun ConnectedChoice(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val gap = ButtonGroupDefaults.ConnectedSpaceBetween
    val small = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp)
    // The longest word at the smallest size: a box must be as wide, or the word would break in the middle ("Bookm arks", "AMOL ED").
    val word = androidx.compose.runtime.remember(options, small, density) {
        with(density) { (options.flatMap { it.split(' ') }.maxOfOrNull { measurer.measure(it, small, softWrap = false, maxLines = 1).size.width } ?: 0).toDp() } + 14.dp
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val n = options.size
        fun fits(cols: Int) = (maxWidth - gap * (cols - 1)) / cols >= word
        val cols = listOf(n, (n + 1) / 2).firstOrNull { it > 0 && fits(it) } ?: 1
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            options.indices.chunked(cols.coerceAtLeast(1)).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEach { i -> ChoiceBox(options[i], selected == i, { onSelect(i) }, connectedShapes(i - line.first(), line.size), Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ChoiceBox(label: String, checked: Boolean, onSelect: () -> Unit, shapes: ToggleButtonShapes, modifier: Modifier) {
    val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    ToggleButton(
        checked = checked, onCheckedChange = { onSelect() },
        modifier = modifier.pressFeedback(src, 0.97f).semantics { role = Role.RadioButton },
        interactionSource = src,
        shapes = shapes,
        contentPadding = PaddingValues(horizontal = 6.dp),
    ) {
        // Labels shrink a little, then go to a second line, when four choices share a narrow row ("As printed", "Bottom right"):
        // at 10sp on one line they were hard to read and still cut at large text sizes.
        androidx.compose.foundation.text.BasicText(label, maxLines = 2,
            style = LocalTextStyle.current.copy(color = LocalContentColor.current, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = LocalTextStyle.current.fontSize))
    }
}

/** Joined boxes: the outer corners of the first and last choice follow the theme's [ControlShapes.segment], the joins its inner corner. */
@Composable
fun connectedShapes(i: Int, n: Int): ToggleButtonShapes {
    val c = LocalControls.current; val o = c.segment; val inner = c.segmentInner
    val sh = when {
        n == 1 -> RoundedCornerShape(o)
        i == 0 -> RoundedCornerShape(topStart = o, bottomStart = o, topEnd = inner, bottomEnd = inner)
        i == n - 1 -> RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = o, bottomEnd = o)
        else -> RoundedCornerShape(inner)
    }
    return ToggleButtonShapes(shape = sh, pressedShape = sh, checkedShape = sh)
}

/** "3 / 12": for a [androidx.compose.ui.text.TextStyle] with [counterDirection], so it keeps its order in right-to-left languages too. */
fun pageOf(n: Int, of: Int): String = "$n / $of"

/** Numbers like "3 / 12" read left to right also in Arabic or Hebrew (they showed "12 / 3"); words in the line keep their own direction. */
fun androidx.compose.ui.text.TextStyle.counterDirection() = copy(textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrLtr)

/** A screen's title: marked as a heading, so TalkBack users can jump to it. */
fun Modifier.screenTitle(): Modifier = this.semantics { heading() }

/** Section label: small, spaced capitals in the muted ink, like a running head. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp), color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 8.dp).semantics { heading() })
}

/** Nothing to show: a quiet outlined tile with the icon, a serif headline, one line of help and at most one action. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val dot = cs.outlineVariant
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The tile sits on a patch of dot-grid paper that fades out at its edges, like a blank page in a notebook.
        Box(Modifier.size(width = 200.dp, height = 120.dp).drawBehind {
            val step = 12.dp.toPx(); val r = 1.dp.toPx()
            val cx = size.width / 2; val cy = size.height / 2
            var y = (cy % step); while (y < size.height) {
                var x = (cx % step); while (x < size.width) {
                    val d = kotlin.math.hypot((x - cx) / cx, (y - cy) / cy)
                    if (d < 1f) drawCircle(dot, r, androidx.compose.ui.geometry.Offset(x, y), alpha = (1f - d) * 0.9f)
                    x += step
                }
                y += step
            }
        }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(72.dp).clip(MaterialTheme.shapes.large).border(1.dp, cs.outlineVariant, MaterialTheme.shapes.large).background(cs.surfaceContainerLowest),
            contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(30.dp), tint = cs.onSurfaceVariant) }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp))
        action?.invoke()
    }
}

/**
 * Thumbnail of the file's real content ([Previews]): first page, first slide, a miniature document page or the corner of a sheet,
 * cropped to a rounded square. The family badge shows while it loads and when the file cannot be read.
 */
@Composable
fun DocThumb(uri: Uri, kind: Kind, size: Dp = 56.dp, version: Long = 0, name: String = "") {
    val ctx = LocalContext.current
    val st = kind.style()
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 2.4f).roundToPx() }
    val bmp by produceState(Previews.cached(uri, px, version), uri, version) { value = Previews.cached(uri, px, version) ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Previews.render(ctx, uri, kind, px, version) } }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(size * 0.14f)
    val b = bmp
    // A preview that had to be made fades in over the badge (a short effects spring); one already in the cache shows at once.
    val wasCached = remember(uri) { bmp != null }
    val shown by androidx.compose.animation.core.animateFloatAsState(if (b != null) 1f else 0f,
        if (wasCached || LocalReducedMotion.current) androidx.compose.animation.core.snap() else MaterialTheme.motionScheme.fastEffectsSpec(), label = "thumb")
    // A PDF of more than one page shows a second sheet behind the first, and the page count when there is room for it.
    val pages = if (kind == Kind.PDF && b != null) PdfSource.knownPageCount(uri) else null
    val stack = pages != null && pages > 1
    val sheet = if (stack) size * 0.9f else size
    Box(Modifier.size(size)) {
    if (stack) Box(Modifier.align(Alignment.BottomEnd).size(sheet).clip(shape).background(Color.White).border(1.dp, cs.outlineVariant, shape))
    // A small sheet of paper: the real first page on white, a hairline edge, and a spine in the file type's ink.
    Box(Modifier.align(Alignment.TopStart).size(sheet).clip(shape).background(Color.White).border(1.dp, cs.outlineVariant, shape)) {
        if (shown < 1f) Icon(st.icon, null, Modifier.align(Alignment.Center).size(size * 0.42f), tint = kind.paperInk())
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = shown }, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width((size * 0.07f).coerceAtLeast(3.dp)).background(kind.paperInk()))
    }
    if (stack && size >= 48.dp) Text("$pages", Modifier.align(Alignment.BottomEnd).background(cs.inverseSurface, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
        style = MaterialTheme.typography.labelSmall, color = cs.inverseOnSurface, maxLines = 1)
    // At the start side, because the number of pages is at the other side.
    KindSticker(kind, name, Modifier.align(Alignment.BottomStart).offset((-4).dp, 3.dp).wrapContentWidth(Alignment.Start, unbounded = true))
    }
}

// ---- Expressive buttons: pressed buttons morph shape; the filled (primary) button uses the emphasized label. Every button in the
// app goes through these, so sizes, shapes and type match. [big] is the medium (56 dp) size, for a screen's one main action
// (onboarding, the Scan tab), with the padding and label style Material gives that height.
@Composable
private fun sized(big: Boolean) = if (big) ButtonDefaults.MediumContainerHeight else ButtonDefaults.MinHeight
@Composable
fun ExButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, big: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val h = sized(big)
    Button(onClick = onClick, shapes = buttonShapes(), modifier = modifier.heightIn(min = h), enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h)) {
        val scope = this
        ProvideTextStyle(if (big) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.labelLargeEmphasized) { scope.content() }
    }
}
@Composable
fun ExTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, big: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val h = sized(big)
    FilledTonalButton(onClick = onClick, shapes = buttonShapes(), modifier = modifier.heightIn(min = h), enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h)) {
        val scope = this
        ProvideTextStyle(if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge) { scope.content() }
    }
}
@Composable
fun ExOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, big: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val h = sized(big)
    OutlinedButton(onClick = onClick, shapes = buttonShapes(), modifier = modifier.heightIn(min = h), enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h)) {
        val scope = this
        ProvideTextStyle(if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge) { scope.content() }
    }
}
@Composable
fun ExTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    TextButton(onClick = onClick, shapes = buttonShapes(), modifier = modifier, enabled = enabled, content = content)

/** The theme's button shapes (resting and pressed). */
@Composable
fun buttonShapes(): ButtonShapes { val c = LocalControls.current; return ButtonShapes(shape = c.button, pressedShape = c.buttonPressed) }

/** Icon button with the theme's icon shape (its ripple and pressed shape follow the boxes, not a circle). */
@Composable
fun ExIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
                 content: @Composable () -> Unit) {
    val c = LocalControls.current
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, shapes = IconButtonShapes(shape = c.icon, pressedShape = c.buttonPressed), content = content)
}

/** Icon toggle with the theme's icon shape; on, it fills with the secondary container like Material's toggle. */
@Composable
fun ExIconToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                 colors: IconToggleButtonColors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                     checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                 content: @Composable () -> Unit) {
    val c = LocalControls.current
    IconToggleButton(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled, colors = colors,
        shapes = IconToggleButtonShapes(shape = c.icon, pressedShape = c.buttonPressed, checkedShape = c.icon), content = content)
}

/**
 * On/off switch drawn with the theme's switch shapes (a box track and box thumb in Paper). Same sizes, colours and behaviour as
 * Material's switch: 52×32 track, the thumb grows when on, the whole thing is one toggleable with the Switch role.
 */
@Composable
fun BoxSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalControls.current; val cs = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.Dp>()
    val x by androidx.compose.animation.core.animateDpAsState(if (checked) 24.dp else 4.dp, spec, label = "thumb")
    val size by androidx.compose.animation.core.animateDpAsState(if (checked) 24.dp else 16.dp, spec, label = "thumbSize")
    val track = when { !enabled -> cs.onSurface.copy(alpha = 0.12f); checked -> cs.primary; else -> cs.surfaceContainerHighest }
    val thumb = when { !enabled -> cs.onSurface.copy(alpha = 0.38f); checked -> cs.onPrimary; else -> cs.outline }
    val toggle = if (onCheckedChange != null) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange) else Modifier
    Box(modifier.minimumInteractiveComponentSize().then(toggle), contentAlignment = Alignment.Center) {
        Box(Modifier.size(52.dp, 32.dp).clip(c.switchTrack).background(track).then(if (!checked) Modifier.border(2.dp, if (enabled) cs.outline else cs.onSurface.copy(alpha = 0.12f), c.switchTrack) else Modifier)) {
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((x - (size - 16.dp) / 2).roundToPx(), ((32.dp - size) / 2).roundToPx()) }.size(size).clip(c.switchThumb).background(thumb))
        }
    }
}


/** Press feedback for tiles and rows: see [pressFeedback] (kept under this name for the call sites). */
@androidx.compose.runtime.Composable
fun Modifier.bouncy(source: androidx.compose.foundation.interaction.MutableInteractionSource, pressedScale: Float = Motion.PRESS_SCALE): Modifier =
    pressFeedback(source, pressedScale)


/**
 * Slider over a value that the caller holds. It does what Material 3's deprecated value-based Slider does inside: a [SliderState] that is
 * made again when [steps] or [valueRange] change, and that follows [value] at each composition, with the default thumb and track.
 */
@androidx.compose.runtime.Composable
fun ExSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled: Boolean = true) {
    // A value from a file can sit outside the range, or be NaN: SliderState rejects both.
    val safe = if (value.isFinite()) value.coerceIn(valueRange.start, valueRange.endInclusive) else valueRange.start
    val state = androidx.compose.runtime.remember(steps, valueRange) { androidx.compose.material3.SliderState(safe, steps, valueRange) }
    state.value = safe
    androidx.compose.material3.Slider(state = state, onValueChange = onValueChange, modifier = modifier, enabled = enabled)
}

/**
 * Opens a file's menu with [action]: a secondary (right) mouse or touchpad click, or a long press with a finger or a stylus.
 * The gesture that opens the menu is consumed, so the release does not also open the file. Other pointer input (taps, scrolling,
 * carousel swipes) is left alone: a finger that moves more than the touch slop before the long-press time is not a long press.
 *
 * The pointer input stays the same one while the menu opens. It was keyed on the action itself, and that is a new object at each
 * composition: the open menu composed the card again, a new pointer input took the place of the one that waited for the release, and
 * the release opened the file. It is keyed on the holder of the action now, which a row of a lazy list that takes another file makes
 * again (with a fixed key, a reused row kept the first file's action).
 */
@androidx.compose.runtime.Composable
fun Modifier.onSecondaryClick(onLongPress: (() -> Unit)? = null, action: () -> Unit) = onContextPress(onLongPress) { action() }

/** [onSecondaryClick] that also gives the press position (to open a menu at the pointer or the finger). */
@androidx.compose.runtime.Composable
fun Modifier.onContextPress(onLongPress: (() -> Unit)? = null, action: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier {
    val open = androidx.compose.runtime.rememberUpdatedState(action)
    val hold = androidx.compose.runtime.rememberUpdatedState(onLongPress)
    return pointerInput(open, hold) { contextPress(open, hold) }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.contextPress(
    open: androidx.compose.runtime.State<(androidx.compose.ui.geometry.Offset) -> Unit>, hold: androidx.compose.runtime.State<(() -> Unit)?>) {
    val initial = androidx.compose.ui.input.pointer.PointerEventPass.Initial
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = initial)
        val opened = if (down.type == androidx.compose.ui.input.pointer.PointerType.Mouse) currentEvent.buttons.isSecondaryPressed
        else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            // A long press only while the finger stays down, still and unclaimed.
            while (true) {
                val ev = awaitPointerEvent(initial)
                val c = ev.changes.firstOrNull { it.id == down.id }
                if (c == null || !c.pressed || c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            false
        } ?: true
        if (opened) {
            // A right-click always opens the menu; a long press does [onLongPress] where there is one (start selection).
            down.consume()
            val long = hold.value
            if (down.type != androidx.compose.ui.input.pointer.PointerType.Mouse && long != null) long() else open.value(down.position)
            // Swallow the rest of the gesture, so the release is not also a tap on the file.
            do { val ev = awaitPointerEvent(initial); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
        }
    }
}

/**
 * Opens [uri] in a window of its own (its own task: on a Googlebook, tablet or Chromebook a separate resizable window next to this
 * one; on a phone a separate entry in Recents).
 */
fun android.content.Context.openInNewWindow(uri: android.net.Uri) {
    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, shareUri(uri), this, `in`.visheshraghuvanshi.voffice.MainActivity::class.java).addFlags(
        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK or android.content.Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
            android.content.Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
}


/** The editors' Save button: pops in on a spring when there is something to save and shrinks away once saved. */
@Composable
fun SaveAction(visible: Boolean, enabled: Boolean = true, onSave: () -> Unit) {
    val m = MaterialTheme.motionScheme
    androidx.compose.animation.AnimatedVisibility(visible,
        enter = androidx.compose.animation.scaleIn(m.fastSpatialSpec(), initialScale = 0.9f) + androidx.compose.animation.fadeIn(m.fastEffectsSpec()),
        exit = androidx.compose.animation.scaleOut(m.fastEffectsSpec(), targetScale = 0.8f) + androidx.compose.animation.fadeOut(m.fastEffectsSpec())) {
        ExTonalButton(onClick = onSave, enabled = enabled) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Save, null); Spacer(Modifier.width(6.dp)); Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.save))
        }
    }
}

/**
 * Writes [write] to the draft [key] while [dirty]: when the screen goes to the background and every 30 s (see Drafts).
 * When the user has turned auto-save on and [autoUri]/[autoWrite] are given, the original file is overwritten instead
 * (through AutoSave, which clears the draft) and [onAutoSaved] runs so the editor can clear its dirty flag; a failed
 * or disabled auto-save falls back to the draft journal exactly as before.
 */
@Composable
fun DraftOnStop(
    key: String, dirty: Boolean, write: ((java.io.OutputStream) -> Unit)?,
    autoUri: android.net.Uri? = null, autoWrite: ((java.io.OutputStream) -> Unit)? = null,
    macros: documents.core.MacroProject? = null, onAutoSaved: () -> Unit = {},
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val w by androidx.compose.runtime.rememberUpdatedState(write); val d by androidx.compose.runtime.rememberUpdatedState(dirty)
    val au by androidx.compose.runtime.rememberUpdatedState(autoUri); val aw by androidx.compose.runtime.rememberUpdatedState(autoWrite)
    val saved by androidx.compose.runtime.rememberUpdatedState(onAutoSaved); val mac by androidx.compose.runtime.rememberUpdatedState(macros)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        val fn = w
        if (d && fn != null) kotlin.concurrent.thread(name = "draft") {
            val afn = aw
            val done = afn != null && kotlinx.coroutines.runBlocking {
                `in`.visheshraghuvanshi.voffice.core.AutoSave.saveIfEnabled(ctx, au, true, key, mac, afn)
            }
            if (done) saved() else `in`.visheshraghuvanshi.voffice.core.Drafts.save(ctx, key, fn)
        }
    }
    // Also every 30 seconds while there are changes, so a crash or a flat battery loses at most half a minute of work.
    androidx.compose.runtime.LaunchedEffect(key) {
        while (true) {
            kotlinx.coroutines.delay(DRAFT_EVERY_MS)
            val fn = w
            if (!d || fn == null) continue
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val afn = aw
                val done = afn != null &&
                    `in`.visheshraghuvanshi.voffice.core.AutoSave.saveIfEnabled(ctx, au, true, key, mac, afn)
                if (done) saved() else {
                    `in`.visheshraghuvanshi.voffice.core.Drafts.save(ctx, key, fn)
                    if (!d) `in`.visheshraghuvanshi.voffice.core.Drafts.clear(ctx, key)   // saved meanwhile: the draft is not needed
                }
            }
        }
    }
}

/** How often an editor with changes writes its draft (besides when it goes to the background). */
const val DRAFT_EVERY_MS = 30_000L

/** Offers back a draft left when the app was closed with unsaved changes. */
@Composable
fun RestoreDraftDialog(f: java.io.File, onRestore: () -> Unit, onDiscard: () -> Unit) {
    androidx.compose.material3.AlertDialog(onDismissRequest = {}, title = { Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.restore_draft_title)) },
        text = { Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.restore_draft_body, `in`.visheshraghuvanshi.voffice.core.niceDate(f.lastModified()))) },
        confirmButton = { ExTextButton(onClick = onRestore) { Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.restore)) } },
        dismissButton = { ExTextButton(onClick = onDiscard) { Text(androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.discard)) } })
}

/**
 * Asks before work that is not saved is left: system Back and the returned function (for the top bar's back arrow) open a
 * "Discard changes?" dialog while [dirty] is true, and leave at once when it is false.
 */
@Composable
fun rememberLeaveGuard(dirty: Boolean, onBack: () -> Unit): () -> Unit {
    var asking by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(onBack)
    androidx.activity.compose.BackHandler(enabled = dirty) { asking = true }
    if (asking) AlertDialog(onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.unsaved_changes)) }, text = { Text(stringResource(R.string.discard_changes_body)) },
        confirmButton = { ExTextButton(onClick = { asking = false; latest() }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { ExTextButton(onClick = { asking = false }) { Text(stringResource(R.string.keep_editing)) } })
    return { if (dirty) asking = true else latest() }
}

/**
 * A spoken name for a colour swatch ("Light blue", "Dark green", "Grey"), for TalkBack: swatches were read as "#DDEBF7" or as a bare
 * "Button". The hue picks the family, the lightness adds light / dark; greys, black and white by lightness alone.
 */
@Composable
fun colourName(argb: Int): String {
    val hsv = FloatArray(3); android.graphics.Color.colorToHSV(argb or (0xFF shl 24), hsv)
    val (h, s, v) = Triple(hsv[0], hsv[1], hsv[2])
    val base = when {
        v < 0.15f -> return androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.col_black)
        s < 0.05f && v > 0.95f -> return androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.col_white)
        s < 0.08f -> `in`.visheshraghuvanshi.voffice.R.string.col_grey
        h < 15f || h >= 345f -> `in`.visheshraghuvanshi.voffice.R.string.col_red
        h < 45f -> `in`.visheshraghuvanshi.voffice.R.string.col_orange
        h < 70f -> `in`.visheshraghuvanshi.voffice.R.string.col_yellow
        h < 160f -> `in`.visheshraghuvanshi.voffice.R.string.col_green
        h < 195f -> `in`.visheshraghuvanshi.voffice.R.string.col_teal
        h < 255f -> `in`.visheshraghuvanshi.voffice.R.string.col_blue
        h < 300f -> `in`.visheshraghuvanshi.voffice.R.string.col_purple
        else -> `in`.visheshraghuvanshi.voffice.R.string.col_pink
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val name = ctx.getString(base)
    // "Light blue" lowercases the colour; a pattern that starts with the colour ("Blau (hell)", "Azul claro") keeps it as it is.
    fun with(id: Int): String { val raw = ctx.getString(id); return ctx.getString(id, if (raw.startsWith("%1")) name else name.lowercase()) }
    return when {
        v > 0.85f && s < 0.35f -> with(`in`.visheshraghuvanshi.voffice.R.string.col_light)
        v < 0.5f -> with(`in`.visheshraghuvanshi.voffice.R.string.col_dark)
        else -> name
    }
}

/** A menu item or row that turns something on or off says its state to TalkBack ("on" / "off"), not only by a check mark. */
fun Modifier.toggleState(on: Boolean): Modifier = semantics {
    toggleableState = androidx.compose.ui.state.ToggleableState(on); role = Role.Switch
}

/** A delete that cannot be undone asks first: [ask] holds the question and the act until the person answers. */
class ConfirmDelete { var ask by mutableStateOf<Pair<Int, () -> Unit>?>(null) }

@Composable
fun rememberConfirmDelete(body: Int): ConfirmDelete {
    val st = remember { ConfirmDelete() }
    st.ask?.let { (title, act) ->
        AlertDialog(onDismissRequest = { st.ask = null }, title = { Text(stringResource(title)) }, text = { Text(stringResource(body)) },
            confirmButton = { ExTextButton(onClick = { st.ask = null; act() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { ExTextButton(onClick = { st.ask = null }) { Text(stringResource(R.string.cancel)) } })
    }
    return st
}

/** "Go to page": a number from 1 to [count]; Enter goes, and a number outside the document says so. [onGo] gets the 0-based page. */
@Composable
fun GoToPageDialog(count: Int, onGo: (Int) -> Unit, title: Int = R.string.go_to_page_2, action: Int = R.string.go, onDismiss: () -> Unit) {
    var t by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }   // kept when the phone turns
    val n = t.toIntOrNull()
    val ok = n != null && n in 1..count
    val goNow = { if (ok) { onGo(n - 1); onDismiss() } }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { quietly { focus.requestFocus() } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
        text = { OutlinedTextField(t, { t = it.filter(Char::isDigit).take(7) }, Modifier.focusRequester(focus), singleLine = true, label = { Text("1 – $count") },
            isError = t.isNotEmpty() && !ok, supportingText = if (t.isNotEmpty() && !ok) { { Text(stringResource(R.string.page_between, count)) } } else null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { goNow() })) },
        confirmButton = { ExTextButton(enabled = ok, onClick = { goNow() }) { Text(stringResource(action)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** A loading mark with words under it ("Opening…"), said by TalkBack: a bare mark showed nothing to read and said nothing. */
@Composable
fun LoadingWithText(text: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LoadingIndicator(Modifier.size(64.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Fades the start and end of a row that scrolls sideways while more lies that way, so the cut item reads as "more", not as cut. */
fun Modifier.scrollFade(s: androidx.compose.foundation.ScrollState, width: androidx.compose.ui.unit.Dp = 28.dp): Modifier =
    this.graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 3f)
        val clear = androidx.compose.ui.graphics.Color.Transparent; val ink = androidx.compose.ui.graphics.Color.Black
        if (s.value < s.maxValue) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(clear, ink), startX = size.width - w, endX = size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
        if (s.value > 0) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(ink, clear), startX = 0f, endX = w),
            size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
    }

/** A small group title inside a long menu (View, Review, File…), read by TalkBack as a heading. */
@Composable
fun MenuHeader(text: String) {
    Text(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
}

/**
 * A frame drawn on a page or a slide: [color] with a thin white line inside it, so it reads on white paper and on a dark slide
 * alike. [strength] fades the whole frame (objects that are not selected).
 */
fun Modifier.pageFrame(color: Color, width: Dp, strength: Float = 1f): Modifier = drawWithContent {
    drawContent()
    val w = width.toPx(); val halo = 1.dp.toPx()
    fun line(c: Color, inset: Float, t: Float) = drawRect(c, androidx.compose.ui.geometry.Offset(inset, inset),
        androidx.compose.ui.geometry.Size((size.width - inset * 2).coerceAtLeast(0f), (size.height - inset * 2).coerceAtLeast(0f)), style = androidx.compose.ui.graphics.drawscope.Stroke(t), alpha = strength)
    line(color, w / 2, w)
    line(Color.White, w + halo / 2, halo)
}

/**
 * The edge of a colour swatch: a hairline, or for the picked one a ring with a line of the surface colour inside it. The ring alone
 * could not be seen on a swatch of nearly its own colour: pale fills in dark mode, black in light mode. Also the edge of page and
 * slide thumbnails, which are white in dark mode too.
 */
@Composable
fun Modifier.pickRing(on: Boolean, shape: Shape, rest: Color = MaterialTheme.colorScheme.outline): Modifier {
    val cs = MaterialTheme.colorScheme
    return if (on) border(3.dp, cs.primary, shape).padding(3.dp).border(2.dp, cs.surface, shape) else border(1.dp, rest, shape)
}

/** One colour to pick: a [size] swatch inside a 48dp touch area, said by its colour name, with the picked one marked. */
@Composable
fun ColourSwatch(argb: Int, name: String, selected: Boolean, onClickLabel: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
                 size: androidx.compose.ui.unit.Dp = 36.dp, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}) {
    val shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.swatch
    Box(modifier.semantics { contentDescription = name; this.selected = selected }
        .clickable(onClickLabel = onClickLabel, role = Role.RadioButton, onClick = onClick).minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(shape).background(if (argb == 0) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.ui.graphics.Color(argb))
            .pickRing(selected, shape),
            contentAlignment = Alignment.Center, content = content)
    }
}

/**
 * Two-finger pinch and pan (1x to 5x) of a page that one finger draws on: the zoom is applied by the caller's graphicsLayer, so the
 * drawing gesture inside still gets page-local positions. It reads the Initial pass and consumes the moves of two fingers, so a
 * one-finger mark that a second finger joins is cancelled.
 */
fun Modifier.pinchToZoom(enabled: Boolean, zoom: () -> Float, pan: () -> androidx.compose.ui.geometry.Offset,
                         onChange: (Float, androidx.compose.ui.geometry.Offset) -> Unit): Modifier = pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        while (true) {
            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if (ev.changes.none { it.pressed }) break
            if (ev.changes.count { it.pressed } >= 2) {
                val z = (zoom() * ev.calculateZoom()).coerceIn(1f, 5f)
                val mx = size.width * (z - 1f) / 2f; val my = size.height * (z - 1f) / 2f
                val p = pan() + ev.calculatePan()
                onChange(z, androidx.compose.ui.geometry.Offset(p.x.coerceIn(-mx, mx), p.y.coerceIn(-my, my)))
                ev.changes.forEach { it.consume() }   // a drag that a second finger joins is a zoom, not a mark
            }
        }
    }
}

/** A file title with the "● " unsaved mark: TalkBack says the name and "Unsaved changes", not "black circle". */
@Composable
fun Modifier.unsavedTitle(title: String, dirty: Boolean): Modifier {
    val unsaved = stringResource(R.string.unsaved_changes)
    return semantics { contentDescription = title; if (dirty) stateDescription = unsaved }
}

/** True where people measure in inches (US, Liberia, Myanmar), from the system's region settings. */
fun usesInches(): Boolean =
    android.icu.util.LocaleData.getMeasurementSystem(android.icu.util.ULocale.getDefault()) == android.icu.util.LocaleData.MeasurementSystem.US

/** The line round a menu in the dark themes: a shadow cannot be seen there, and the menu has almost the colour of what is under it. */
@Composable
internal fun menuEdge(): androidx.compose.foundation.BorderStroke? =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null

/** Every menu of the app: the Material menu with [menuEdge]. */
@Composable
internal fun DropdownMenu(
    expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
    offset: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp),
    properties: androidx.compose.ui.window.PopupProperties = androidx.compose.ui.window.PopupProperties(focusable = true),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) = androidx.compose.material3.DropdownMenu(expanded, onDismissRequest, modifier, offset, properties = properties, border = menuEdge(), content = content)

/**
 * A drag whose start is the point that the finger touched. `detectDragGestures` starts where the finger is after the system knows that
 * it is a drag, 8 dp or more further on, so what follows the finger was that far from it. With [atOnce] it starts on the touch itself,
 * also for a tap; without, a tap does nothing. Positions are in the node. Exactly one of [onEnd] and [onCancel] follows an [onStart].
 */
internal suspend fun androidx.compose.ui.input.pointer.PointerInputScope.dragFromTouch(
    atOnce: Boolean, onStart: (Offset) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit = onEnd, onMove: (Offset) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val first = if (atOnce) null.also { down.consume() } else awaitTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
    onStart(down.position)
    var done = false
    try {
        first?.let { onMove(it.position) }
        done = drag(down.id) { it.consume(); onMove(it.position) }
    } finally { if (done) onEnd() else onCancel() }
}
