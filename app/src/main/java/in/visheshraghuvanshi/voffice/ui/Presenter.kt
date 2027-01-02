package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.quietly
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.SideEffect
import `in`.visheshraghuvanshi.voffice.office.Transitions
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.automirrored.rounded.SpeakerNotes
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.Effects
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.utf16CodePoint
import kotlinx.coroutines.delay
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import `in`.visheshraghuvanshi.voffice.office.Pptx
import `in`.visheshraghuvanshi.voffice.office.SShape
import `in`.visheshraghuvanshi.voffice.office.ShapePart
import `in`.visheshraghuvanshi.voffice.office.paragraphBox
import `in`.visheshraghuvanshi.voffice.office.SlideFx
import `in`.visheshraghuvanshi.voffice.office.draw
import documents.core.SlideNamedRect
import `in`.visheshraghuvanshi.voffice.office.Picture
import documents.core.SlideRect
import documents.core.SlideShapeState
import documents.core.SlideRun
import documents.core.SlideTap
import documents.core.SlideText
import documents.core.SlideTimeline
import documents.core.SlideTransition
import documents.core.slideEase
import documents.core.slideLerpRect
import documents.core.slideMorphPairs
import documents.core.slideTransitionDefaultMs
import documents.core.slideTransitionFrame
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.produceState
import androidx.compose.ui.viewinterop.AndroidView
import `in`.visheshraghuvanshi.voffice.office.SMedia

/** A second screen for presenting (projector, monitor, TV, a Googlebook's external display), followed while the show runs. */
@Composable
private fun rememberPresentationDisplay(): Display? {
    val ctx = LocalContext.current
    val dm = remember { ctx.getSystemService(DisplayManager::class.java) }
    fun find() = dm?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.firstOrNull()
    var display by remember { mutableStateOf(find()) }
    DisposableEffect(dm) {
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) { display = find() }
            override fun onDisplayRemoved(id: Int) { display = find() }
            override fun onDisplayChanged(id: Int) {}
        }
        dm?.registerDisplayListener(l, Handler(Looper.getMainLooper()))
        onDispose { dm?.unregisterDisplayListener(l) }
    }
    return display
}

/** The audience's window on a second display: just the slide, black around it. */
private class AudienceWindow(ctx: Context, display: Display, private val view: ComposeView) : Presentation(ctx, display) {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContentView(view) }
}

@Composable
private fun Audience(d: Deck, page: Int, step: Int, st: ShowState, replayKey: Int = 0) {
    if (d.slides.isEmpty()) return
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        TransitionStage(d, page.coerceIn(0, d.slides.lastIndex), step, replayKey, taps = st.taps)
        MediaLayer(d, page.coerceIn(0, d.slides.lastIndex), step, st, Modifier.fillMaxSize(), interactive = false)
        InkLayer(st, page, d.wPt / d.hPt, interactive = false, Modifier.fillMaxSize())
        st.blank?.let { Box(Modifier.fillMaxSize().background(it)) }
    }
}

/** Presenter tools shared by the presenter's screen and the audience's: pen, eraser, laser pointer, blank screen, slide grid, typed slide number, timer. */
@androidx.compose.runtime.Stable
class ShowState {
    var tool by mutableIntStateOf(NONE)
    /** Ink per slide, each stroke coloured, points in fractions of the slide (so it lines up on any screen). */
    val ink = androidx.compose.runtime.mutableStateMapOf<Int, List<InkStroke>>()
    val stroke = androidx.compose.runtime.mutableStateListOf<Offset>()
    var inkColor by mutableStateOf(InkRed)
    var laser by mutableStateOf<Offset?>(null)
    var blank by mutableStateOf<Color?>(null)
    var grid by mutableStateOf(false)
    var typed by mutableStateOf("")
    /** Elapsed presenting time; ticks while the show runs unless paused, and survives switching views. */
    var timerSec by mutableLongStateOf(0L)
    var timerPaused by mutableStateOf(false)
    /** Which embedded media are playing, by "page:shape" — shared so the audience screen plays what the presenter starts. */
    val mediaPlaying = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    /** The taps so far on shapes of the slide on show that start effects. */
    var taps by mutableStateOf<List<SlideTap>>(emptyList())
    fun toggleMedia(key: String) { mediaPlaying[key] = mediaPlaying[key] != true }
    fun toggle(t: Int) { tool = if (tool == t) NONE else t; laser = null }
    fun blankWith(c: Color) { blank = if (blank == c) null else c }
    /** Removes the last stroke drawn on [page]. */
    fun undoStroke(page: Int) {
        val cur = ink[page].orEmpty()
        if (cur.isNotEmpty()) ink[page] = cur.dropLast(1)
    }
    /** Erases every stroke on [page] the eraser at [at] (fractions of the slide) touches; [aspect] is slide width / height. */
    fun eraseAt(page: Int, at: Offset, aspect: Float) {
        val cur = ink[page].orEmpty()
        if (cur.isEmpty()) return
        val kept = cur.filterNot { s -> strokeTouched(s.points, at, aspect, radius = 0.025f) }
        if (kept.size != cur.size) ink[page] = kept
    }
    companion object { const val NONE = 0; const val PEN = 1; const val LASER = 2; const val ERASER = 3 }
}

private val InkRed = Color(0xFFE5302A)

/** The pen colours offered while presenting. */
private val InkColors = listOf(
    InkRed, Color(0xFF1E6FE8), Color(0xFF1E9E4A), Color(0xFFF2A007),
    Color(0xFF8E3BE0), Color.Black, Color.White,
)

/** True when the eraser disc at [at] ([radius] in slide heights, [aspect] correcting the x axis) touches a stroke. */
private fun strokeTouched(points: List<Offset>, at: Offset, aspect: Float, radius: Float): Boolean {
    fun scaled(p: Offset) = Offset(p.x * aspect, p.y)
    val a = scaled(at)
    if (points.size == 1) return (scaled(points[0]) - a).getDistance() <= radius
    for (i in 0 until points.lastIndex) {
        val p = scaled(points[i]); val q = scaled(points[i + 1])
        val d = q - p
        val len2 = d.x * d.x + d.y * d.y
        val t = if (len2 <= 0f) 0f else (((a.x - p.x) * d.x + (a.y - p.y) * d.y) / len2).coerceIn(0f, 1f)
        if ((Offset(p.x + d.x * t, p.y + d.y * t) - a).getDistance() <= radius) return true
    }
    return false
}

/** The link of the topmost visible shape at [at] (fractions of the slide), or of its words there; null for none. Shapes not yet built in are skipped. */
private fun linkAt(d: Deck, slide: SlideM, at: Offset, step: Int): String? {
    for (sh in slide.shapes.asReversed()) {
        if (sh.build > step) continue
        // The place of the words in points, where letters are as on the slide.
        `in`.visheshraghuvanshi.voffice.office.SlideText.linkAt(sh, at.x * d.wPt, at.y * d.hPt, d.wPt, d.hPt, 1f)?.let { return it }
        val link = sh.link?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        var p = at
        if (sh.rotation != 0f) {   // turn the point back around the shape's centre
            val rad = Math.toRadians(-sh.rotation.toDouble())
            val cx = sh.x + sh.w / 2; val cy = sh.y + sh.h / 2
            val dx = at.x - cx; val dy = at.y - cy
            p = Offset(cx + (dx * Math.cos(rad) - dy * Math.sin(rad)).toFloat(),
                cy + (dx * Math.sin(rad) + dy * Math.cos(rad)).toFloat())
        }
        if (p.x in sh.x..(sh.x + sh.w) && p.y in sh.y..(sh.y + sh.h)) return link
    }
    return null
}

/** Opens a shape's hyperlink in the browser / mail app; a bare host gets https://. False when nothing can open it. */
private fun openLink(ctx: Context, raw: String): Boolean {
    val url = when {
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(raw) -> raw
        else -> "https://$raw"
    }
    return runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    }.isSuccess
}

/** Where a slide of [aspect] sits when fitted into [w] x [h], centred: left, top, width, height. */
private fun fit(w: Float, h: Float, aspect: Float): FloatArray =
    if (w / h > aspect) floatArrayOf((w - h * aspect) / 2, 0f, h * aspect, h) else floatArrayOf(0f, (h - w / aspect) / 2, w, w / aspect)

/** Ink and the laser dot over the slide fitted into this box; with [interactive], dragging draws (pen), erases or points (laser). */
@Composable
fun InkLayer(st: ShowState, page: Int, aspect: Float, interactive: Boolean, modifier: Modifier) {
    val tool = st.tool
    val input = if (!interactive || tool == ShowState.NONE) Modifier else Modifier.pointerInput(tool, page) {
        fun frac(o: Offset): Offset { val r = fit(size.width.toFloat(), size.height.toFloat(), aspect); return Offset((o.x - r[0]) / r[2], (o.y - r[1]) / r[3]) }
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            when (tool) {
                ShowState.PEN -> { st.stroke.clear(); st.stroke += frac(down.position) }
                ShowState.ERASER -> st.eraseAt(page, frac(down.position), aspect)
                else -> st.laser = frac(down.position)
            }
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                c.consume()
                when (tool) {
                    ShowState.PEN -> st.stroke += frac(c.position)
                    ShowState.ERASER -> st.eraseAt(page, frac(c.position), aspect)
                    else -> st.laser = frac(c.position)
                }
            }
            when (tool) {
                ShowState.PEN -> {
                    if (st.stroke.isNotEmpty()) st.ink[page] = st.ink[page].orEmpty() + InkStroke(st.inkColor.toArgb(), st.stroke.toList())
                    st.stroke.clear()
                }
                ShowState.LASER -> st.laser = null
            }
        }
    }
    androidx.compose.foundation.Canvas(modifier.then(input)) {
        val r = fit(size.width, size.height, aspect)
        fun at(p: Offset) = Offset(r[0] + p.x * r[2], r[1] + p.y * r[3])
        val pen = androidx.compose.ui.graphics.drawscope.Stroke(width = r[2] * 0.005f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        fun draw(pts: List<Offset>, color: Color) {
            if (pts.isEmpty()) return
            if (pts.size == 1) { drawCircle(color, pen.width / 2, at(pts[0])); return }
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(at(pts[0]).x, at(pts[0]).y); for (q in pts.drop(1)) at(q).let { lineTo(it.x, it.y) } }
            drawPath(path, color, style = pen)
        }
        st.ink[page]?.forEach { draw(it.points, Color(it.colorArgb)) }
        if (st.stroke.isNotEmpty()) draw(st.stroke, st.inkColor)
        st.laser?.let { l -> val c = at(l); drawCircle(InkRed.copy(alpha = 0.25f), r[2] * 0.018f, c); drawCircle(InkRed, r[2] * 0.008f, c) }
    }
}

/** Ink kept per deck between shows, as JSON in the app's files (keyed by the deck's draft key). */
private fun inkFile(ctx: Context, key: String) =
    java.io.File(java.io.File(ctx.filesDir, "ink").apply { mkdirs() }, key.replace(Regex("[^A-Za-z0-9-]"), "_") + ".json")

private fun loadInk(ctx: Context, key: String?, st: ShowState) {
    if (key == null) return
    quietly {
        val f = inkFile(ctx, key)
        if (!f.isFile) return
        val root = org.json.JSONObject(f.readText())
        for (name in root.keys()) {
            val page = name.toIntOrNull() ?: continue
            val arr = root.getJSONArray(name)
            val strokes = ArrayList<InkStroke>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i); val pts = o.getJSONArray("p")
                val points = ArrayList<Offset>()
                var j = 0
                while (j + 1 < pts.length()) { points += Offset(pts.getDouble(j).toFloat(), pts.getDouble(j + 1).toFloat()); j += 2 }
                if (points.isNotEmpty()) strokes += InkStroke(o.getInt("c"), points)
            }
            if (strokes.isNotEmpty()) st.ink[page] = strokes
        }
    }
}

private fun saveInk(ctx: Context, key: String, ink: Map<Int, List<InkStroke>>) {
    quietly {
        val root = org.json.JSONObject()
        for ((page, strokes) in ink) {
            if (strokes.isEmpty()) continue
            val arr = org.json.JSONArray()
            for (s in strokes) {
                val pts = org.json.JSONArray()
                for (p in s.points) { pts.put(p.x.toDouble()); pts.put(p.y.toDouble()) }
                arr.put(org.json.JSONObject().put("c", s.colorArgb).put("p", pts))
            }
            root.put(page.toString(), arr)
        }
        val f = inkFile(ctx, key)
        if (root.length() == 0) f.delete() else f.writeText(root.toString())
    }
}


/** Embedded audio/video on the current slide, over its poster picture; tapping plays or pauses it. */
@Composable
private fun MediaLayer(d: Deck, page: Int, step: Int, st: ShowState, modifier: Modifier, interactive: Boolean) {
    val slide = d.slides.getOrNull(page) ?: return
    val mediaShapes = slide.shapes.withIndex().filter { it.value.media != null && it.value.build <= step }
    if (mediaShapes.isEmpty()) return
    BoxWithConstraints(modifier) {
        val r = fit(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), d.shape)
        val density = androidx.compose.ui.platform.LocalDensity.current
        for ((idx, sh) in mediaShapes) {
            val key = "$page:$idx"
            Box(
                Modifier
                    .offset(with(density) { (r[0] + sh.x * r[2]).toDp() }, with(density) { (r[1] + sh.y * r[3]).toDp() })
                    .size(with(density) { (sh.w * r[2]).toDp() }, with(density) { (sh.h * r[3]).toDp() })
                    .graphicsLayer { rotationZ = sh.rotation },
            ) {
                SlideMedia(sh.media!!, playing = st.mediaPlaying[key] == true && st.blank == null, interactive = interactive,
                    onToggle = { st.toggleMedia(key) }, onEnded = { st.mediaPlaying[key] = false })
            }
        }
    }
}

/** One embedded clip: video in place of its poster, audio with a play button and progress; tap to play/pause, drag to seek. */
@Composable
private fun SlideMedia(media: SMedia, playing: Boolean, interactive: Boolean, onToggle: () -> Unit, onEnded: () -> Unit) {
    val ctx = LocalContext.current
    // The clip's bytes go to a cache file once; both players read from there.
    val file by produceState<java.io.File?>(null, media) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val ext = media.name.substringAfterLast('.', "").ifBlank { media.mime.substringAfterLast('/') }
                    .filter { it.isLetterOrDigit() }.take(8).ifBlank { "bin" }
                val dir = java.io.File(ctx.cacheDir, "slide-media").apply { mkdirs() }
                val f = java.io.File(dir, (media.name + media.bytes.size).hashCode().toString() + "." + ext)
                if (!f.isFile || f.length() != media.bytes.size.toLong()) f.writeBytes(media.bytes)
                f
            }.getOrNull()
        }
    }
    val playingNow by rememberUpdatedState(playing)
    var positionMs by remember(media) { mutableIntStateOf(0) }
    var durationMs by remember(media) { mutableIntStateOf(0) }
    var videoView by remember(media) { mutableStateOf<android.widget.VideoView?>(null) }
    val audio = remember(media) { if (media.isVideo) null else android.media.MediaPlayer() }
    DisposableEffect(media) {
        onDispose { quietly { audio?.release() } }
    }
    LaunchedEffect(file, audio) {
        val f = file ?: return@LaunchedEffect
        val player = audio ?: return@LaunchedEffect
        quietly {
            player.reset()
            player.setDataSource(f.path)
            player.setOnPreparedListener { durationMs = it.duration; if (playingNow) it.start() }
            player.setOnCompletionListener { onEnded() }
            player.prepareAsync()
        }
    }
    LaunchedEffect(playing, audio) {
        val player = audio ?: return@LaunchedEffect
        quietly { if (playing) player.start() else if (player.isPlaying) player.pause() }
    }
    // Keep the progress bar honest while it plays.
    LaunchedEffect(playing) {
        while (playing) {
            positionMs = runCatching { videoView?.currentPosition ?: audio?.currentPosition ?: positionMs }.getOrDefault(positionMs)
            if (durationMs <= 0) durationMs = runCatching { videoView?.duration ?: audio?.duration ?: 0 }.getOrDefault(0).coerceAtLeast(0)
            delay(400)
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (media.isVideo && file != null) {
            AndroidView(
                factory = { c ->
                    android.widget.VideoView(c).also { v ->
                        videoView = v
                        v.setVideoPath(file!!.path)
                        v.setOnPreparedListener { mp -> durationMs = mp.duration; if (playingNow) v.start() }
                        v.setOnCompletionListener { onEnded() }
                        v.setOnErrorListener { _, _, _ -> onEnded(); true }
                    }
                },
                update = { v ->
                    if (playing && !v.isPlaying) quietly { v.start() }
                    else if (!playing && v.isPlaying) quietly { v.pause() }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // A clear tap layer over the video surface (which would otherwise swallow the tap).
        if (interactive) Box(Modifier.fillMaxSize().clickable(
            onClickLabel = stringResource(if (playing) R.string.pause_media else R.string.play_media),
        ) { onToggle() })
        if (!playing || !media.isVideo) {
            Box(Modifier.align(Alignment.Center).size(52.dp)
                .background(Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (playing) R.string.pause_media else R.string.play_media),
                    tint = Color.White, modifier = Modifier.size(30.dp),
                )
            }
        }
        if (interactive && durationMs > 0 && (playing || positionMs > 0)) {
            ExSlider(
                value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                onValueChange = { v ->
                    val at = (v * durationMs).toInt()
                    positionMs = at
                    quietly { videoView?.seekTo(at); audio?.seekTo(at) }
                },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp),
            )
        }
    }
}

/** Every slide as a picture; tapping one goes there. */
@Composable
private fun SlideGrid(d: Deck, page: Int, go: (Int) -> Unit, close: () -> Unit) {
    MaterialTheme(colorScheme = `in`.visheshraghuvanshi.voffice.ui.theme.DarkScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF111111), contentColor = Color.White) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.all_slides), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ExIconButton(onClick = close) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                }
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(androidx.compose.foundation.lazy.grid.GridCells.Adaptive(220.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(d.slides.size) { i ->
                        Column(Modifier.clickable(onClickLabel = stringResource(R.string.go_to_slide_n, i + 1)) { go(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            SlideCanvas(d.slides[i], d, Modifier.fillMaxWidth().pickRing(i == page, androidx.compose.foundation.shape.RoundedCornerShape(6.dp), Color.Transparent), border = false)
                            Text("${i + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/** The dark ground under the controls of the show: they lie over the slides, and a slide can have any colour. */
private fun Modifier.showGround() = background(Color.Black.copy(alpha = 0.62f), androidx.compose.foundation.shape.RoundedCornerShape(24.dp))

/** Pen, eraser, laser, blank, grid, replay and save-ink buttons, for the slide show on this screen and the presenter view. */
@Composable
private fun ShowTools(st: ShowState, tint: Color, onPreview: () -> Unit, onSaveInkPdf: () -> Unit, onSaveInkPng: () -> Unit) {
    @Composable fun toggle(on: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, click: () -> Unit) =
        androidx.compose.material3.IconToggleButton(on, { click() }, colors = androidx.compose.material3.IconButtonDefaults.iconToggleButtonColors(contentColor = tint, checkedContentColor = Color.Black, checkedContainerColor = Color.White)) { Icon(icon, label) }
    toggle(st.tool == ShowState.PEN, Icons.Rounded.Draw, stringResource(R.string.pen)) { st.toggle(ShowState.PEN) }
    toggle(st.tool == ShowState.ERASER, Icons.Rounded.CleaningServices, stringResource(R.string.annot_eraser)) { st.toggle(ShowState.ERASER) }
    toggle(st.tool == ShowState.LASER, Icons.Rounded.AdsClick, stringResource(R.string.laser_pointer)) { st.toggle(ShowState.LASER) }
    if (st.ink.values.any { it.isNotEmpty() }) {
        var saveMenu by remember { mutableStateOf(false) }
        Box {
            ExIconButton(onClick = { saveMenu = true }) { Icon(Icons.Rounded.Save, stringResource(R.string.save_ink), tint = tint) }
            DropdownMenu(saveMenu, { saveMenu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.save_annotated_pdf)) },
                    onClick = { saveMenu = false; onSaveInkPdf() })
                DropdownMenuItem(text = { Text(stringResource(R.string.save_annotated_image)) },
                    onClick = { saveMenu = false; onSaveInkPng() })
            }
        }
        // Clearing all ink deletes it from the saved ink file too, so it asks first (the slide's own ink has Clear in the ink bar).
        var askClear by remember { mutableStateOf(false) }
        ExIconButton(onClick = { askClear = true }) { Icon(Icons.Rounded.LayersClear, stringResource(R.string.clear_ink), tint = tint) }
        if (askClear) androidx.compose.material3.AlertDialog(onDismissRequest = { askClear = false },
            title = { Text(stringResource(R.string.clear_ink_title)) }, text = { Text(stringResource(R.string.clear_ink_body)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { askClear = false; st.ink.clear() }) { Text(stringResource(R.string.clear_ink), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { askClear = false }) { Text(stringResource(R.string.cancel)) } })
    }
    toggle(st.blank == Color.Black, Icons.Rounded.DarkMode, stringResource(R.string.black_screen)) { st.blankWith(Color.Black) }
    toggle(st.blank == Color.White, Icons.Rounded.LightMode, stringResource(R.string.white_screen)) { st.blankWith(Color.White) }
    ExIconButton(onClick = onPreview) { Icon(Icons.Rounded.Replay, stringResource(R.string.preview_transition), tint = tint) }
    ExIconButton(onClick = { st.grid = true }) { Icon(Icons.Rounded.GridView, stringResource(R.string.all_slides), tint = tint) }
}

/** Pen colours, undo and clear for this slide, shown while the pen or eraser is on. */
@Composable
private fun InkBar(st: ShowState, page: Int, tint: Color) {
    if (st.tool != ShowState.PEN && st.tool != ShowState.ERASER) return
    // It wraps on a phone: the last colour, Undo and Clear were off the screen.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.showGround().padding(horizontal = 8.dp, vertical = 2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val names = listOf(R.string.ink_red, R.string.ink_blue, R.string.ink_green, R.string.ink_orange,
            R.string.ink_purple, R.string.ink_black, R.string.ink_white)
        InkColors.forEachIndexed { i, c ->
            // A 48dp touch area round a 30dp dot (26dp was hard to hit while presenting); the chosen colour is said as selected.
            val on = st.inkColor == c
            val desc = stringResource(names[i])
            Box(
                Modifier.size(48.dp)
                    .semantics { selected = on; contentDescription = desc }
                    .clickable(onClickLabel = stringResource(names[i]), role = androidx.compose.ui.semantics.Role.RadioButton) { st.inkColor = c; if (st.tool == ShowState.ERASER) st.tool = ShowState.PEN },
                contentAlignment = Alignment.Center,
            ) {
                // The ring of the chosen colour has a gap to the dot: a white ring on the white dot could not be seen.
                val round = androidx.compose.foundation.shape.CircleShape
                Box(Modifier.size(38.dp).then(if (on) Modifier.border(2.5.dp, tint, round) else Modifier), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(28.dp).background(c, round).border(1.5.dp, tint.copy(alpha = 0.9f), round))
                }
            }
        }
        ExIconButton(onClick = { st.undoStroke(page) }, enabled = st.ink[page].orEmpty().isNotEmpty()) {
            Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo_stroke), tint = tint)
        }
        ExIconButton(onClick = { st.ink.remove(page) }, enabled = st.ink[page].orEmpty().isNotEmpty()) {
            Icon(Icons.Rounded.LayersClear, stringResource(R.string.clear_slide_ink), tint = tint)
        }
    }
}

/** Fraction rectangle (x, y, w, h) around [shapes]. */
private fun boxOf(shapes: List<SShape>): SlideRect =
    if (shapes.isEmpty()) SlideRect(0f, 0f, 1f, 1f) else { val x = shapes.minOf { it.x }; val y = shapes.minOf { it.y }
        SlideRect(x, y, shapes.maxOf { it.x + it.w } - x, shapes.maxOf { it.y + it.h } - y) }

/** An animated GIF picture (more than one frame is checked only when it is played). */
private fun isGif(sh: SShape): Boolean = sh.image?.let { p -> p.bytes.size > 6 && p.bytes[0] == 'G'.code.toByte() && p.bytes[1] == 'I'.code.toByte() && p.bytes[2] == 'F'.code.toByte() } == true

/**
 * A slide made ready for the slide show: its animations laid out in time ([SlideTimeline], from the Rust core) and its shapes split
 * into what never moves (the background and the shapes under the first animated one or GIF picture, drawn as one cached picture) and
 * layers in drawing order: one per animated shape and one per paragraph that comes in on its own, each drawn on its own so it can
 * fade, move, grow and turn; one per GIF picture, which plays its frames; and the still shapes between them. One per slide object.
 */
class SlidePlay private constructor(val slide: SlideM) {
    /** A layer. [key] and [para] name the look it follows ([SlideShapeState]; null: it is still), and [draws] says what it draws of its shapes. */
    class Part(val key: Int?, val para: Int, val slide: SlideM, val gifs: List<Picture>, val draws: ShapePart = ShapePart(), val byPiece: Boolean = false) {
        private val whole = boxOf(slide.shapes)
        private var own: SlideRect? = null
        /** The box that the layer grows, turns and is uncovered in: of the shape, or of its paragraph. */
        fun box(d: Deck): SlideRect = if (para < 0) whole else own ?: run {
            val b = slide.shapes.firstNotNullOfOrNull { Pptx.paragraphBox(it, para, d.wPt, d.hPt, d.wPt) }
            (b?.let { SlideRect(it.left, it.top, it.width(), it.height()) } ?: whole).also { own = it }
        }
    }
    val anims = SlideFx.animsOf(slide)
    private val keys = slide.shapes.mapNotNull { it.key }.distinct().map { it.toUInt() }
    // With a fault in the timing, the slide still shows, with all of its shapes.
    private val timeline: SlideTimeline? = if (anims.isEmpty()) null else runCatching {
        val texts = if (anims.none { it.by.toInt() != 0 }) emptyList() else slide.shapes.flatMap { sh -> sh.lines.mapNotNull { l -> sh.key?.let { SlideText(it.toUInt(), l.at, l.text, l.prefix) } } }
        SlideTimeline.withText(anims, keys, texts)
    }.getOrNull()
    private val calm: SlideTimeline? by lazy { if (anims.isEmpty()) null else runCatching { SlideTimeline.calm(anims, keys) }.getOrNull() }
    /** Clicks the slide's animations take before the next slide. */
    val clicks: Int = timeline?.clicks()?.toInt() ?: slide.clicks
    val base: SlideM
    val parts: List<Part>
    init {
        val animated = anims.map { it.key.toInt() }.toSet()
        val paras = timeline?.stateBefore().orEmpty().filter { it.para >= 0 }.groupBy({ it.key.toInt() }, { it.para })
        val pieces = timeline?.textBefore().orEmpty().map { id(it.key.toInt(), it.para) }.toSet()
        fun special(sh: SShape) = sh.key in animated || isGif(sh)
        val first = slide.shapes.indexOfFirst(::special)
        if (first < 0) { base = slide; parts = emptyList() }
        else {
            base = SlideM(slide.shapes.subList(0, first), slide.bg, slide.notes, slide.transition, slide.hidden)
            val out = ArrayList<Part>(); var run = ArrayList<SShape>(); var runKey: Int? = null
            fun flush() {
                if (run.isNotEmpty()) {
                    val layer = SlideM(run, slide.bg, layer = true); val own = paras[runKey].orEmpty()
                    out += Part(runKey, -1, layer, run.filter(::isGif).mapNotNull { it.image }, ShapePart(skip = own.toSet()))
                    own.sorted().forEach { p -> out += Part(runKey, p, layer, emptyList(), ShapePart(only = p), id(runKey!!, p) in pieces) }
                }
                run = ArrayList()
            }
            for (sh in slide.shapes.subList(first, slide.shapes.size)) {
                val k = sh.key?.takeIf { it in animated }
                // A GIF that is not animated is a layer of its own; an animated shape's GIF stays in its shape's layer.
                if (k != runKey || (k == null && isGif(sh)) || (k == null && run.isNotEmpty() && (isGif(run.last()) || run.last().key in animated))) { flush(); runKey = k }
                run += sh
            }
            flush(); parts = out
        }
    }
    /** How long the animations of [click] run (0 = those that play when the slide opens). One with no end counts as one time. */
    fun duration(click: Int): Int = timeline?.clickDurationMs(click.toUInt())?.toInt() ?: 0
    /** An effect of [click] or of a click before it has no end. */
    fun runsOn(click: Int): Boolean = timeline?.runsOn(click.toUInt()) ?: false
    /**
     * The look of every animated shape and paragraph [t] ms into [click]: [DONE] when all of it has played, [BEFORE] when nothing has
     * started. [still]: with fades in place of movement.
     */
    fun states(click: Int, t: Int, still: Boolean = false, taps: List<SlideTap> = emptyList()): Map<Long, SlideShapeState> {
        val line = (if (still) calm else timeline) ?: return emptyMap()
        val all = if (t == BEFORE) line.stateBefore() else line.look(click.coerceAtLeast(0).toUInt(), ms(t), taps)
        return all.associateBy { id(it.key.toInt(), it.para) }
    }
    /** The runs of the paragraphs that go by word or by letter, at the moment of [states]. With fades in place of movement there are none. */
    fun runs(click: Int, t: Int, taps: List<SlideTap> = emptyList()): Map<Long, List<SlideRun>> {
        val line = timeline ?: return emptyMap()
        val all = if (t == BEFORE) line.textBefore() else line.textAt(click.coerceAtLeast(0).toUInt(), ms(t), taps)
        return all.associate { id(it.key.toInt(), it.para) to it.runs }
    }
    private fun ms(t: Int): UInt = if (t == DONE) UInt.MAX_VALUE else t.coerceAtLeast(0).toUInt()

    /** The effects of [tap] run for this long. One with no end counts as one time. */
    fun duration(tap: SlideTap): Int = timeline?.tapMs(tap.on, tap.click)?.toInt() ?: 0
    fun runsOn(tap: SlideTap): Boolean = timeline?.tapRunsOn(tap.on, tap.click) ?: false
    private val boxes by lazy {
        val on = anims.mapNotNull { it.on }.toSet()
        slide.shapes.mapNotNull { sh -> sh.key?.toUInt()?.takeIf { it in on }?.let { documents.core.SlideBox(it, SlideRect(sh.x, sh.y, sh.w, sh.h), sh.rotation) } }
    }
    /** [taps] with one more when a tap at [at] (fractions of the slide) after [click] clicks starts effects; null when it does not. */
    fun tapped(at: Offset, aspect: Float, click: Int, taps: List<SlideTap>): List<SlideTap>? {
        if (boxes.isEmpty()) return null
        val c = click.coerceIn(0, clicks).toUInt()
        val on = timeline?.tapped(at.x, at.y, aspect, boxes, c, UInt.MAX_VALUE, taps.map { it.copy(tMs = UInt.MAX_VALUE) }) ?: return null
        return timeline.tap(taps, on, c)
    }

    /**
     * Gets the slide ready to show at [wPx] pixels wide, off the main thread: the still picture of [base] and every picture of the
     * layers decoded at the size they are drawn, so that moving to the slide shows it at once (before: the background alone for a
     * moment while the slide was drawn, a flash at every slide).
     */
    fun prepare(d: Deck, wPx: Int) {
        if (wPx <= 0) return
        SlideBitmaps.render(base, d, wPx)
        val h = wPx * d.hPt / d.wPt
        val rec = android.graphics.Picture()
        for (p in parts) { Pptx.draw(rec.beginRecording(wPx, h.toInt().coerceAtLeast(1)), p.slide, wPx.toFloat(), h, d.wPt, part = p.draws); rec.endRecording() }
    }

    companion object {
        const val DONE = Int.MAX_VALUE
        const val BEFORE = -1
        /** The name of a layer in [states]. */
        fun id(key: Int, para: Int): Long = (key.toLong() shl 20) + para
        private val cache = java.util.WeakHashMap<SlideM, SlidePlay>()
        fun of(s: SlideM): SlidePlay = synchronized(cache) { cache.getOrPut(s) { SlidePlay(s) } }
    }
}

/** One layer of slide shapes drawn straight onto the screen (recorded once; moving it only changes the layer's properties). */
@Composable
private fun ShapesLayer(slide: SlideM, d: Deck, modifier: Modifier, part: ShapePart = ShapePart()) {
    // One drawing function per slide: a new one at each recomposition (every frame of a transition) drew the whole layer again.
    val draw = remember(slide, d, part) { val f: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
        drawIntoCanvas { c -> Pptx.draw(c.nativeCanvas, slide, size.width, size.height, d.wPt, part = part) } }; f }
    androidx.compose.foundation.Canvas(modifier, onDraw = draw)
}

/** A paragraph whose text goes by word or by letter: only the runs that are on their way are drawn on their own. */
@Composable
private fun PiecesLayer(part: SlidePlay.Part, d: Deck, modifier: Modifier, runs: () -> List<SlideRun>?) {
    val text = remember(part, d) { arrayOfNulls<Pair<androidx.compose.ui.geometry.Size, `in`.visheshraghuvanshi.voffice.office.PieceText?>>(1) }
    androidx.compose.foundation.Canvas(modifier) {
        val now = runs() ?: return@Canvas
        val laid = text[0]?.takeIf { it.first == size }
            ?: (size to `in`.visheshraghuvanshi.voffice.office.PieceText.of(part.slide, part.para, size.width, size.height, d.wPt)).also { text[0] = it }
        drawIntoCanvas { c -> laid.second?.draw(c.nativeCanvas, now) }
    }
}

/**
 * A layer with animated GIF pictures: their frames play for as long as the slide is shown, as in PowerPoint and Impress (the slide
 * view and exports show the first frame). With animations turned off, the first frame stays.
 */
@Composable
private fun GifLayer(part: SlidePlay.Part, d: Deck, modifier: Modifier) {
    class Gif(val pic: Picture, val anim: android.graphics.drawable.AnimatedImageDrawable, val frame: android.graphics.Bitmap)
    val gifs by androidx.compose.runtime.produceState<List<Gif>>(emptyList(), part) {
        val decoded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            part.gifs.distinct().mapNotNull { p -> runCatching {
                // Decoded at most 960 px on its longer side: the frames are drawn again many times a second.
                val src = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(p.bytes))
                val dr = android.graphics.ImageDecoder.decodeDrawable(src) { dec, info, _ ->
                    dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val big = maxOf(info.size.width, info.size.height)
                    if (big > 960) dec.setTargetSize((info.size.width * 960L / big).toInt().coerceAtLeast(1), (info.size.height * 960L / big).toInt().coerceAtLeast(1))
                }
                val a = dr as? android.graphics.drawable.AnimatedImageDrawable ?: return@runCatching null
                val w = a.intrinsicWidth.coerceAtLeast(1); val h = a.intrinsicHeight.coerceAtLeast(1)
                a.setBounds(0, 0, w, h); a.repeatCount = android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE
                Gif(p, a, createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888))
            }.getOrNull() }
        }
        value = decoded
        try { kotlinx.coroutines.awaitCancellation() } finally { decoded.forEach { quietly { it.anim.stop() } } }
    }
    val reduced = LocalReducedMotion.current
    val clock = remember(part) { mutableLongStateOf(0L) }
    LaunchedEffect(gifs, reduced) {
        if (gifs.isEmpty() || reduced) return@LaunchedEffect
        gifs.forEach { quietly { it.anim.start() } }
        val start = withFrameMillis { it }
        // GIF frames last 20 ms or more: about 50 pictures a second is enough, and it halves the work on 120 Hz screens.
        while (true) { val now = withFrameMillis { it } - start; if (now - clock.longValue >= 20) clock.longValue = now }
    }
    androidx.compose.foundation.Canvas(modifier) {
        clock.longValue   // read: a new frame of the GIFs draws the layer again
        val frames = HashMap<Picture, android.graphics.Bitmap>()
        for (g in gifs) quietly {
            g.frame.eraseColor(0); g.anim.draw(android.graphics.Canvas(g.frame))
            frames[g.pic] = g.frame
        }
        drawIntoCanvas { c -> Pptx.draw(c.nativeCanvas, part.slide, size.width, size.height, d.wPt, frames, part.draws) }
    }
}

/** The transition of [s] as played: its own, or one made from the kind alone for slides read without one. */
private fun transitionOf(s: SlideM?): SlideTransition = s?.fx ?: SlideFx.transition(s?.transition ?: Transitions.NONE)
private fun lengthOf(t: SlideTransition): Int =
    if (t.kind.toInt() == Transitions.NONE || t.kind.toInt() == Transitions.CUT) 0
    else t.durationMs.toInt().takeIf { it > 0 } ?: runCatching { slideTransitionDefaultMs(t.kind).toInt() }.getOrDefault(700)
/** Kinds Random picks from, each with a direction. */
private val RandomKinds = listOf(Transitions.FADE, Transitions.PUSH, Transitions.WIPE, Transitions.COVER, Transitions.ZOOM, Transitions.SPLIT, Transitions.REVEAL, Transitions.DISSOLVE)

/** Applies one slide's part of a transition frame (opacity, move, zoom and the visible part) to its layer. */
private fun Modifier.transitionLayer(layer: () -> documents.core.SlideLayer?): Modifier = graphicsLayer {
    val l = layer() ?: return@graphicsLayer
    alpha = l.opacity; translationX = l.dx * size.width; translationY = l.dy * size.height; scaleX = l.scale; scaleY = l.scale
}.drawWithContent {
    val l = layer()
    if (l == null) drawContent()
    else clipRect(l.clipL * size.width, l.clipT * size.height, l.clipR * size.width, l.clipB * size.height) { this@drawWithContent.drawContent() }
}

/**
 * The slide on show, entering with its own transition (every kind, for its length and in its direction; Morph moves the shapes the
 * two slides share). Going back plays the transition of the slide being left in reverse. When animations are turned off on the
 * device, the slides fade and nothing moves. With [entering], the slide that is there first comes in too, over black.
 *
 * The slides stay in the same place in the layout before, during and after a transition, so a slide is never built again when its
 * transition ends: its animations do not start again and its picture is not drawn again. The slides next to it are drawn ahead.
 */
@Composable
fun TransitionStage(d: Deck, page: Int, step: Int = Int.MAX_VALUE, replayKey: Int = 0, entering: Boolean = true, taps: List<SlideTap> = emptyList()) {
    val reduced = LocalReducedMotion.current
    fun played(s: SlideM?): SlideTransition {
        val src = transitionOf(s); val kind = src.kind.toInt()
        return when {
            lengthOf(src) == 0 -> src
            reduced -> SlideFx.transition(Transitions.FADE, minOf(lengthOf(src), 700), advanceAfterMs = src.advanceAfterMs?.toInt())
            kind == Transitions.RANDOM -> { val k = RandomKinds.random()
                SlideFx.transition(k, src.durationMs.toInt(), if (k == Transitions.REVEAL) (0..1).random() else (0..3).random(), src.advanceAfterMs?.toInt()) }
            else -> src
        }
    }
    var shown by remember { mutableIntStateOf(page) }
    var from by remember { mutableIntStateOf(-1) }
    var back by remember { mutableStateOf(false) }
    var t by remember { mutableStateOf(played(d.slides.getOrNull(page))) }
    val progress = remember { androidx.compose.runtime.mutableFloatStateOf(if (entering && lengthOf(t) > 0) 0f else 1f) }
    // The slide that was here when this stage came to the screen has its end look, when the show was already on.
    var settled by remember { mutableStateOf(!entering) }
    // The step of the slide on show, and of the one that leaves it.
    val lastStep = remember { intArrayOf(step) }
    var leftAt by remember { mutableIntStateOf(0) }
    val lastTaps = remember { arrayOf(taps) }
    var leftTaps by remember { mutableStateOf<List<SlideTap>>(emptyList()) }
    var lastReplay by remember { mutableIntStateOf(replayKey) }
    if (page != shown || replayKey != lastReplay) {
        // A replay re-enters the same slide from the one before it (or from black on the first slide).
        val replaying = page == shown
        lastReplay = replayKey
        back = !replaying && page < shown
        from = if (replaying) page - 1 else shown
        leftAt = if (replaying) Int.MAX_VALUE else lastStep[0]
        leftTaps = if (replaying) emptyList() else lastTaps[0]
        shown = page; settled = back
        t = played(d.slides.getOrNull(if (back) from else page))
        progress.floatValue = if (lengthOf(t) == 0) 1f else 0f
    }
    // A click while the slide still comes in: the slide is there at once, and the click plays.
    lastTaps[0] = taps
    if (step != lastStep[0]) { if (page == shown && from != page && progress.floatValue > 0f) progress.floatValue = 1f; lastStep[0] = step }
    val ms = lengthOf(t)
    LaunchedEffect(shown, replayKey) {
        if (progress.floatValue < 1f) {
            val start = withFrameMillis { it }
            while (true) { val now = withFrameMillis { it }; val p = (now - start).toFloat() / ms; if (p >= 1f || progress.floatValue >= 1f) break; progress.floatValue = p }
        }
        progress.floatValue = 1f; from = -1
    }
    // Only the start and the end of a transition change what is laid out; the frames between only move and clip the layers.
    val running by remember { androidx.compose.runtime.derivedStateOf { progress.floatValue < 1f } }
    val kind = t.kind.toInt()
    val frame = remember(t, back) { androidx.compose.runtime.derivedStateOf {
        val p = progress.floatValue
        if (p >= 1f) null else runCatching { slideTransitionFrame(t.kind, t.direction, if (back) 1f - p else p) }.getOrNull()
    } }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val r = fit(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), d.shape)
        val density = androidx.compose.ui.platform.LocalDensity.current
        // The slide on show and the ones before and after it are drawn ahead, at the size they are shown.
        val wPx = SlideBitmaps.bucket(r[2].toInt())
        LaunchedEffect(shown, wPx) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                for (i in listOf(shown, shown + 1, shown - 1)) d.slides.getOrNull(i)?.let { s -> quietly { SlidePlay.of(s).prepare(d, wPx) } }
            }
        }
        Box(Modifier.size(with(density) { r[2].toDp() }, with(density) { r[3].toDp() }).clipToBounds()) {
            val stepOf = { i: Int -> if (i == shown) step else leftAt }
            val leaving = from.takeIf { it in d.slides.indices && running }
            if (leaving != null && kind == Transitions.MORPH) {
                val (a, b) = if (back) d.slides[shown] to d.slides[leaving] else d.slides[leaving] to d.slides[shown]
                // A shape that is not there at that moment (its entrance comes later, or it has left) has no part in the morph.
                fun seen(s: SlideM, i: Int): (Int) -> Boolean {
                    val p = SlidePlay.of(s)
                    val st = if (i == shown && !back) p.states(0, SlidePlay.BEFORE) else p.states(stepOf(i).coerceIn(0, p.clicks), SlidePlay.DONE, taps = if (i == shown) emptyList() else leftTaps)
                    return { k -> st[SlidePlay.id(k, -1)]?.let { it.visible && it.opacity > 0f } ?: true }
                }
                MorphStage(a, b, d, seen(a, if (back) shown else leaving), seen(b, if (back) leaving else shown)) { val p = progress.floatValue; if (back) 1f - p else p }
            } else {
                // Forward: the leaving slide is the frame's outgoing one. Back: the frame runs backwards with the roles swapped.
                // A replay of the first slide enters over black, with no slide leaving.
                val outgoing = if (leaving == null) null else if (back) shown else leaving
                val incoming = if (leaving == null) shown else if (back) leaving else shown
                val incomingOnTop = remember(t) { runCatching { slideTransitionFrame(t.kind, t.direction, 0.5f).incomingOnTop }.getOrDefault(true) }
                val order = when { outgoing == null -> listOf(incoming); incomingOnTop -> listOf(outgoing, incoming); else -> listOf(incoming, outgoing) }
                for (i in order) key(i) {
                    val isOut = i == outgoing
                    Box(Modifier.fillMaxSize().transitionLayer { frame.value?.let { if (isOut) it.outgoing else it.incoming } }) {
                        BuildStage(d.slides[i], d, stepOf(i), Modifier.fillMaxSize(), waiting = i == shown && running,
                            replayKey = replayKey, settled = i != shown || settled, taps = if (i == shown) taps else leftTaps)
                    }
                }
            }
        }
    }
}

/**
 * Morph from [a] to [b] at [p] (0..1): shapes the two slides share (same name, else same text) move and resize from where they were
 * to where they go, crossfading; the others fade out or in, over a crossfade of the two backgrounds. [p] is read while drawing, so
 * the frames only move the layers.
 */
@Composable
private fun MorphStage(a: SlideM, b: SlideM, d: Deck, inA: (Int) -> Boolean, inB: (Int) -> Boolean, p: () -> Float) {
    class Unit(val slide: SlideM, val name: String, val text: String, val box: SlideRect, val pic: String, val look: String)
    class Morph(val baseA: SlideM, val baseB: SlideM, val ua: List<Unit>, val ub: List<Unit>, val pairs: List<Pair<Int, Int>>)
    val m = remember(a, b) {
        fun units(s: SlideM, seen: (Int) -> Boolean) = s.shapes.filter { it.key != null && it.place == null && seen(it.key!!) }.groupBy { it.key!! }.values.map { g ->
            Unit(SlideM(g, s.bg, layer = true), g.firstNotNullOfOrNull { it.name }.orEmpty(), g.joinToString("\n") { sh -> sh.lines.joinToString("\n") { it.words } }.trim(), boxOf(g),
                // The same picture (same bytes), and a shape of the same kind and colour with no text, match too, as in PowerPoint.
                g.mapNotNull { it.image }.joinToString("|") { "${it.bytes.size}:${it.bytes.contentHashCode()}" },
                if (g.size == 1 && g[0].image == null && g[0].lines.all { it.words.isBlank() } && g[0].table == null && g[0].chart == null) "${g[0].geom}:${g[0].fill}:${g[0].line}" else "") }
        val ua = units(a, inA); val ub = units(b, inB)
        val pairs = ArrayList<Pair<Int, Int>>()
        quietly {
            // First by name, then the rest by equal text, then by the same picture, then by the same kind of shape.
            slideMorphPairs(ua.map { SlideNamedRect(it.name, it.box) }, ub.map { SlideNamedRect(it.name, it.box) }).forEach { pairs += it.from.toInt() to it.to.toInt() }
            for (by in listOf<(Unit) -> String>({ it.text }, { it.pic }, { it.look })) {
                val ra = ua.indices.filter { i -> pairs.none { it.first == i } }; val rb = ub.indices.filter { j -> pairs.none { it.second == j } }
                slideMorphPairs(ra.map { SlideNamedRect(by(ua[it]), ua[it].box) }, rb.map { SlideNamedRect(by(ub[it]), ub[it].box) }).forEach { pairs += ra[it.from.toInt()] to rb[it.to.toInt()] }
            }
        }
        Morph(SlideM(a.shapes.filter { it.key == null }, a.bg), SlideM(b.shapes.filter { it.key == null }, b.bg), ua, ub, pairs)
    }
    fun e(): Float { val v = p(); return runCatching { slideEase(v) }.getOrDefault(v) }
    @Composable fun place(u: Unit, at: () -> SlideRect, alpha: () -> Float) = ShapesLayer(u.slide, d, Modifier.fillMaxSize().graphicsLayer {
        val r = at()
        this.alpha = alpha()
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(u.box.x, u.box.y)
        scaleX = if (u.box.w > 0f) r.w / u.box.w else 1f; scaleY = if (u.box.h > 0f) r.h / u.box.h else 1f
        translationX = (r.x - u.box.x) * size.width; translationY = (r.y - u.box.y) * size.height
    })
    Box(Modifier.fillMaxSize()) {
        SlideCanvas(m.baseA, d, Modifier.fillMaxSize(), border = false, sync = true)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = e() }) { SlideCanvas(m.baseB, d, Modifier.fillMaxSize(), border = false, sync = true) }
        m.ua.forEachIndexed { i, u -> if (m.pairs.none { it.first == i }) place(u, { u.box }, { 1f - e() }) }
        m.ub.forEachIndexed { j, u -> if (m.pairs.none { it.second == j }) place(u, { u.box }, { e() }) }
        for ((i, j) in m.pairs) {
            val at = { runCatching { slideLerpRect(m.ua[i].box, m.ub[j].box, e()) }.getOrDefault(m.ub[j].box) }
            place(m.ua[i], at, { 1f - e() }); place(m.ub[j], at, { e() })
        }
    }
}

/** Shows only the part of the layer that has been uncovered so far (Wipe, Split, Wheel); [box] is the box of the shape. */
private fun Modifier.uncovered(box: SlideRect, state: () -> SlideShapeState?): Modifier = drawWithContent {
    val s = state()
    if (s == null || (s.clipL <= 0f && s.clipT <= 0f && s.clipR >= 1f && s.clipB >= 1f && s.wedge >= 1f)) { drawContent(); return@drawWithContent }
    val l = box.x * size.width; val t = box.y * size.height; val w = box.w * size.width; val h = box.h * size.height
    if (s.wedge < 1f) {
        val c = Offset(l + w / 2, t + h / 2); val r = maxOf(w, h)
        val pie = androidx.compose.ui.graphics.Path().apply {
            moveTo(c.x, c.y); arcTo(androidx.compose.ui.geometry.Rect(c, r), -90f, 360f * s.wedge, false); close()
        }
        if (s.wedge > 0f) clipPath(pie) { this@drawWithContent.drawContent() }
    } else clipRect(l + s.clipL * w, t + s.clipT * h, l + s.clipR * w, t + s.clipB * h) { this@drawWithContent.drawContent() }
}

/** The start of a tap whose effects are over. */
private const val OVER = Long.MIN_VALUE

/**
 * A slide after [step] clicks, its animations played by the Rust core's timeline: entrances, emphasis, exits and paths, each shape or
 * paragraph fading, moving, growing or turning as the timeline says. Going forward one click plays that click's effects for their real
 * length; the effects that start by themselves play when the slide opens, once it is no longer [waiting] for its transition. Going back
 * or jumping shows the end state at once, and so does a slide that comes to the screen [settled]. Effects without an end go on for as
 * long as the slide is there. Each of the [taps] on a shape plays its effects from the moment it is new. With animations turned off on the device, shapes fade and nothing moves. Animated GIF pictures play.
 */
@Composable
fun BuildStage(s: SlideM, d: Deck, step: Int, modifier: Modifier = Modifier, waiting: Boolean = false, replayKey: Int = 0, settled: Boolean = false,
               taps: List<SlideTap> = emptyList()) {
    val play = remember(s) { SlidePlay.of(s) }
    if (play.parts.isEmpty()) { SlideCanvas(s, d, modifier, border = false, sync = true); return }
    val reduced = LocalReducedMotion.current
    val click = step.coerceIn(0, play.clicks)
    /** What is on the screen: the click, the time in it, and whether its effects play now. One object for each run of the slide. */
    class Run { var click by mutableIntStateOf(if (settled) click else -1); val time = mutableIntStateOf(SlidePlay.DONE); var playing by mutableStateOf(false)
        /** The frame that the click began with, and the first frame of each tap; those that were there before this stage are over. */
        var begin = -1L; val tapped = HashMap<UInt, Long>().also { m -> if (settled) taps.forEach { m[it.id] = OVER } }
        /** The taps with the time since each of them. */
        var taps by mutableStateOf(if (settled) taps.map { it.copy(tMs = UInt.MAX_VALUE) } else emptyList())
    }
    val run = remember(s, replayKey) { Run() }
    if (run.click != click) {
        run.playing = click == run.click + 1 && (play.duration(click) > 0 || waiting)
        run.time.intValue = if (run.playing) (if (click == 0) SlidePlay.BEFORE else 0) else SlidePlay.DONE
        run.click = click; run.begin = -1L
    }
    LaunchedEffect(run, click, waiting, reduced, taps) {
        if (waiting) return@LaunchedEffect
        val len = play.duration(click); val endless = play.runsOn(click) && !reduced
        if (run.playing) run.time.intValue = maxOf(run.time.intValue.takeIf { run.begin >= 0 } ?: 0, 0)
        while (true) {
            var more = run.playing || endless
            if (more) {
                val now = withFrameMillis { it }
                if (run.begin < 0) run.begin = now - if (run.playing) 0 else len
                val e = (now - run.begin).toInt()
                if (e >= len) { run.playing = false; more = endless }
                run.time.intValue = if (more) e else SlidePlay.DONE
            }
            if (taps.isNotEmpty() || run.taps.isNotEmpty()) {
                val now = if (taps.all { run.tapped[it.id] == OVER }) 0 else withFrameMillis { it }
                run.taps = taps.map { tap ->
                    val since = run.tapped.getOrPut(tap.id) { now }
                    val e = if (since == OVER) Int.MAX_VALUE.toLong() else now - since
                    val over = e >= play.duration(tap) && (reduced || !play.runsOn(tap))
                    if (over) run.tapped[tap.id] = OVER else more = true
                    tap.copy(tMs = if (over) UInt.MAX_VALUE else e.toUInt())
                }
            }
            if (!more) break
        }
    }
    val states = remember(run, reduced) { androidx.compose.runtime.derivedStateOf { play.states(run.click, run.time.intValue, still = reduced, taps = run.taps) } }
    val runs = remember(run) { androidx.compose.runtime.derivedStateOf { play.runs(run.click, run.time.intValue, run.taps) } }
    Box(modifier.aspectRatio(d.shape).clipToBounds()) {
        SlideCanvas(play.base, d, Modifier.fillMaxSize(), border = false, sync = true)
        for (part in play.parts) {
            val k = part.key
            val m = if (k == null) Modifier.fillMaxSize() else {
                val box = part.box(d); val id = SlidePlay.id(k, part.para)
                val look = remember(states, id) { androidx.compose.runtime.derivedStateOf { states.value[id] } }
                Modifier.fillMaxSize().graphicsLayer {
                    val st = look.value ?: return@graphicsLayer
                    alpha = if (st.visible) st.opacity.coerceIn(0f, 1f) else 0f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(box.x + box.w / 2, box.y + box.h / 2)
                    translationX = st.dx * size.width; translationY = st.dy * size.height
                    scaleX = st.scale; scaleY = st.scale; rotationZ = st.rotationDeg
                }.uncovered(box) { look.value }.graphicsLayer {}   // the inner layer keeps the drawn shape: uncovering it does not draw it again
            }
            if (part.byPiece && !reduced) PiecesLayer(part, d, m) { runs.value[SlidePlay.id(part.key!!, part.para)] }
            else if (part.gifs.isNotEmpty()) GifLayer(part, d, m) else ShapesLayer(part.slide, d, m, part.draws)
        }
    }
}

private fun clock(s: Long) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

/**
 * The slide show. With a second display connected, the audience sees the slides there and this screen becomes the presenter view
 * (current and next slide, speaker notes, timer); without one, it shows the slides full screen and the presenter view is one tap
 * (or the N key) away, for rehearsing. Arrows / Page keys / Space / Enter move, Home / End jump, Esc ends.
 */
@Composable
fun SlideShow(d: Deck, start: Int, onPage: (Int) -> Unit, onExit: () -> Unit, inkKey: String? = null, deckTitle: String = "presentation",
              /** The place of each slide of [d] in the file, when the show leaves slides out: links name those. */
              places: List<Int> = d.slides.indices.toList()) {
    // A deck with no slides has nothing to show.
    if (d.slides.isEmpty()) { LaunchedEffect(Unit) { onExit() }; return }
    var page by remember { mutableIntStateOf(start.coerceIn(0, d.slides.lastIndex)) }
    // Clicks shown on this slide: shapes set to appear on click come in one per step before the next slide.
    var step by remember { mutableIntStateOf(0) }
    var presenter by remember { mutableStateOf(false) }
    // The show has just started: its first slide comes in with its transition. Later, a change to the presenter view and back must not play it again.
    var fresh by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(lengthOf(transitionOf(d.slides[page])) + 500L); fresh = false }
    // The last move went back: the slide has its end look.
    var wentBack by remember { mutableStateOf(false) }
    var replayKey by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Ink from an earlier show of this deck comes back, and every change is kept for the next one.
    val st = remember(d, inkKey) { ShowState().also { loadInk(ctx, inkKey, it) } }
    LaunchedEffect(st, inkKey) {
        if (inkKey == null) return@LaunchedEffect
        snapshotFlow { st.ink.toMap() }.collect { ink -> withContext(Dispatchers.IO) { saveInk(ctx, inkKey, ink) } }
    }
    // The presenter timer ticks for the whole show (both views), unless paused.
    LaunchedEffect(st.timerPaused) { while (!st.timerPaused) { delay(1000); st.timerSec++ } }
    val external = rememberPresentationDisplay()
    val lifecycle = LocalLifecycleOwner.current
    val saved = LocalSavedStateRegistryOwner.current
    val currentPage by rememberUpdatedState(page)
    val currentStep by rememberUpdatedState(step)
    val currentReplay by rememberUpdatedState(replayKey)
    LaunchedEffect(page) { onPage(page); st.mediaPlaying.clear() }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    // The slide that showed before this one, for a link that goes back.
    var before by remember { mutableStateOf<Int?>(null) }
    val last = remember { intArrayOf(-1) }
    LaunchedEffect(page) { if (last[0] >= 0 && last[0] != page) before = last[0]; last[0] = page }
    fun go(to: Int) { previewJob?.cancel(); wentBack = to < page; page = to.coerceIn(0, d.slides.lastIndex); step = 0; st.taps = emptyList() }
    fun clicksOf(i: Int) = SlidePlay.of(d.slides[i]).clicks
    fun next() { previewJob?.cancel(); if (step < clicksOf(page)) step++ else if (page < d.slides.lastIndex) { page++; step = 0; st.taps = emptyList(); wentBack = false } }
    fun prev() { previewJob?.cancel(); if (step > 0) { step--; st.taps = st.taps.filter { it.after.toInt() <= step } } else if (page > 0) { page--; step = clicksOf(page); st.taps = emptyList(); wentBack = true } }
    /** A tap at [at] (fractions of the slide): true when it starts effects of a shape. */
    fun tapAt(at: Offset): Boolean { st.taps = SlidePlay.of(d.slides[page]).tapped(at, d.wPt / d.hPt, step, st.taps) ?: return false; previewJob?.cancel(); return true }
    /** Opens the link of a shape or of words: a slide of this show, its end, or an address in another app. */
    fun open(link: String) {
        val all = (places.lastOrNull() ?: 0) + 1
        when (val to = documents.core.deckGo(link, places.getOrElse(page) { page }, before?.let { places.getOrNull(it) }, List(all) { it !in places })) {
            is documents.core.DeckGo.Slide -> go(places.indexOfFirst { it >= to.index }.let { if (it < 0) d.slides.lastIndex else it })
            documents.core.DeckGo.End -> onExit()
            documents.core.DeckGo.Nowhere -> {}
            documents.core.DeckGo.Outside -> if (!openLink(ctx, link)) android.widget.Toast.makeText(ctx, R.string.link_no_app, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // Replay this slide's transition and then each build click, for checking them mid-show.
    fun preview() {
        previewJob?.cancel()
        step = 0; replayKey++; st.taps = emptyList(); wentBack = false
        val play = SlidePlay.of(d.slides[page])
        val transitionMs = lengthOf(transitionOf(d.slides[page]))
        previewJob = scope.launch {
            delay(transitionMs + play.duration(0) + 450L)
            for (s in 1..play.clicks) { step = s; delay(play.duration(s) + 450L) }
        }
    }
    // Saving the ink: the whole deck as an annotated PDF, or this slide as an annotated picture.
    val saveInkPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { dst ->
        if (dst != null) scope.exportFile(ctx, dst, ctx.getString(R.string.pdf_exported), { msg ->
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
        }) { DeckExport.writeAnnotatedPdf(d, st.ink.toMap(), it) }
    }
    val saveInkPng = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { dst ->
        if (dst != null) scope.exportFile(ctx, dst, ctx.getString(R.string.images_exported), { msg ->
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
        }) { DeckExport.writeAnnotatedPng(d, d.slides[page], st.ink[page].orEmpty(), it) }
    }
    val baseName = deckTitle.substringBeforeLast('.').ifBlank { "presentation" }
    fun onSaveInkPdf() { saveInkPdf.launch("$baseName-annotated.pdf") }
    fun onSaveInkPng() { saveInkPng.launch("$baseName-slide-${page + 1}-annotated.png") }
    // A slide set to move on by itself does so once its clicks are done and their effects have played.
    LaunchedEffect(page, step) {
        val s = d.slides[page]; val after = s.fx?.advanceAfterMs?.toLong() ?: return@LaunchedEffect
        val play = SlidePlay.of(s)
        if (step < play.clicks || page >= d.slides.lastIndex) return@LaunchedEffect
        delay(maxOf(after, play.duration(step).toLong()))
        if (st.blank == null && !st.grid) next()
    }

    // Slides on the second display for as long as it is connected.
    DisposableEffect(external, d) {
        val win = external?.let { disp ->
            val v = ComposeView(ctx).apply {
                setViewTreeLifecycleOwner(lifecycle); setViewTreeSavedStateRegistryOwner(saved)
                setContent { MaterialTheme { Audience(d, currentPage, currentStep, st, currentReplay) } }
            }
            runCatching { AudienceWindow(ctx, disp, v).also { it.show() } }.getOrNull()
        }
        onDispose { quietly { win?.dismiss() } }
    }

    Dialog(onDismissRequest = onExit, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        HideSystemBars()
        val fr = remember { FocusRequester() }
        // Switching between the audience and presenter views replaces the focused layout: take focus again so keys keep working.
        LaunchedEffect(presenter, external) { quietly { fr.requestFocus() } }
        val keys = Modifier.focusRequester(fr).focusTarget().onPreviewKeyEvent { e ->
            val ch = e.utf16CodePoint.toChar()
            if (e.type != KeyEventType.KeyDown) false
            // A typed slide number and Enter go to that slide (as in PowerPoint and Impress).
            else if (ch.isDigit()) { st.typed = (st.typed + ch).takeLast(4); true }
            else if (e.key == Key.Enter && st.typed.isNotEmpty()) { st.typed.toIntOrNull()?.let { go(it - 1) }; st.typed = ""; true }
            else when (e.key) {
                Key.B, Key.Period -> { st.blankWith(Color.Black); true }
                Key.W, Key.Comma -> { st.blankWith(Color.White); true }
                Key.P -> { st.toggle(ShowState.PEN); true }
                Key.L -> { st.toggle(ShowState.LASER); true }
                Key.E -> { st.ink.remove(page); true }
                Key.Z -> { st.undoStroke(page); true }
                Key.T -> { st.timerPaused = !st.timerPaused; true }
                Key.G -> { st.grid = !st.grid; true }
                Key.DirectionRight, Key.DirectionDown, Key.PageDown, Key.Spacebar, Key.Enter -> { st.blank = null; next(); true }
                Key.DirectionLeft, Key.DirectionUp, Key.PageUp, Key.Backspace -> { prev(); true }
                Key.MoveHome -> { go(0); true }
                Key.MoveEnd -> { go(d.slides.lastIndex); true }
                Key.N -> { presenter = !presenter; true }
                Key.Escape -> { when { st.grid -> st.grid = false; st.blank != null -> st.blank = null; st.tool != ShowState.NONE -> st.toggle(st.tool); else -> onExit() }; true }
                else -> false
            }
        }
        // The show fades up from black rather than cutting in (instant with animations off).
        val reduced = LocalReducedMotion.current
        val shown = remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(220, easing = Motion.decelerate)) }
        Box(Modifier.fillMaxSize().background(Color.Black)) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
            if (external != null || presenter) PresenterView(d, page, step, st, ::next, ::prev, ::tapAt, ::open, onExit, keys, external?.name, onAudience = if (external == null) ({ presenter = false }) else null,
                replayKey = replayKey, settled = wentBack, onPreview = ::preview, onSaveInkPdf = ::onSaveInkPdf, onSaveInkPng = ::onSaveInkPng)
            else AudienceOnDevice(d, page, step, st, ::next, ::prev, ::tapAt, ::open, onExit, { presenter = true }, keys,
                replayKey = replayKey, entering = fresh, onPreview = ::preview, onSaveInkPdf = ::onSaveInkPdf, onSaveInkPng = ::onSaveInkPng)
            if (st.typed.isNotEmpty()) Text(stringResource(R.string.go_to_slide_n, st.typed.toInt()), Modifier.align(Alignment.BottomStart).padding(16.dp)
                .background(Color.Black.copy(alpha = 0.7f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp), color = Color.White)
            if (st.grid) SlideGrid(d, page, { go(it); st.grid = false }) { st.grid = false }
        } }
    }
}

@Composable
private fun AudienceOnDevice(d: Deck, page: Int, step: Int, st: ShowState, next: () -> Unit, prev: () -> Unit, tapAt: (Offset) -> Boolean, open: (String) -> Unit, onExit: () -> Unit, onPresenter: () -> Unit, modifier: Modifier,
                             replayKey: Int, entering: Boolean, onPreview: () -> Unit, onSaveInkPdf: () -> Unit, onSaveInkPng: () -> Unit) {
    // Tap the right two thirds (or swipe left) for the next slide, the left third (or swipe right) for the previous one; with the pen,
    // eraser or laser on, touches draw, erase or point instead. A tap on a shape with a hyperlink opens it instead of moving on.
    // A blanked screen comes back on a tap.
    val drawing = st.tool != ShowState.NONE
    val ctx = LocalContext.current
    var hoverLink by remember { mutableStateOf(false) }
    // The tools hide after 3 s with no touch, so they do not sit over the slide's corner for the audience. A tap in the top band or a
    // mouse move brings them back. They stay while a pen or laser is on, and always with TalkBack (it cannot find what it cannot see).
    var toolsShown by remember { mutableStateOf(true) }
    var poke by remember { mutableIntStateOf(0) }
    val explore = remember { (ctx.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true }
    LaunchedEffect(poke, drawing, explore) { toolsShown = true; if (!drawing && !explore) { kotlinx.coroutines.delay(3000); toolsShown = false } }
    val topBand = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
    fun frac(o: Offset, w: Int, h: Int): Offset {
        val r = fit(w.toFloat(), h.toFloat(), d.shape)
        return Offset((o.x - r[0]) / r[2], (o.y - r[1]) / r[3])
    }
    Box(Modifier.fillMaxSize().background(Color.Black).then(modifier)
        .pointerHoverIcon(if (hoverLink && !drawing) PointerIcon.Hand else PointerIcon.Default)
        .pointerInput(drawing, page, step) {
            if (drawing) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val change = e.changes.firstOrNull() ?: continue
                    if (e.type == PointerEventType.Move && change.type == androidx.compose.ui.input.pointer.PointerType.Mouse) poke++
                    hoverLink = when (e.type) {
                        PointerEventType.Move, PointerEventType.Enter ->
                            linkAt(d, d.slides[page], frac(change.position, size.width, size.height), step) != null
                        PointerEventType.Exit -> false
                        else -> hoverLink
                    }
                }
            }
        }
        .pointerInput(drawing, page, step) { if (!drawing) detectTapGestures { o ->
            val link = if (st.blank == null) linkAt(d, d.slides[page], frac(o, size.width, size.height), step) else null
            when {
                st.blank != null -> st.blank = null
                !toolsShown && o.y < topBand -> poke++
                link != null -> open(link)
                tapAt(frac(o, size.width, size.height)) -> {}
                o.x < size.width / 3f -> prev()
                else -> next()
            }
        } }.pointerInput(drawing) {
            if (drawing) return@pointerInput
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -60f) next() else if (dx > 60f) prev() }) { _, drag -> dx += drag }
        }) {
        TransitionStage(d, page, step, replayKey, entering, st.taps)
        MediaLayer(d, page, step, st, Modifier.fillMaxSize(), interactive = true)
        InkLayer(st, page, d.wPt / d.hPt, interactive = true, Modifier.fillMaxSize())
        st.blank?.let { c -> Box(Modifier.fillMaxSize().background(c).pointerInput(Unit) { detectTapGestures { st.blank = null } }) }
        // Exit sits alone at the top start, so it is never pushed off a narrow screen; the tools wrap to a second line on a phone.
        // The show is drawn under the system bars, so the controls keep out of a camera cutout.
        ExIconButton(onClick = onExit, modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp).showGround()) { Icon(Icons.Rounded.Close, stringResource(R.string.exit_presentation), tint = Color.White) }
        androidx.compose.animation.AnimatedVisibility(toolsShown, Modifier.align(Alignment.TopEnd), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 72.dp, top = 12.dp, end = 12.dp).pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); poke++ } } },
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.foundation.layout.FlowRow(Modifier.showGround().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
                ShowTools(st, Color.White, onPreview, onSaveInkPdf, onSaveInkPng)
                ExIconButton(onClick = onPresenter) { Icon(Icons.AutoMirrored.Rounded.SpeakerNotes, stringResource(R.string.presenter_view), tint = Color.White) }
            }
            InkBar(st, page, Color.White)
        }
        }
        // How to move on by touch shows for 3 s at the start of the show (nothing said it).
        var tapHint by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(3000); tapHint = false }
        androidx.compose.animation.AnimatedVisibility(tapHint && !drawing, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            // A plain box, not a Surface, so a tap on it still moves the show on.
            Text(stringResource(R.string.show_tap_hint), Modifier.background(Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.extraLarge).padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        // A live region: TalkBack says the new slide number on each change (the show announced nothing).
        Text(pageOf(page + 1, d.slides.size), Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp).showGround().padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall.counterDirection())
    }
}

@Composable
private fun PresenterView(d: Deck, page: Int, step: Int, st: ShowState, next: () -> Unit, prev: () -> Unit, tapAt: (Offset) -> Unit, open: (String) -> Unit, onExit: () -> Unit, modifier: Modifier, screen: String?, onAudience: (() -> Unit)?,
                          replayKey: Int, settled: Boolean, onPreview: () -> Unit, onSaveInkPdf: () -> Unit, onSaveInkPng: () -> Unit) {
    val ctx = LocalContext.current
    var showNotesPage by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = `in`.visheshraghuvanshi.voffice.ui.theme.DarkScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Surface(Modifier.fillMaxSize().then(modifier), color = Color(0xFF111111), contentColor = Color.White) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
                val wide = maxWidth > maxHeight
                val current: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val clicks = SlidePlay.of(d.slides[page]).clicks
                        var hoverLink by remember(page, step) { mutableStateOf(false) }
                        val drawing = st.tool != ShowState.NONE
                        Box(Modifier.pointerHoverIcon(if (hoverLink && !drawing) PointerIcon.Hand else PointerIcon.Default)
                            // Tapping a linked shape here opens it (on this screen); pen/eraser/laser touches go to the ink layer instead.
                            .pointerInput(drawing, page, step) {
                                if (drawing) return@pointerInput
                                detectTapGestures { o ->
                                    val link = linkAt(d, d.slides[page], Offset(o.x / size.width, o.y / size.height), step)
                                    if (link == null) tapAt(Offset(o.x / size.width, o.y / size.height)) else open(link)
                                }
                            }
                            .pointerInput(drawing, page, step) {
                                if (drawing) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        val e = awaitPointerEvent()
                                        val change = e.changes.firstOrNull() ?: continue
                                        hoverLink = when (e.type) {
                                            PointerEventType.Move, PointerEventType.Enter ->
                                                linkAt(d, d.slides[page], Offset(change.position.x / size.width, change.position.y / size.height), step) != null
                                            PointerEventType.Exit -> false
                                            else -> hoverLink
                                        }
                                    }
                                }
                            }) {
                            BuildStage(d.slides[page], d, step, Modifier.fillMaxWidth(), replayKey = replayKey, settled = settled, taps = st.taps)
                            MediaLayer(d, page, step, st, Modifier.matchParentSize(), interactive = true)
                            // Ink drawn here shows on the audience's screen too.
                            InkLayer(st, page, d.wPt / d.hPt, interactive = true, Modifier.matchParentSize())
                            st.blank?.let { Box(Modifier.matchParentSize().background(it.copy(alpha = 0.85f))) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalIconButton(onClick = prev, enabled = page > 0 || step > 0) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.previous_slide)) }
                            Text(pageOf(page + 1, d.slides.size), style = MaterialTheme.typography.titleMedium.counterDirection())
                            FilledTonalIconButton(onClick = next, enabled = page < d.slides.lastIndex || step < clicks) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.next_slide)) }
                            if (clicks > 0) Text(stringResource(R.string.build_progress, step.coerceAtMost(clicks), clicks), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.weight(1f))
                            Text(clock(st.timerSec), style = MaterialTheme.typography.headlineSmall,
                                color = if (st.timerPaused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            ExIconButton(onClick = { st.timerPaused = !st.timerPaused }) {
                                Icon(if (st.timerPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    stringResource(if (st.timerPaused) R.string.resume else R.string.pause))
                            }
                            ExIconButton(onClick = { st.timerSec = 0L }) {
                                Icon(Icons.Rounded.Replay, stringResource(R.string.reset_timer))
                            }
                        }
                        InkBar(st, page, Color.White)
                    }
                }
                val side: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // End show first in the header line, so it stays on screen; the tools wrap below it when the side is narrow.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(screen?.let { stringResource(R.string.showing_on, it) } ?: stringResource(R.string.presenter_view), Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ExIconButton(onClick = onExit) { Icon(Icons.Rounded.Close, stringResource(R.string.end_show)) }
                        }
                        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            ShowTools(st, Color.White, onPreview, onSaveInkPdf, onSaveInkPng)
                            ExIconButton(onClick = { showNotesPage = true }) { Icon(Icons.Rounded.EditNote, stringResource(R.string.notes_page)) }
                            onAudience?.let { ExIconButton(onClick = it) { Icon(Icons.Rounded.Slideshow, stringResource(R.string.audience_view)) } }
                        }
                        Text(stringResource(R.string.next_slide_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (page < d.slides.lastIndex) SlideCanvas(d.slides[page + 1], d, Modifier.width(220.dp), border = false)
                        else Text(stringResource(R.string.end_of_show), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.speaker_notes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val notes = d.slides[page].notes
                        Text(notes.ifBlank { stringResource(R.string.no_notes) }, Modifier.verticalScroll(rememberScrollState()),
                            fontSize = 20.sp, lineHeight = 28.sp, color = if (notes.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { current(Modifier.weight(0.62f)); side(Modifier.weight(0.38f).fillMaxHeight()) }
                else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { current(Modifier.fillMaxWidth()); side(Modifier.fillMaxWidth().weight(1f)) }
            }
        }
    }
    if (showNotesPage) NotesPageDialog(d, page) { showNotesPage = false }
}

/**
 * A notes page, full screen: the slide at the top and its speaker notes under it, one page per slide.
 * Used from the deck screen and from the presenter view.
 */
@Composable
fun NotesPageDialog(d: Deck, start: Int, onDismiss: () -> Unit) {
    if (d.slides.isEmpty()) return
    var page by remember { mutableIntStateOf(start.coerceIn(0, d.slides.lastIndex)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.notes_page), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ExIconButton(onClick = { page-- }, enabled = page > 0) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.previous_slide))
                    }
                    Text(pageOf(page + 1, d.slides.size), style = MaterialTheme.typography.titleMedium.counterDirection())
                    ExIconButton(onClick = { page++ }, enabled = page < d.slides.lastIndex) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.next_slide))
                    }
                    ExIconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                }
                // A portrait page: slide on top, notes below, like the printed notes page.
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SlideCanvas(d.slides[page], d, Modifier.fillMaxWidth())
                    val notes = d.slides[page].notes
                    Text(
                        notes.ifBlank { stringResource(R.string.no_notes) },
                        Modifier.fillMaxWidth(),
                        fontSize = 18.sp, lineHeight = 26.sp,
                        color = if (notes.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * Preview of one slide's transition and build animations, replayed on demand: the transition runs, then
 * each click step plays in turn. Used from the deck screen without starting the show.
 */
@Composable
fun SlidePreviewDialog(d: Deck, page: Int, onDismiss: () -> Unit) {
    if (d.slides.isEmpty()) return
    val idx = page.coerceIn(0, d.slides.lastIndex)
    var step by remember(idx) { mutableIntStateOf(0) }
    var replayKey by remember(idx) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    fun replay() {
        job?.cancel()
        step = 0; replayKey++
        val play = SlidePlay.of(d.slides[idx])
        val transitionMs = lengthOf(transitionOf(d.slides[idx]))
        job = scope.launch {
            delay(transitionMs + play.duration(0) + 450L)
            for (s in 1..play.clicks) { step = s; delay(play.duration(s) + 450L) }
        }
    }
    LaunchedEffect(idx) { replay() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(12.dp), shape = MaterialTheme.shapes.large, color = Color.Black, contentColor = Color.White) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.preview_transition), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ExIconButton(onClick = { replay() }) { Icon(Icons.Rounded.Replay, stringResource(R.string.replay_preview)) }
                    ExIconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    TransitionStage(d, idx, step, replayKey)
                }
                val clicks = SlidePlay.of(d.slides[idx]).clicks
                if (clicks > 0) Text(stringResource(R.string.build_progress, step.coerceAtMost(clicks), clicks),
                    style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}


/**
 * Full screen for the show: the status and navigation bars of the show's window are hidden (a swipe from the edge shows them for
 * a moment), as in PowerPoint and Google Slides. They stayed on top of the slides before. The app's own window is not touched.
 */
@Composable
fun HideSystemBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
}
