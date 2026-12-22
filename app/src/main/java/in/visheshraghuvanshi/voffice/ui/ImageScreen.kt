package `in`.visheshraghuvanshi.voffice.ui

import android.content.ClipData
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.prefs

/** Photos as first-class documents: view, zoom, enhance as a scan, turn into a PDF, copy the text. */
@Composable
fun ImageScreen(uri: Uri, onBack: () -> Unit, onScan: (Uri) -> Unit, onToPdf: (Uri) -> Unit, closeIcon: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    // The name is read off the main thread: a cloud provider can take a while to answer, and the screen must not stall meanwhile.
    val meta by produceState(Meta("", 0L), uri) { value = withContext(Dispatchers.IO) { ctx.queryMeta(uri) } }
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val zoom = remember(uri) { ZoomState() }
    KeepScreenOn()
    HandoffEffect(uri, Kind.IMAGE, 0)
    LaunchedEffect(uri) {
        try { bmp = withContext(Dispatchers.IO) { ImageProc.decodeUri(ctx, uri, 3000) }; ctx.recordOpened(uri) } catch (e: Throwable) { error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_open_image_msg)) }
    }
    val keyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { quietly { keyFocus.requestFocus() } }
    Scaffold(modifier = Modifier.focusRequester(keyFocus).focusTarget().onPreviewKeyEvent { zoomKey(it, zoom) }, topBar = {
        TopAppBar(
            navigationIcon = { ExIconButton(onClick = onBack) { Icon(if (closeIcon) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (closeIcon) R.string.close else R.string.back)) } },
            title = { Text(meta.name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.asName()) },
            actions = {
                if (LocalScanEnabled.current) ExIconButton(onClick = { onScan(uri) }, enabled = bmp != null) { Icon(Icons.Rounded.DocumentScanner, stringResource(R.string.enhance_as_a_scan)) }
                ExIconButton(onClick = { onToPdf(uri) }, enabled = bmp != null) { Icon(Icons.Rounded.PictureAsPdf, stringResource(R.string.convert_to_pdf)) }
                if (OCR_AVAILABLE) ExIconButton(onClick = { scope.launch { reading = true; text = withContext(Dispatchers.Default) { bmp?.let { ocr(it, ctx.prefs.settings.first().ocrScript) } }.orEmpty().ifBlank { ctx.getString(R.string.no_text_image) }; reading = false } }, enabled = bmp != null && !reading) { Icon(Icons.Rounded.TextFields, stringResource(R.string.copy_text_from_image)) }
                ExIconButton(onClick = { ctx.share(uri) }) { Icon(Icons.Rounded.Share, stringResource(R.string.share)) }
            })
    }) { pad ->
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
            val widthPx = constraints.maxWidth.toFloat(); val heightPx = constraints.maxHeight.toFloat()
            Box(Modifier.fillMaxSize().pinchZoom(zoom, null, widthPx, constraints.maxHeight.toFloat())
                .pointerInput(uri) { detectTapGestures(onDoubleTap = { zoom.toggle(it) }) }, contentAlignment = Alignment.Center) {
                val b = bmp
                when {
                    error != null -> EmptyState(Icons.Rounded.BrokenImage, stringResource(R.string.cant_open_image), error!!,
                        action = { ExTextButton(onClick = { quietly { ctx.openElsewhere(uri) } }) { Text(stringResource(R.string.open_in_another_app)) } })
                    b == null -> LoadingWithText(stringResource(R.string.opening_ellipsis))
                    else -> {
                        // The picture is fitted with bands above or beside it: the pan stops at the picture's edges, not the screen's.
                        val fit = minOf(widthPx / b.width, heightPx / b.height)
                        zoom.fitW = b.width * fit; zoom.fitH = b.height * fit
                        Image(b.asImageBitmap(), meta.name, Modifier.fillMaxSize().zoomed(zoom), contentScale = ContentScale.Fit)
                    }
                }
                if (reading) LinearWavyProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth(0.5f).padding(top = 8.dp))
            }
        }
    }
    text?.let { t ->
        AlertDialog(onDismissRequest = { text = null }, title = { Text(stringResource(R.string.recognised_text)) },
            // Selectable, so one line can be copied and not only all of it.
            text = { androidx.compose.foundation.text.selection.SelectionContainer { Text(t, Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp)) } },
            confirmButton = { ExTextButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("image text", t))) }; text = null }) { Text(stringResource(R.string.copy)) } },
            dismissButton = { ExTextButton(onClick = { text = null }) { Text(stringResource(R.string.close)) } })
    }
}
