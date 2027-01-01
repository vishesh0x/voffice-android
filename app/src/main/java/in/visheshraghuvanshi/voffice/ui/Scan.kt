package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.rememberSaveable
import `in`.visheshraghuvanshi.voffice.prefs
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import java.io.File
import java.lang.ref.SoftReference
import java.util.concurrent.Executors
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

/** Frames in a row (about 140 ms apart) that the page must stay still before Auto takes the photo: about 1 s. */
private const val STEADY_FRAMES = 7

class ScanPage(val file: File) {
    var rotation by mutableIntStateOf(0)
    var corners by mutableStateOf(FullCorners)
    var filter by mutableStateOf(ScanFilter.ENHANCE)
    // Rust edit adjustments (see ScanSpec): sliders -1..1 / 0..1, plus shadow/glare removal and deskew.
    var brightness by mutableFloatStateOf(0f)
    var contrast by mutableFloatStateOf(0f)
    var sharpness by mutableFloatStateOf(0f)
    var removeGlare by mutableStateOf(false)
    var removeShadows by mutableStateOf(false)
    var deskew by mutableStateOf(false)
    private var cache: SoftReference<Bitmap>? = null
    /** Decoded (EXIF-corrected) working copy used for previews. */
    fun base(): Bitmap = cache?.get() ?: ImageProc.decode(file.path, 1400).also { cache = SoftReference(it) }
    /** Finds the page edges; keeps the full frame when nothing convincing is found, or when the photo is gone from the cache. */
    fun autoCrop(): Boolean = runCatching { Detector.detect(ImageProc.rotate(base(), rotation)) }.getOrNull()?.let { corners = it; true } ?: false
    /** Finds the page, then picks the filter that suits what is on it (text, colour, or a photo that is not a page). */
    fun prepare() {
        quietly { autoCrop() }
        quietly {
            val b = base(); val r = ImageProc.rotate(b, rotation); val page = ImageProc.warp(r, corners)
            try { Detector.suggestFilter(page)?.let { filter = it } }
            finally { if (page !== r && page !== b) page.recycle(); if (r !== b) r.recycle() }
        }
    }

    /**
     * Book mode: the left and right pages of this photo of an open book, cut through the spine's shadow. Each half keeps the photo
     * (a copy of the file), the rotation and the filter, so it can still be re-cropped; nothing is decoded at full size here.
     */
    fun splitBook(dir: File): Pair<ScanPage, ScanPage> {
        val b = base(); val r = ImageProc.rotate(b, rotation); val page = ImageProc.warp(r, corners)
        val t = try {
            val w = page.width; val h = page.height
            val row = IntArray(w)
            val sum = FloatArray(w); var rows = 0
            for (y in h / 10 until h * 9 / 10 step maxOf(1, h / 120)) {
                page.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) { val c = row[x]; sum[x] += (0.299f * (c shr 16 and 255) + 0.587f * (c shr 8 and 255) + 0.114f * (c and 255)) / 255f }
                rows++
            }
            BookSplit.gutter(FloatArray(w) { sum[it] / maxOf(1, rows) })
        } finally { if (page !== r && page !== b) page.recycle(); if (r !== b) r.recycle() }
        val (left, right) = BookSplit.halves(corners, t)
        fun half(c: List<Pt>) = ScanPage(file.copyTo(File(dir, "scan_${System.nanoTime()}.jpg"))).also {
            it.rotation = rotation; it.corners = c; it.filter = filter
            it.brightness = brightness; it.contrast = contrast; it.sharpness = sharpness
            it.removeGlare = removeGlare; it.removeShadows = removeShadows; it.deskew = deskew
        }
        return half(left) to half(right)
    }
}

class ScanViewModel : ViewModel() {
    val pages: SnapshotStateList<ScanPage> = mutableStateListOf()
    /** Set by the camera's ID card or passport mode: the save dialog then puts the two sides on one sheet by default. */
    var idLayout by mutableStateOf<IdLayout?>(null)
    fun clear() { pages.forEach { it.file.delete() }; pages.clear() }

    fun importImage(ctx: android.content.Context, uri: Uri) {
        val f = ctx.copyToCache(uri, "scan_${System.nanoTime()}.jpg")
        // A file that is not a picture would become an empty page (prepare() hides decode errors), so it is refused here.
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) { f.delete(); throw java.io.IOException("not an image") }
        val p = ScanPage(f)
        p.prepare()
        pages.add(p)
    }
    /** Each PDF page becomes a scan page (re-filter, re-crop, re-export). */
    /** Adds the PDF's pages (the first 60) and returns how many pages the PDF has. */
    fun importPdf(ctx: android.content.Context, uri: Uri): Int =
        PdfSource.open(ctx, uri).use { s ->
            for (i in 0 until minOf(s.pageCount, 60)) {
                val f = File(ctx.cacheDir, "scan_${System.nanoTime()}.jpg")
                f.outputStream().use { s.render(i, 1600).compress(Bitmap.CompressFormat.JPEG, 92, it) }
                pages.add(ScanPage(f).also { it.filter = ScanFilter.ORIGINAL })
            }
            s.pageCount
        }
}

@Composable
fun ScanScreen(vm: ScanViewModel, onBack: () -> Unit, onReview: () -> Unit) {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    // After two "Don't allow" answers Android shows no request any more, and "Allow camera" did nothing: then the button
    // opens the app's settings, and the access is read again when the user comes back.
    fun toast(t: String) = android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_LONG).show()
    var blocked by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        blocked = !it && ctx.findActivity()?.let { a -> !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.CAMERA) } == true
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (!granted && ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { granted = true; blocked = false }
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { if (!granted) perm.launch(Manifest.permission.CAMERA) }
    // Flash: off -> auto -> on -> torch, as in a camera app. Torch is the continuous light; the others are the capture flash.
    var flashMode by rememberSaveable { mutableIntStateOf(0) }   // 0 off, 1 auto, 2 on, 3 torch
    var grid by rememberSaveable { mutableStateOf(false) }
    // Capture mode: document, ID card (front+back on one sheet), passport (two pages on one sheet), whiteboard.
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var auto by remember { mutableStateOf(true) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<List<Pt>?>(null) }
    // Steady frames in a row with the page found (the shutter fires at STEADY_FRAMES when Auto is on); drives the ring and the hint.
    var steady by remember { mutableIntStateOf(0) }
    // Smart batch: after a photo, Auto waits for the next page (turned, moved or a new sheet) instead of taking the same page again.
    // The gate lives on the analysis thread; a photo only raises [armNext], and the next analysed frame arms the gate with what it sees.
    val gate = remember { BatchGate() }
    val armNext = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var waitNext by remember { mutableStateOf(false) }
    // The last page added, for a short spoken and shown "Page n added".
    var added by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val reduce = LocalReducedMotion.current
    // A short white flash on the preview when the photo is taken, as a camera does.
    val flash = remember { Animatable(0f) }
    var frame by remember { mutableStateOf(3 to 4) }
    val owner = LocalLifecycleOwner.current
    val settings by ctx.prefs.settings.collectAsState(Settings())
    val quality = ScanQuality.of(settings.scanQuality)
    // The photo is taken at the camera's largest size (or about 12 MP in Standard, or the sensor's full resolution in Maximum, where the device
    // allows it) at JPEG quality 100; the saved PDF then keeps as much of it as the quality setting says (see ScanEdit).
    val capture = remember(quality) {
        val resolution = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).apply {
            when (quality.capture) {
                ScanQuality.Capture.ABOUT_12_MP -> setResolutionStrategy(ResolutionStrategy(android.util.Size(4032, 3024), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                ScanQuality.Capture.LARGEST -> setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                ScanQuality.Capture.FULL_SENSOR -> { setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY); setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE) }
            }
        }.build()
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setJpegQuality(100).setResolutionSelector(resolution).build()
    }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var lenses by remember { mutableStateOf<List<Lens>>(emptyList()) }
    var lensKey by rememberSaveable { mutableStateOf("") }
    val analysis = remember { ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build() }
    val exec = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysis.clearAnalyzer(); exec.shutdown() } }
    // The window turns with the phone without being made again (the app handles rotation itself), so the camera is told each time the
    // screen turns. Otherwise a page shot after turning the phone came out on its side, and edge detection read a turned frame.
    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(capture, analysis, hostView) {
        val dm = ctx.getSystemService(android.hardware.display.DisplayManager::class.java)
        fun sync() { hostView.display?.rotation?.let { r -> capture.targetRotation = r; analysis.targetRotation = r } }
        val l = object : android.hardware.display.DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) { if (id == hostView.display?.displayId) sync() }
        }
        sync(); dm?.registerDisplayListener(l, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { dm?.unregisterDisplayListener(l) }
    }

    fun shoot() {
        if (capturing) return
        capturing = true
        armNext.set(true)
        if (!reduce) scope.launch { flash.snapTo(0.75f); flash.animateTo(0f, tween(Motion.EXIT * 2, easing = Motion.decelerate)) }
        val f = File(ctx.cacheDir, "scan_${System.nanoTime()}.jpg")
        capture.takePicture(ImageCapture.OutputFileOptions.Builder(f).build(), ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(o: ImageCapture.OutputFileResults) {
                scope.launch {
                    withContext(Dispatchers.Default) {
                        val p = ScanPage(f); p.prepare()
                        if (mode == 3) p.filter = ScanFilter.WHITEBOARD
                        vm.pages.add(p)
                    }
                    capturing = false
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    added = vm.pages.size
                }
            }
            override fun onError(e: ImageCaptureException) { capturing = false; haptic.performHapticFeedback(HapticFeedbackType.Reject); toast(ctx.getString(R.string.capture_failed)) }
        })
    }

    // (Re)bind the camera when the preview, the permission, the quality or the chosen lens changes.
    LaunchedEffect(previewView, granted, quality, lensKey) {
        val pv = previewView ?: return@LaunchedEffect
        if (!granted) return@LaunchedEffect
        val provider = awaitCameraProvider(ctx)
        val lens = lenses.firstOrNull { it.key == lensKey }
        fun bind(sel: CameraSelector): Camera? = try {
            val pr = Preview.Builder().build().also { it.surfaceProvider = pv.surfaceProvider }
            provider.unbindAll()
            provider.bindToLifecycle(owner, sel, pr, capture, analysis)
        } catch (_: Throwable) { null }
        val cam = bind(lens?.selector ?: CameraSelector.DEFAULT_BACK_CAMERA) ?: bind(CameraSelector.DEFAULT_BACK_CAMERA)
        camera = cam
        if (cam != null) {
            lens?.zoom?.let { cam.cameraControl.setZoomRatio(it) }
            // No flash unit (some tablets/front lenses): auto/on/torch would silently do nothing, so fall back to off.
            if (!cam.cameraInfo.hasFlashUnit() && flashMode != 0) flashMode = 0
            cam.cameraControl.enableTorch(flashMode == 3)
            capture.flashMode = when (flashMode) { 1 -> ImageCapture.FLASH_MODE_AUTO; 2 -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF }
            if (lenses.isEmpty()) lenses = describeLenses(provider, cam)
        }
    }

    // Live edge detection on the camera feed; a steady quad for ~1 s triggers the shutter when "Auto" is on.
    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        var last = 0L; var prev: List<Pt>? = null; var stable = 0; var misses = 0
        analysis.setAnalyzer(exec) { img ->
            try {
                val now = System.currentTimeMillis()
                if (now - last < 140) return@setAnalyzer
                last = now
                val plane = img.planes[0]; val buf = plane.buffer; val bytes = ByteArray(buf.remaining()); buf.get(bytes)
                val r = Detector.detectFrame(bytes, img.width, img.height, plane.rowStride, img.imageInfo.rotationDegrees)
                val q = r?.first
                if (r != null) frame = r.second to r.third
                if (q == null) { if (++misses > 3) { live = null; prev = null; stable = 0; if (steady != 0) steady = 0; gate.onPageGone() } }
                else {
                    misses = 0
                    val sm = prev?.let { p -> q.indices.map { i -> Pt(p[i].x * 0.5f + q[i].x * 0.5f, p[i].y * 0.5f + q[i].y * 0.5f) } } ?: q
                    val moved = prev?.let { p -> q.indices.map { i -> kotlin.math.hypot(p[i].x - q[i].x, p[i].y - q[i].y) }.average() } ?: 1.0
                    val look = BatchGate.look(bytes, img.width, img.height, plane.rowStride)
                    if (armNext.getAndSet(false)) gate.onShot(sm, look)
                    val free = gate.onFrame(sm, look)
                    stable = if (moved < 0.025 && free) stable + 1 else 0
                    prev = sm; live = sm
                    if (steady != stable.coerceAtMost(STEADY_FRAMES)) steady = stable.coerceAtMost(STEADY_FRAMES)
                    if (auto && stable >= STEADY_FRAMES && !capturing) { stable = 0; steady = 0; ContextCompat.getMainExecutor(ctx).execute { shoot() } }
                }
                if (waitNext != gate.waiting) waitNext = gate.waiting
            } finally { img.close() }
        }
    }

    LaunchedEffect(added) { if (added > 0) { kotlinx.coroutines.delay(1600); added = 0 } }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val failed = withContext(Dispatchers.IO) { uris.count { runCatching { vm.importImage(ctx, it) }.isFailure } }
            busy = false
            // A photo that cannot be read is said; it was skipped with no word.
            if (failed == uris.size) toast(ctx.getString(R.string.cant_read_image))
            else if (failed > 0) toast(res.getQuantityString(R.plurals.images_not_read, failed, failed, uris.size))
        }
    }
    val pdfPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            busy = true
            val r = withContext(Dispatchers.IO) { runCatching { vm.importPdf(ctx, u) } }
            busy = false
            r.onSuccess { n -> if (n > 60) toast(ctx.getString(R.string.scan_pdf_first_60, n)) }
            r.onFailure { e -> toast(if (e is `in`.visheshraghuvanshi.voffice.core.PasswordRequired || e.message?.contains("password", ignoreCase = true) == true) ctx.getString(R.string.pdf_password_protected) else ctx.getString(R.string.cant_read_pdf_msg)) }
        }
    }

    // The X throws the captured pages away, so it asks first when there are any (system Back keeps them, as before).
    var askDiscard by remember { mutableStateOf(false) }
    if (askDiscard) AlertDialog(onDismissRequest = { askDiscard = false },
        title = { Text(stringResource(R.string.scan_discard_title)) },
        text = { Text(pluralStringResource(R.plurals.scan_discard_body, vm.pages.size, vm.pages.size)) },
        confirmButton = { TextButton(onClick = { askDiscard = false; vm.clear(); onBack() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.discard)) } },
        dismissButton = { TextButton(onClick = { askDiscard = false }) { Text(stringResource(R.string.keep_scanning)) } })
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.scan), Modifier.screenTitle(), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { ExIconButton(onClick = { if (vm.pages.isEmpty()) onBack() else askDiscard = true }) { Icon(Icons.Rounded.Close, stringResource(R.string.close_scanner)) } },
            actions = {
                FilterChip(selected = auto, onClick = { auto = !auto }, label = { Text(stringResource(R.string.auto), style = if (auto) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge) },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) })
                ExIconButton(onClick = {
                    if (camera?.cameraInfo?.hasFlashUnit() == false) {
                        flashMode = 0
                        android.widget.Toast.makeText(ctx, R.string.scan_flash_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                    } else flashMode = (flashMode + 1) % 4
                    camera?.cameraControl?.enableTorch(flashMode == 3)
                    capture.flashMode = when (flashMode) { 1 -> ImageCapture.FLASH_MODE_AUTO; 2 -> ImageCapture.FLASH_MODE_ON; else -> ImageCapture.FLASH_MODE_OFF }
                }, enabled = granted) {
                    Icon(when (flashMode) { 1 -> Icons.Rounded.FlashAuto; 2 -> Icons.Rounded.FlashOn; 3 -> Icons.Rounded.FlashlightOn; else -> Icons.Rounded.FlashOff },
                        stringResource(when (flashMode) { 1 -> R.string.scan_flash_auto; 2 -> R.string.scan_flash_on; 3 -> R.string.scan_flash_torch; else -> R.string.scan_flash_off }))
                }
                ExIconButton(onClick = { grid = !grid }, enabled = granted, modifier = Modifier.toggleState(grid)) { Icon(if (grid) Icons.Rounded.GridOn else Icons.Rounded.GridOff, stringResource(R.string.scan_grid)) }   // TalkBack says on or off
            })
    }) { pad ->
        val controls: @Composable (Modifier) -> Unit = { m ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                // The pages so far: a new one slides in at the end, and the strip scrolls to show it.
                val strip = rememberLazyListState()
                LaunchedEffect(vm.pages.size) { if (vm.pages.isNotEmpty()) { if (reduce) strip.scrollToItem(vm.pages.lastIndex) else strip.animateScrollToItem(vm.pages.lastIndex) } }
                if (vm.pages.isNotEmpty()) LazyRow(state = strip, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                    itemsIndexed(vm.pages, key = { _, p -> p.file.path }) { i, p ->
                        val b by produceState<Bitmap?>(null, p) { value = withContext(Dispatchers.IO) { runCatching { ImageProc.decode(p.file.path, 160) }.getOrNull() } }
                        Box(Modifier.listMotion(this).size(52.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))) {
                            b?.let { Image(it.asImageBitmap(), stringResource(R.string.captured_page_n, i + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        }
                    }
                }
                // Capture mode. ID card / passport remember the layout for the save dialog; whiteboard pre-selects its filter.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                    val modes = listOf(R.string.scan_mode_document, R.string.scan_mode_id, R.string.scan_mode_passport, R.string.scan_mode_whiteboard)
                    items(modes.size) { i ->
                        FilterChip(selected = mode == i, onClick = {
                            mode = i
                            vm.idLayout = when (i) { 1 -> IdLayout.ID_CARD; 2 -> IdLayout.PASSPORT; else -> null }
                        }, label = { Text(stringResource(modes[i])) })
                    }
                }
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth(0.6f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    FilledTonalIconButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.PhotoLibrary, stringResource(R.string.import_photos)) }
                    FilledTonalIconButton(onClick = { pdfPick.launch(arrayOf("application/pdf")) }, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.PictureAsPdf, stringResource(R.string.import_a_pdf)) }
                    // Auto: a ring around the shutter fills while the page is held still, so the photo does not come as a surprise.
                    val ringTarget = if (auto && live != null && !capturing) steady / STEADY_FRAMES.toFloat() else 0f
                    val ring by animateFloatAsState(ringTarget, if (reduce) tween(0) else MaterialTheme.motionScheme.fastEffectsSpec(), label = "autoRing")
                    val ringColor = `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current
                    val shutterLabel = stringResource(R.string.capture_page)   // TalkBack read the shutter as an unnamed button
                    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                    if (ring > 0f) Canvas(Modifier.fillMaxSize()) {
                        val w = 4.dp.toPx()
                        drawArc(ringColor, -90f, 360f * ring, false, topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Box(Modifier.size(80.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.fab).border(4.dp, MaterialTheme.colorScheme.onSurface, `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.fab).padding(7.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.fab)
                        .background(MaterialTheme.colorScheme.primary).clickable(enabled = granted && !capturing, onClickLabel = stringResource(R.string.capture_page), role = androidx.compose.ui.semantics.Role.Button) { shoot() }
                        .semantics { contentDescription = shutterLabel }, contentAlignment = Alignment.Center) {
                        if (capturing) LoadingIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.onPrimary)
                    }
                    }
                    BadgedBox(badge = { if (vm.pages.isNotEmpty()) Badge(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) { Text("${vm.pages.size}", style = MaterialTheme.typography.labelMediumEmphasized) } }) {
                        FilledIconButton(onClick = onReview, enabled = vm.pages.isNotEmpty(), modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.Check, pluralStringResource(R.plurals.review_n_pages, vm.pages.size, vm.pages.size)) }
                    }
                }
            }
        }
        val preview: @Composable (Modifier) -> Unit = { m ->
            Box(m.clip(MaterialTheme.shapes.extraLarge).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                if (granted) {
                    val edge = `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current
                    AndroidView(factory = { c -> PreviewView(c).also { it.scaleType = PreviewView.ScaleType.FIT_CENTER } },
                        update = { if (previewView !== it) previewView = it }, modifier = Modifier.fillMaxSize())
                    // Detected page outline, mapped into the letterboxed preview.
                    Canvas(Modifier.fillMaxSize()) {
                        val q = live ?: return@Canvas
                        val (fw, fh) = frame
                        val s = minOf(size.width / fw, size.height / fh)
                        val ox = (size.width - fw * s) / 2f; val oy = (size.height - fh * s) / 2f
                        val pts = q.map { Offset(ox + it.x * fw * s, oy + it.y * fh * s) }
                        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                        drawPath(path, edge.copy(alpha = 0.18f)); drawPath(path, edge, style = Stroke(3.dp.toPx()))
                        pts.forEach { drawCircle(edge, 6.dp.toPx(), it) }
                    }
                    // Rule-of-thirds grid.
                    if (grid) Canvas(Modifier.fillMaxSize()) {
                        val line = Color.White.copy(alpha = 0.45f)
                        for (i in 1..2) {
                            drawLine(line, Offset(size.width * i / 3f, 0f), Offset(size.width * i / 3f, size.height), 1.dp.toPx())
                            drawLine(line, Offset(0f, size.height * i / 3f), Offset(size.width, size.height * i / 3f), 1.dp.toPx())
                        }
                    }
                    // The capture flash.
                    if (flash.value > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = flash.value }.background(Color.White))
                    // What to do now, in words: also read out by TalkBack, which cannot see the outline.
                    val hint = when {
                        mode == 1 && vm.pages.isEmpty() -> stringResource(R.string.scan_hint_id_front)
                        mode == 1 && vm.pages.size == 1 -> stringResource(R.string.scan_hint_id_back)
                        mode == 2 && vm.pages.isEmpty() -> stringResource(R.string.scan_hint_passport_front)
                        mode == 2 && vm.pages.size == 1 -> stringResource(R.string.scan_hint_passport_back)
                        added > 0 -> stringResource(R.string.scan_page_added, added)
                        capturing -> stringResource(R.string.scan_hint_taking)
                        live == null -> stringResource(R.string.scan_hint_find)
                        auto && waitNext -> stringResource(R.string.scan_hint_next)
                        auto -> stringResource(R.string.scan_hint_hold)
                        else -> stringResource(R.string.scan_hint_tap)
                    }
                    Surface(Modifier.align(Alignment.TopCenter).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }, shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.82f), contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                        Text(hint, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    // Lens picker: ultra-wide / main / telephoto when the device offers them, or zoom stops.
                    if (lenses.size >= 2) Row(Modifier.align(Alignment.BottomCenter).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        lenses.forEach { l ->
                            val sel = if (lensKey.isEmpty()) l.default else l.key == lensKey
                            val desc = stringResource(l.description)
                            FilterChip(selected = sel, onClick = { lensKey = if (l.default) "" else l.key }, label = { Text(l.label) }, modifier = Modifier.semantics { contentDescription = desc })
                        }
                    }
                } else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.NoPhotography, null, Modifier.size(48.dp))
                    Text(stringResource(if (blocked) R.string.camera_blocked_hint else R.string.camera_access_is_needed_to), style = MaterialTheme.typography.bodyMedium)
                    if (blocked) ExButton(onClick = {
                        // Without a page for one app, the phone's own settings open: the press always does something.
                        try { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))) }
                        catch (_: android.content.ActivityNotFoundException) { quietly { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) } }
                    }) { Text(stringResource(R.string.open_app_settings)) }
                    else ExButton(onClick = { perm.launch(Manifest.permission.CAMERA) }) { Text(stringResource(R.string.allow_camera)) }
                }
            }
        }
        if (win.widthDp > win.heightDp * 1.2f || win.tabletop) {
            Row(Modifier.padding(pad).padding(16.dp).fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                preview(Modifier.weight(1f).fillMaxHeight()); controls(Modifier.width(300.dp).fillMaxHeight())
            }
        } else Column(Modifier.padding(pad).padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            preview(Modifier.weight(1f).fillMaxWidth()); controls(Modifier.fillMaxWidth())
        }
    }
}
